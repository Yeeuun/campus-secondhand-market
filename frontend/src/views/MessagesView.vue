<script setup>
import { creditClient } from '../api/credit.js'
import CreditBadge from '../components/CreditBadge.vue'

import { ref, computed, nextTick, onMounted, onUnmounted, watch } from 'vue'
import { confirmConversationRead } from '../utils/messageUnread.js'
import { useRoute, useRouter } from 'vue-router'
import { session } from '../state/session.js'
import * as api from '../api/m05/index.js'
import { getBlocks, blockUser, unblockUser } from '../api/blocks.js'
import AppIcon from '../components/AppIcon.vue'
import { mergeMessages, canSendThread, textLength, readOnlyText, startPolling, canOpenOrder, peerProfileRoute, showRiskBanner, nearBottom, showSystemTime, shouldSendOnEnter } from '../utils/messages.js'
import MessageBubble from '../components/MessageBubble.vue'
import CreateOrderDialog from '../components/orders/CreateOrderDialog.vue'
import ConversationOrderPanel from '../components/orders/ConversationOrderPanel.vue'
import UserAvatar from '../components/UserAvatar.vue'
import { assessMessage, sexualRisk, softRiskTerms } from '../utils/moderation.js'
import { listNotifications, readNotification, readAllNotifications } from '../api/notifications.js'
import { notificationItemRoute, mergeNotificationPages } from '../utils/notifications.js'
import AiCustomerDialog from '../components/m14/AiCustomerDialog.vue'
import AiSummaryPanel from '../components/m14/AiSummaryPanel.vue'
import { useAiAvailability } from '../composables/useAiAvailability.js'
import { createComposerFocusGuard } from '../utils/composerFocus.js'

const route = useRoute(), router = useRouter()
const previewMode = import.meta.env.VITE_ISOLATED_PREVIEW === 'true'
const page = ref(null), keyboardOpen = ref(false)
function updateVisualViewport() {
  const viewport = window.visualViewport
  if (!viewport) return
  keyboardOpen.value = window.innerHeight - viewport.height > 120
  page.value?.style.setProperty('--visual-height', `${viewport.height}px`)
}
const threads = ref([]), current = ref(null), messages = ref([]), draft = ref('')
const error = ref(''), loading = ref(true), sending = ref(false), switching = ref(false)
const sendError = ref('')
const before = ref(null), listBefore = ref(null), totalUnread = ref(0)
const dismissedRisk = ref(false), orderOpen = ref(false)
const orderPanel = ref(null)
function onOrderCreated() { refresh(); orderPanel.value?.reload() }
const threadsExpanded = ref(false)
const thumbnailFailed = ref(false)
watch(() => current.value?.itemThumbnailUrl, () => { thumbnailFailed.value = false })
const aiOpen = ref(false)
const { canShow: aiVisible, canUse: aiUsable, kind: aiKind, remaining: aiRemaining, state: aiState, degraded: aiDegraded } =
  useAiAvailability(() => ({ key: current.value?.id, conversationId: current.value?.id, revision: messages.value.at(-1)?.id }))
watch(() => current.value?.id, () => { aiOpen.value = false })
function focusConsultation() {
  if (!current.value || current.value.readOnly) return
  aiOpen.value = false
  nextTick(() => document.getElementById('message-content')?.focus())
}
const historyContainer = ref(null), hasNewMessages = ref(false)
const activelyBlocked = ref(false), blockBusy = ref(false)
const messageTab = ref('trades')
const notifications = ref([]), notificationBefore = ref(null), notificationUnread = ref(0)
const notificationLoading = ref(false), notificationBusy = ref(false), notificationError = ref('')
let notificationsLoaded = false
async function loadNotifications(append = false) {
  if (notificationLoading.value) return
  notificationLoading.value = true; notificationError.value = ''
  try {
    const page = await listNotifications(append ? { beforeId: notificationBefore.value } : {})
    if (!alive) return
    notifications.value = append ? mergeNotificationPages(notifications.value, page.items) : page.items
    notificationBefore.value = page.nextBeforeId
    notificationUnread.value = page.unreadCount
    notificationsLoaded = true
  } catch (failure) { if (alive) notificationError.value = failure.message }
  finally { notificationLoading.value = false }
}
async function selectTab(tab) {
  messageTab.value = tab
  if (tab === 'notifications' && !notificationsLoaded) await loadNotifications()
}
async function markNotificationRead(entry) {
  if (entry.isRead || notificationBusy.value) return
  notificationBusy.value = true; notificationError.value = ''
  try {
    await readNotification(entry.id)
    entry.isRead = true
    notificationUnread.value = Math.max(0, notificationUnread.value - 1)
  } catch (failure) { notificationError.value = failure.message }
  finally { notificationBusy.value = false }
}
async function markAllNotificationsRead() {
  if (notificationBusy.value || !notificationUnread.value) return
  notificationBusy.value = true; notificationError.value = ''
  try {
    await readAllNotifications()
    notifications.value = notifications.value.map(entry => ({ ...entry, isRead: true }))
    notificationUnread.value = 0
  } catch (failure) { notificationError.value = failure.message }
  finally { notificationBusy.value = false }
}
function notificationTime(value) { return value ? new Date(value).toLocaleString('zh-CN') : '' }
const risk = computed(() => assessMessage(draft.value))
const riskHint = computed(() => risk.value.hard
  ? '消息可能包含违规内容或外部联系方式，请修改后发送。'
  : sexualRisk(draft.value)
  ? '请保持交流礼貌，避免性骚扰或不当招揽。'
  : '请在站内沟通，谨慎对待站外联系和提前付款。')
watch(draft, (value, previous) => {
  sendError.value = ''
  const previousTerms = new Set(softRiskTerms(previous))
  const currentTerms = softRiskTerms(value)
  if (!currentTerms.length || currentTerms.some(term => !previousTerms.has(term)) ||
      (assessMessage(value).hard && !assessMessage(previous).hard)) dismissedRisk.value = false
})
function scrollToBottom() {
  const element = historyContainer.value
  if (element) element.scrollTop = element.scrollHeight
  hasNewMessages.value = false
}
function onHistoryScroll() { if (nearBottom(historyContainer.value)) hasNewMessages.value = false }
let alive = true, generation = 0, stopPolling = () => {}, refreshing = false
const composing = ref(false)
const composerInput = ref(null), composerSubmit = ref(null)
const canSend = computed(() => canSendThread(current.value, draft.value, sending.value, switching.value))
function onComposerKeydown(event) {
  if (!shouldSendOnEnter(event, composing.value)) return
  event.preventDefault()
  if (canSend.value) send()
}
async function loadList(append = false) {
  const data = await api.conversations(append ? { beforeId: listBefore.value } : {})
  if (!alive) return
  threads.value = append ? [...threads.value, ...data.items] : data.items
  listBefore.value = data.nextBeforeId
  totalUnread.value = data.totalUnread
}
async function readVisible(thread, rows) {
  if (rows.length && !document.hidden && alive) await confirmConversationRead(api.markRead, thread.id, rows, window)
}
async function select(id) {
  threadsExpanded.value = false
  const selected = ++generation
  switching.value = true; error.value = ''; sendError.value = ''; messages.value = []; current.value = null; draft.value = ''
  dismissedRisk.value = false; orderOpen.value = false
  hasNewMessages.value = false
  try {
    const data = await api.history(id)
    if (!alive || selected !== generation) return
    current.value = data.conversation; messages.value = data.items; before.value = data.nextBeforeId
    activelyBlocked.value = (await getBlocks()).some(entry => entry.id === data.conversation.peer?.id)
    if (!alive || selected !== generation) return
    await nextTick()
    if (!alive || selected !== generation) return
    scrollToBottom()
    await readVisible(data.conversation, data.items)
    if (!alive || selected !== generation) return
    await loadList()
    if (!alive || selected !== generation) return
    await router.replace({ path: '/messages', query: { conversation: id } })
  } catch (failure) { if (alive && selected === generation) error.value = failure.message }
  finally { if (alive && selected === generation) switching.value = false }
}
async function refresh() {
  if (refreshing || switching.value || !alive || !session.user) return
  refreshing = true
  try {
    await loadList()
    const id = current.value?.id, selected = generation
    if (id) {
      const latest = messages.value.at(-1)?.id
      const data = await api.history(id, latest ? { afterId: latest } : {})
      if (!alive || selected !== generation) return
      const existingIds = new Set(messages.value.map(message => message.id))
      const incoming = data.items.filter(message => !existingIds.has(message.id))
      const follow = nearBottom(historyContainer.value)
      current.value = data.conversation
      if (incoming.length) {
        messages.value = mergeMessages(messages.value, incoming)
        await nextTick()
        if (!alive || selected !== generation) return
        if (follow) scrollToBottom()
        else hasNewMessages.value = true
      }
      await readVisible(data.conversation, data.items)
      if (!latest) before.value = data.nextBeforeId
      await loadList()
    }
  } catch (failure) { if (alive) error.value = failure.message }
  finally { refreshing = false }
}
async function older() {
  if (!before.value || switching.value) return
  switching.value = true
  const selected = generation, id = current.value.id
  try {
    const data = await api.history(id, { beforeId: before.value })
    if (!alive || selected !== generation) return
    const container = historyContainer.value
    const oldHeight = container?.scrollHeight || 0
    const oldTop = container?.scrollTop || 0
    messages.value = mergeMessages(data.items, messages.value); before.value = data.nextBeforeId
    await nextTick()
    if (alive && selected === generation && container === historyContainer.value && container) container.scrollTop = oldTop + container.scrollHeight - oldHeight
  } catch (failure) { if (alive) error.value = failure.message }
  finally { if (alive && selected === generation) switching.value = false }
}
async function send(event) {
  if (!canSend.value) return
  const id = current.value.id, selected = generation, text = draft.value
  const focusGuard = createComposerFocusGuard({
    input: composerInput.value, submit: composerSubmit.value, submitter: event?.submitter,
    document, window
  })
  sending.value = true; sendError.value = ''
  try {
    const message = await api.sendMessage(id, text)
    if (!alive || selected !== generation) return
    messages.value = mergeMessages(messages.value, [message]); draft.value = ''
    await nextTick()
    if (!alive || selected !== generation) return
    scrollToBottom()
    await refresh()
  } catch (failure) {
    if (alive && selected === generation) {
      sendError.value = failure.message // Keep input after CONTACT_BLOCKED and other failures.
      if (failure.code === 'CONVERSATION_READ_ONLY' || failure.code === 'USER_BLOCKED') {
        const data = await api.history(id).catch(() => null)
        if (data && alive && selected === generation) current.value = data.conversation
      }
    }
  } finally {
    if (alive) sending.value = false
    await nextTick()
    focusGuard.restore(alive && selected === generation && current.value?.id === id &&
      !current.value.readOnly && !switching.value && messageTab.value === 'trades')
    focusGuard.dispose()
  }
}
async function toggleBlock() {
  const peerId = current.value?.peer?.id, selected = generation
  if (!peerId || blockBusy.value) return
  blockBusy.value = true; error.value = ''
  try {
    if (activelyBlocked.value) await unblockUser(peerId)
    else await blockUser(peerId)
    const [entries, data] = await Promise.all([getBlocks(), api.history(current.value.id)])
    if (alive && selected === generation) {
      activelyBlocked.value = entries.some(entry => entry.id === peerId)
      current.value = data.conversation
      await loadList()
    }
  } catch (failure) { if (alive && selected === generation) error.value = failure.message }
  finally { blockBusy.value = false }
}
async function startConsultation() {
  const itemId = Number(route.query.itemId)
  if (!Number.isSafeInteger(itemId) || itemId <= 0) { error.value = '商品 ID 无效。'; return }
  loading.value = true
  try { const thread = await api.createConversation(itemId); await select(thread.id) }
  catch (failure) { error.value = failure.message }
  finally { loading.value = false }
}
watch(() => session.user, user => { if (!user) router.replace('/login?redirect=/messages') })
onMounted(async () => {
  window.visualViewport?.addEventListener('resize', updateVisualViewport)
  updateVisualViewport()
  try {
    await loadList()
    if (route.query.conversation && /^\d+$/.test(route.query.conversation)) await select(route.query.conversation)
  } catch (failure) { error.value = failure.message }
  finally { loading.value = false }
  stopPolling = startPolling(refresh)
})
onUnmounted(() => {
  alive = false; generation++; stopPolling()
  window.visualViewport?.removeEventListener('resize', updateVisualViewport)
})
</script>

<template>
  <main ref="page" class="messages-page ui-page" :class="{ 'keyboard-open': keyboardOpen }">
    <div class="message-heading ui-heading"><div><h1>消息中心 <span v-if="messageTab === 'trades' && totalUnread">{{ totalUnread }} 条未读</span></h1><p>查看交易消息和系统通知。</p></div><button class="m01-button" @click="messageTab === 'trades' ? (error = '', refresh()) : loadNotifications()">刷新消息</button></div>
    <p v-if="previewMode" class="preview-note">隔离模拟预览 · 数据仅保存在内存中，不调用真实 AI。</p>
    <nav class="message-tabs" aria-label="消息分类"><button type="button" :class="{ active: messageTab === 'trades' }" :aria-current="messageTab === 'trades' ? 'page' : undefined" @click="selectTab('trades')">交易消息<span v-if="totalUnread" class="tab-count">{{ totalUnread }}</span></button><button type="button" :class="{ active: messageTab === 'notifications' }" :aria-current="messageTab === 'notifications' ? 'page' : undefined" @click="selectTab('notifications')">系统通知<span v-if="notificationUnread" class="tab-count">{{ notificationUnread }}</span></button></nav>
    <section v-if="messageTab === 'notifications'" class="notification-panel" aria-label="个人系统通知">
      <div class="notification-heading"><h2>系统通知</h2><button type="button" class="m01-button" :disabled="notificationBusy || !notificationUnread" @click="markAllNotificationsRead">全部已读</button></div>
      <p v-if="notificationError" class="error" role="alert">{{ notificationError }}</p>
      <p v-if="notificationLoading && !notificationsLoaded" class="empty">正在加载通知…</p>
      <p v-else-if="!notifications.length" class="empty">暂无系统通知。</p>
      <ul v-else class="notification-list"><li v-for="entry in notifications" :key="entry.id" class="notification-row" :class="{ unread: !entry.isRead }"><div class="notification-main"><span v-if="!entry.isRead" class="unread-dot" aria-label="未读"></span><div><h3>{{ entry.title }}</h3><p>{{ entry.content }}</p><time :datetime="entry.createdAt">{{ notificationTime(entry.createdAt) }}</time></div></div><div class="notification-actions"><button v-if="!entry.isRead" type="button" class="m01-button" :disabled="notificationBusy" @click="markNotificationRead(entry)">标记已读</button><RouterLink v-if="notificationItemRoute(entry)" class="m01-button" :to="notificationItemRoute(entry)">查看商品</RouterLink></div></li></ul>
      <button v-if="notificationBefore" type="button" class="m01-button more-notifications" :disabled="notificationLoading" @click="loadNotifications(true)">加载更多</button>
    </section>
    <template v-else>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div v-if="route.query.itemId && !current" class="consult"><p>即将咨询商品 #{{ route.query.itemId }}。商品信息由商品服务核验。</p><button class="m01-button primary" :disabled="loading" @click="startConsultation">确认咨询卖家</button></div>
    <section class="messenger" aria-label="站内消息">
      <aside class="threads" :class="{ collapsed: current && !threadsExpanded }"><h2>会话列表</h2><button v-if="current" type="button" class="thread-toggle" :aria-expanded="threadsExpanded" @click="threadsExpanded = !threadsExpanded">会话列表 · {{ current.peer?.nickname || '当前会话' }} {{ threadsExpanded ? '收起' : '展开' }}</button><div class="thread-items"><p v-if="loading">正在加载会话…</p><p v-else-if="!threads.length" class="empty">暂无会话。可从商品详情发起咨询。</p>
        <button v-for="thread in threads" :key="thread.id" class="thread" :class="{ selected: thread.id === current?.id }" :disabled="sending" @click="select(thread.id)">
          <strong>{{ thread.peer?.nickname || '账号不可用' }} <b v-if="thread.unreadCount">{{ thread.unreadCount }}</b></strong><span>{{ thread.itemTitle }}</span><small>{{ thread.lastMessagePreview || (thread.readOnly ? '只读会话' : '站内沟通') }}</small>
        </button>
        <button v-if="listBefore" class="m01-button" @click="loadList(true).catch(e => error = e.message)">更多会话</button></div>
      </aside>
      <div v-if="current" class="chat">
        <header>
<div class="chat-identity"><div v-if="current.peer" class="peer-details"><RouterLink class="peer" :to="peerProfileRoute(current)"><UserAvatar :url="current.peer.avatarUrl" :nickname="current.peer.nickname" :size="36" /><h2>{{ current.peer.nickname }}</h2></RouterLink><CreditBadge compact :client="creditClient" :user-id="Number(current.peer.id)" /></div><h2 v-else>账号不可用</h2><button v-if="current.peer" class="m13-action" :disabled="blockBusy" @click="toggleBlock"><AppIcon name="shield" :size="16" />{{ activelyBlocked ? '解除' : '拉黑' }}</button></div>
          <div class="product"><button v-if="current.itemId > 0" type="button" class="product-link" @click="router.push(`/items/${current.itemId}`)"><img v-if="!thumbnailFailed && current.itemThumbnailUrl && current.itemThumbnailUrl.startsWith('/uploads/')" :src="current.itemThumbnailUrl" alt="商品缩略图" @error="thumbnailFailed = true" /><span><strong>{{ current.itemTitle }}</strong><span class="product-meta">商品 #{{ current.itemId }} · {{ current.itemPrice == null ? '价格待商品服务提供' : `¥${current.itemPrice}` }} · {{ ({on_sale:'在售',sold:'已售',off_shelf:'已下架'})[current.itemStatus] || '状态不可用' }}</span></span></button></div>
          <CreateOrderDialog v-if="current.itemId > 0" v-model="orderOpen" :item-id="current.itemId" @created="onOrderCreated" @conflict="onOrderCreated" />
          <div class="ai-actions">
            <button v-if="aiVisible" class="chat-action" @click="aiOpen = true">AI 智能客服</button>
            <AiSummaryPanel :key="current.id" :conversation-id="current.id" :item-id="current.itemId"
              :item-title="current.itemTitle" :eligible="!!aiState?.summaryEligible" :available="aiVisible"
              :usable="aiUsable" @degraded="aiDegraded" />
            <button v-if="canOpenOrder(current)" class="chat-action" @click="orderOpen = true">确认下单</button>
          </div>
          <AiCustomerDialog v-model="aiOpen" :item-id="current.itemId > 0 ? current.itemId : null"
            scene="CONVERSATION" :conversation-id="current.id" :can-consult="!current.readOnly"
            :usable="aiUsable" :limited="aiKind === 'user-limited'" :retry-after-seconds="aiRemaining"
            @consult="focusConsultation" @degraded="aiDegraded" />
        </header>
        <ConversationOrderPanel v-if="current.itemId > 0 && current.peer" :key="current.id"
          ref="orderPanel" :thread="current" :user-id="session.user?.userId" @changed="refresh" />
        <p v-if="current.readOnly" class="readonly" role="status">{{ readOnlyText(current.readOnlyReason) }}</p>
        <div ref="historyContainer" class="history" aria-label="聊天记录" @scroll="onHistoryScroll"><button v-if="before" class="m01-button" :disabled="switching" @click="older">查看更早消息</button><p v-if="!messages.length" class="empty">还没有消息，开始站内沟通吧。</p><MessageBubble v-for="(message, index) in messages" :key="message.id" :message="message" :mine="message.senderId === session.user?.userId" :show-time="showSystemTime(messages, index)" /></div>
        <button v-if="hasNewMessages" class="new-messages" type="button" @click="scrollToBottom">有新消息，查看最新</button>
        <form class="composer" @submit.prevent="send">
          <label for="message-content" class="sr-only">发送消息</label>
          <div v-if="showRiskBanner(risk, dismissedRisk)" class="risk" role="status"><span>{{ riskHint }}</span><button type="button" @click="dismissedRisk = true" aria-label="关闭安全提示">×</button></div>
          <p v-if="sendError" class="send-error" role="alert">{{ sendError }}</p>
          <div class="composer-row">
            <textarea ref="composerInput" id="message-content" v-model="draft" :disabled="current.readOnly" :readonly="sending" rows="2"
              :aria-invalid="textLength(draft) > 500" :aria-describedby="textLength(draft) >= 450 ? 'message-length-hint' : undefined"
              @compositionstart="composing = true" @compositionend="composing = false" @keydown="onComposerKeydown"
              :placeholder="current.readOnly ? '当前会话为只读，无法发送消息。' : '在站内约定价格、时间和地点，请勿发送外部联系方式。'"></textarea>
            <button ref="composerSubmit" type="submit" class="m01-button primary" :disabled="!canSend">{{ sending ? '发送中…' : '发送' }}</button>
          </div>
          <p v-if="textLength(draft) >= 450" id="message-length-hint" class="length-hint" :class="{ over: textLength(draft) > 500 }" role="status">
            {{ textLength(draft) > 500 ? '消息已超过 500 字，请删减后发送。' : '已输入 ' + textLength(draft) + ' / 500 字' }}
          </p>
        </form>
      </div>
      <div v-else class="choose"><h2>{{ switching ? '正在加载聊天记录' : '选择一个会话' }}</h2><p>与买家或卖家在站内安心沟通。</p></div>
    </section>
    </template>
  </main>
</template>

<style scoped>
.message-tabs{display:flex;gap:12px;margin:0 0 18px;border-bottom:1px solid #e2e8f0}.message-tabs button{box-sizing:border-box;border:0;border-bottom:2px solid transparent;background:transparent;color:#475569;font-family:inherit;font-size:13px;font-weight:400;line-height:20px;padding:8px 12px;cursor:pointer}.message-tabs button:hover{color:#4338ca;background:#eef2ff}.message-tabs button:focus-visible{outline:2px solid #6366f1;outline-offset:2px}.message-tabs button.active{color:#4338ca;border-bottom-color:#6366f1;font-weight:400}.tab-count{display:inline-block;margin-left:6px;padding:0 6px;border-radius:12px;background:#e11d48;color:#fff;font-size:11px;line-height:18px}.notification-panel{min-height:360px;padding:22px 24px;border:1px solid #e3e8f1;border-radius:23px;background:#fff;box-shadow:0 3px 10px #253b6404}.notification-heading{display:flex;align-items:center;justify-content:space-between;gap:12px}.notification-heading h2{margin:0}.notification-list{list-style:none;padding:0;margin:14px 0}.notification-row{display:flex;justify-content:space-between;gap:16px;border-top:1px solid #edf0f5;padding:16px 0}.notification-row.unread{background:#f8faff}.notification-main{display:flex;gap:10px;min-width:0}.notification-main h3{font-size:14px;font-weight:600;margin:0 0 6px}.notification-main p{font-size:13px;line-height:20px;color:#475569;margin:0 0 7px;overflow-wrap:anywhere}.notification-main time{font-size:12px;color:#94a3b8}.unread-dot{flex:none;width:7px;height:7px;margin-top:7px;border-radius:50%;background:#6366f1}.notification-actions{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.notification-actions .m01-button{box-sizing:border-box;display:inline-flex;align-items:center;justify-content:center;min-height:34px;padding:6px 12px;text-decoration:none;font-size:13px;font-weight:400;white-space:nowrap}.notification-actions .m01-button:hover{color:#4338ca}.notification-actions .m01-button:focus-visible{outline:2px solid #6366f1;outline-offset:2px}.more-notifications{margin-top:8px}
.ai-actions { display:flex; align-items:center; flex-wrap:wrap; gap:6px; margin-top:8px; }
.ai-actions:empty { display:none; }
.chat-action, .ai-actions :deep(.summary-trigger) { box-sizing:border-box; display:inline-flex; align-items:center; justify-content:center; min-height:32px; padding:5px 10px; border:1px solid #c7d2fe; border-radius:8px; background:#f5f3ff; color:#4338ca; font-family:inherit; font-size:13px; font-weight:500; line-height:20px; white-space:nowrap; cursor:pointer; }
.chat-action:hover, .ai-actions :deep(.summary-trigger:hover:not(:disabled)) { background:#eae7ff; border-color:#a5a0f3; }
.chat-action:focus-visible, .ai-actions :deep(.summary-trigger:focus-visible) { outline:2px solid #6366f1; outline-offset:2px; }
.product-link { flex:1; min-width:0; border:0; padding:0; background:transparent; text-align:left; display:flex; align-items:center; gap:8px; cursor:pointer; }
.product-link > span { min-width:0; }
.product-meta { display:block; font-size:12px; color:#64748b; margin-top:2px; }
.message-heading { display: flex; justify-content: space-between; align-items: center; gap: 15px; margin-bottom: 24px; }
h1 span { font-size: 12px; color: #4f46e5; } h2 { font-size: 16px; margin: 0 0 10px; }
.messenger { display: grid; grid-template-columns: 290px minmax(0,1fr); border: 1px solid #e3e8f1; border-radius: 23px; overflow: hidden; background: white; min-height: 570px; box-shadow: 0 3px 10px #253b6404; }
.threads { padding: 20px 14px; background: #f8fafc; border-right: 1px solid #edf0f5; }
.thread { width: 100%; text-align: left; display: flex; flex-direction: column; gap: 8px; border: 1px solid transparent; background: transparent; padding: 15px; border-radius: 14px; color: #334155; margin: 8px 0; }
.thread.selected { background: white; border-color: #c7d2fe; }.thread span { font-size: 12px; overflow-wrap: anywhere; }.thread small { color: #64748b; }.thread b { background: #e11d48; color: white; border-radius: 15px; padding: 2px 7px; font-size: 11px; }
.chat { display: flex; flex-direction: column; min-width: 0; }.chat header { padding: 12px 20px; border-bottom: 1px solid #edf0f5; }.chat header p { font-size: 12px; color: #64748b; margin: 0; }
.peer { display:flex; align-items:center; gap:8px; min-width:0; color:inherit; text-decoration:none; grid-column:1; grid-row:1; }.peer h2 { margin:0; overflow-wrap:anywhere; }.peer-details { display:contents; }.peer-details :deep(.d-credit-compact) { grid-column:1 / -1; grid-row:2; margin-left:44px; }.product { display:flex; align-items:center; gap:8px; margin-top:9px; }.product img { flex:0 0 34px; width:34px; height:34px; object-fit:cover; border-radius:6px; }.product strong { font-size:13px; overflow-wrap:anywhere; }.risk { background:#fffbeb; color:#92400e; border-radius:8px; padding:10px; font-size:12px; gap:8px; }.risk button { border:0; background:transparent; color:inherit; font-size:20px; }
.chat-identity{display:grid;grid-template-columns:minmax(0,1fr) auto;align-items:center;gap:3px 8px}.chat-identity > .m13-action{grid-column:2;grid-row:1}
.history { flex: 1; padding: 15px 24px; max-height: 440px; min-height: 240px; overflow-y: auto; }.composer { padding: 20px 24px; border-top: 1px solid #edf0f5; }.composer label { display: block; font-size: 12px; margin-bottom: 9px; color: #64748b; }.composer textarea { width: 100%; border: 1px solid #dce2ec; border-radius: 12px; padding: 12px; font: inherit; resize: vertical; }.composer > div { display: flex; align-items: center; justify-content: space-between; margin-top: 10px; }.composer small { color: #64748b; }.composer .over { color: #be123c; }
.new-messages { align-self:center; border:1px solid #c7d2fe; border-radius:18px; background:#eef2ff; color:#4338ca; padding:7px 14px; font-size:12px; }
.empty,.choose p { color: #64748b; font-size: 13px; line-height: 1.8; }.choose { display: grid; place-content: center; padding: 30px; text-align: center; }.error { background: #fff1f2; color: #9f1239; padding: 14px; border-radius: 12px; font-size: 14px; }.readonly,.consult { padding: 14px 24px; background: #fffbeb; color: #92400e; font-size: 13px; }.consult { margin-bottom: 16px; border-radius: 14px; }
@media(max-width:760px) { .product-link { flex:1; min-width:0; border:0; background:transparent; text-align:left; display:flex; align-items:center; gap:10px; cursor:pointer; }
.product-meta { display:block; font-size:12px; color:#64748b; margin-top:5px; }
.messenger { grid-template-columns: 1fr; }.threads { max-height: 230px; overflow-y: auto; border-bottom: 1px solid #edf0f5; }.chat header { padding: 10px 12px; }.composer,.history { padding: 16px; }.message-heading { align-items: flex-start; flex-wrap: wrap; } }
.messages-page { display:flex; flex-direction:column; min-width:0; }
.preview-note { margin:0 0 8px; color:#64748b; font-size:12px; }
.messenger { min-height:0; }
.threads, .chat { min-height:0; min-width:0; }
.threads { overflow-y:auto; }
.thread-toggle { display:none; }
.chat > header, .chat > .readonly, .composer, .new-messages { flex:none; }
.history { flex:1 1 0; min-height:0; max-height:none; overflow-y:auto; overscroll-behavior:contain; }
.composer { padding:12px 20px; }
.composer label { margin-bottom:4px; }
.composer textarea { display:block; height:56px; min-height:48px; max-height:80px; padding:8px 12px; resize:vertical; }
.composer > div:not(.risk) { margin-top:6px; }
.composer .risk { display:flex; align-items:center; justify-content:space-between; margin:0 0 6px; padding:5px 10px; }
.send-error { margin:0 0 6px; color:#9f1239; font-size:12px; }
@media (min-width:761px) and (min-height:540px) {
  .messages-page.ui-page { height:calc(100dvh - 81px); flex:0 0 auto !important; padding:16px 28px; }
  .message-heading { margin-bottom:10px; }
  .message-tabs { margin-bottom:10px; flex:none; }
  .messenger { flex:1 1 0; }
  .chat > header { padding:10px 20px; max-height:38%; overflow-y:auto; }
  :global(.m01-shell:has(.messages-page) > .footer) { display:none; }
}
@media (max-width:760px), (max-height:539px) {
  .messenger { flex:none; }
  .chat { height:clamp(340px, 68dvh, 640px); }
  .chat > header { max-height:38%; overflow-y:auto; }
  .keyboard-open .chat { height:max(240px, calc(var(--visual-height, 100dvh) - 20px)); }
  .composer { padding:10px 12px; }
  .composer textarea { max-height:80px; }
  .history { padding:12px; }
}
@media (max-width:760px) {
  .threads.collapsed .thread-items, .threads:has(.thread-toggle) > h2 { display:none; }
  .threads:has(.thread-toggle) { padding:6px 12px; max-height:160px; }
  .thread-toggle { display:block; width:100%; text-align:left; border:0; background:transparent; color:#4338ca; padding:6px 0; font-size:13px; }
  .messenger:has(.chat) { grid-template-rows:auto minmax(0,1fr); }
}
@media (max-width:760px) and (min-height:560px) {
  .messages-page:has(.messenger .chat) { height:calc(100dvh - 104px); flex:0 0 auto !important; padding:12px 18px; }
  .messages-page.keyboard-open:has(.messenger .chat) { height:max(300px, calc(var(--visual-height, 100dvh) - 104px)); }
  .message-heading { margin-bottom:6px; }
  .message-tabs { margin-bottom:8px; }
  .messenger:has(.chat) { flex:1 1 0; }
  .messenger .chat, .keyboard-open .chat { height:auto; }
}
.sr-only { position:absolute; width:1px; height:1px; padding:0; margin:-1px; overflow:hidden; clip-path:inset(50%); white-space:nowrap; border:0; }
.chat > header { border-bottom:0; }
.history { background:#fbfcff; }
.composer .composer-row { display:flex; align-items:flex-end; gap:0; margin-top:0; border:1px solid #cbd5e1; border-radius:14px; background:#fff; padding:6px; }
.composer .composer-row:focus-within { border-color:#6366f1; box-shadow:0 0 0 2px #6366f126; }
.composer .composer-row textarea { flex:1 1 0; min-width:0; width:0; box-sizing:border-box; border:0; outline:0; box-shadow:none; padding:6px; height:66px; min-height:48px; max-height:160px; resize:none; background:transparent; }
.composer-row > button { flex:none; align-self:flex-end; min-height:36px; margin-left:6px; }
.composer-row > button:disabled { opacity:.55; cursor:not-allowed; }
.length-hint { margin:5px 0 0; color:#64748b; font-size:12px; }
.length-hint.over { color:#be123c; }
</style>
