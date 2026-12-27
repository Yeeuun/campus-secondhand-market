import test from 'node:test'
import assert from 'node:assert/strict'
import { useMessageNotifications } from '../src/composables/useMessageNotifications.js'

const entry = (id, isRead = false) => ({ id, isRead, refType: 'item', refId: id })
const page = (items, nextBeforeId = null, unreadCount = items.filter(x => !x.isRead).length) =>
  ({ items, nextBeforeId, unreadCount })
function deferred() {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}

test('notification refresh updates unread count and keeps expanded history', async () => {
  let first = page([entry(4), entry(3)], 3, 4)
  const state = useMessageNotifications({
    list: async params => params.beforeId ? page([entry(2), entry(1)], null, 4) : first
  })
  await state.refreshNotifications()
  assert.equal(state.notificationUnread.value, 4)
  await state.loadNotifications(true)
  first = page([entry(5), entry(4, true)], 4, 4)
  await state.refreshNotifications()
  assert.deepEqual(state.notifications.value.map(x => x.id), [5, 4, 3, 2, 1])
  assert.equal(state.notifications.value[1].isRead, true)
  assert.equal(state.notificationBefore.value, null)
  assert.equal(state.notificationUnread.value, 4)
  state.disposeNotifications()
})

test('a stale refresh cannot undo a read operation', async () => {
  const pending = deferred()
  let calls = 0
  const state = useMessageNotifications({
    list: async () => {
      calls++
      if (calls === 1) return page([entry(9)])
      if (calls === 2) return pending.promise
      return page([entry(9, true)])
    },
    read: async () => {}
  })
  await state.loadNotifications()
  const refresh = state.refreshNotifications()
  await state.markNotificationRead(state.notifications.value[0])
  pending.resolve(page([entry(9)]))
  await refresh
  assert.equal(state.notifications.value[0].isRead, true)
  assert.equal(state.notificationUnread.value, 0)
  await state.refreshNotifications()
  assert.equal(state.notificationUnread.value, 0)
  state.disposeNotifications()
})

test('failed background refresh keeps the list and disposal ignores late responses', async () => {
  const pending = deferred()
  let calls = 0
  const state = useMessageNotifications({
    list: async () => {
      calls++
      if (calls === 1) return page([entry(2)])
      if (calls === 2) throw new Error('offline')
      return pending.promise
    }
  })
  await state.loadNotifications()
  await state.refreshNotifications()
  assert.equal(state.notifications.value[0].id, 2)
  const refresh = state.refreshNotifications()
  state.disposeNotifications()
  pending.resolve(page([entry(3)]))
  await refresh
  assert.equal(state.notifications.value[0].id, 2)
})

test('read all clears the badge and synchronizes with the server', async () => {
  let read = false
  const state = useMessageNotifications({
    list: async () => page([entry(1, read)]),
    readAll: async () => { read = true }
  })
  await state.loadNotifications()
  await state.markAllNotificationsRead()
  assert.equal(state.notificationUnread.value, 0)
  assert.equal(state.notifications.value[0].isRead, true)
  state.disposeNotifications()
})
