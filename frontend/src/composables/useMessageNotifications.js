import { ref } from 'vue'
import { listNotifications, readNotification, readAllNotifications } from '../api/notifications.js'
import { mergeNotificationPages } from '../utils/notifications.js'

// Keep notification refreshes independent of the conversation list.
export function useMessageNotifications({
  list = listNotifications, read = readNotification, readAll = readAllNotifications
} = {}) {
  const notifications = ref([]), notificationBefore = ref(null), notificationUnread = ref(0)
  const notificationLoading = ref(false), notificationBusy = ref(false), notificationError = ref('')
  const notificationsLoaded = ref(false)
  let active = true, refreshing = false, revision = 0, pagesLoaded = 0

  async function loadNotifications(append = false) {
    if (!active || notificationLoading.value || notificationBusy.value || (append && !notificationBefore.value)) return
    const requestRevision = ++revision
    notificationLoading.value = true
    notificationError.value = ''
    try {
      const page = await list(append ? { beforeId: notificationBefore.value } : {})
      if (!active || requestRevision !== revision) return
      notifications.value = append ? mergeNotificationPages(notifications.value, page.items) : page.items
      notificationBefore.value = page.nextBeforeId
      notificationUnread.value = page.unreadCount
      notificationsLoaded.value = true
      pagesLoaded = append ? pagesLoaded + 1 : 1
    } catch (failure) {
      if (active && requestRevision === revision) notificationError.value = failure.message
    } finally {
      if (active) notificationLoading.value = false
    }
  }

  async function refreshNotifications() {
    if (!active || refreshing || notificationLoading.value || notificationBusy.value) return
    refreshing = true
    const requestRevision = revision
    try {
      const page = await list({})
      if (!active || requestRevision !== revision || notificationBusy.value) return
      // Preserve older pages and their cursor when the user has already loaded them.
      notifications.value = pagesLoaded > 1
        ? mergeNotificationPages(page.items, notifications.value)
        : page.items
      if (pagesLoaded <= 1) notificationBefore.value = page.nextBeforeId
      notificationUnread.value = page.unreadCount
      notificationsLoaded.value = true
      pagesLoaded = Math.max(1, pagesLoaded)
    } catch {
      // A background failure leaves the last known state intact; manual refresh can retry.
    } finally {
      refreshing = false
    }
  }

  async function markNotificationRead(entry) {
    if (!active || entry.isRead || notificationBusy.value) return
    revision++
    notificationBusy.value = true
    notificationError.value = ''
    try {
      await read(entry.id)
      if (!active) return
      entry.isRead = true
      notificationUnread.value = Math.max(0, notificationUnread.value - 1)
    } catch (failure) {
      if (active) notificationError.value = failure.message
    } finally {
      if (active) {
        notificationBusy.value = false
        void refreshNotifications()
      }
    }
  }

  async function markAllNotificationsRead() {
    if (!active || notificationBusy.value || !notificationUnread.value) return
    revision++
    notificationBusy.value = true
    notificationError.value = ''
    try {
      await readAll()
      if (!active) return
      notifications.value = notifications.value.map(entry => ({ ...entry, isRead: true }))
      notificationUnread.value = 0
    } catch (failure) {
      if (active) notificationError.value = failure.message
    } finally {
      if (active) {
        notificationBusy.value = false
        void refreshNotifications()
      }
    }
  }

  function disposeNotifications() {
    active = false
    revision++
  }

  return {
    notifications, notificationBefore, notificationUnread, notificationLoading, notificationBusy,
    notificationError, notificationsLoaded, loadNotifications, refreshNotifications,
    markNotificationRead, markAllNotificationsRead, disposeNotifications
  }
}
