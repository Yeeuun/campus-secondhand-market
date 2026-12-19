<script setup>
import { creditClient } from '../api/credit.js'
import CreditBadge from '../components/CreditBadge.vue'

import { ref, computed, nextTick, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session } from '../state/session.js'
import * as api from '../api/m05/index.js'
import { getBlocks, blockUser, unblockUser } from '../api/blocks.js'
import AppIcon from '../components/AppIcon.vue'
import { mergeMessages, canSendThread, textLength, readOnlyText, startPolling, canOpenOrder, peerProfileRoute, showRiskBanner, nearBottom, showSystemTime } from '../utils/messages.js'
import MessageBubble from '../components/MessageBubble.vue'
import CreateOrderDialog from '../components/orders/CreateOrderDialog.vue'
import UserAvatar from '../components/UserAvatar.vue'
import { assessMessage, softRiskTerms } from '../utils/moderation.js'

const route = useRoute(), router = useRouter()
const threads = ref([]), current = ref(null), messages = ref([]), draft = ref('')
const error = ref(''), loading = ref(true), sending = ref(false), switching = ref(false)
const before = ref(null), listBefore = ref(null), totalUnread = ref(0)
const dismissedRisk = ref(false), orderOpen = ref(false)
const historyContainer = ref(null), hasNewMessages = ref(false)
const activelyBlocked = ref(false), blockBusy = ref(false)
const risk = computed(() => assessMessage(draft.value))
watch(draft, (value, previous) => {
  const previousTerms = new Set(softRiskTerms(previous))
  const currentTerms = softRiskTerms(value)
  if (!currentTerms.length || currentTerms.some(term => !previousTerms.has(term))) dismissedRisk.value = false
})
function scrollToBottom() {
  const element = historyContainer.value
  if (element) element.scrollTop = element.scrollHeight
  hasNewMessages.value = false
}
function onHistoryScroll() { if (nearBottom(historyContainer.value)) hasNewMessages.value = false }
let alive = true, generation = 0, stopPolling = () => {}, refreshing = false
const canSend = computed(() => canSendThread(current.value, draft.value, sending.value, switching.value))
async function loadList(append = false) {
  const data = await api.conversations(append ? { beforeId: listBefore.value } : {})
  if (!alive) return
  threads.value = append ? [...threads.value, ...data.items] : data.items
  listBefore.value = data.nextBeforeId
  totalUnread.value = data.totalUnread
}
async function readVisible(thread, rows) {
  if (rows.length && !document.hidden && alive) await api.markRead(thread.id, rows.at(-1).id)
}
async function select(id) {
  const selected = ++generation
  switching.value = true; error.value = ''; messages.value = []; current.value = null; draft.value = ''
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
async function send() {
  if (!canSend.value) return
  const id = current.value.id, selected = generation, text = draft.value
  sending.value = true; error.value = ''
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
      error.value = failure.message // Keep input after CONTACT_BLOCKED and other failures.
      if (failure.code === 'CONVERSATION_READ_ONLY' || failure.code === 'USER_BLOCKED') {
        const data = await api.history(id).catch(() => null)
        if (data && alive && selected === generation) current.value = data.conversation
      }
    }
  } finally { if (alive) sending.value = false }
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
  try {
    await loadList()
    if (route.query.conversation && /^\d+$/.test(route.query.conversation)) await select(route.query.conversation)
  } catch (failure) { error.value = failure.message }
  finally { loading.value = false }
  stopPolling = startPolling(refresh)
})
onUnmounted(() => { alive = false; generation++; stopPolling() })
</script>

<template>
  <main class="messages-page">
    <div class="page-heading"><div><p>校园集市 · 站内沟通</p><h1>消息中心 <span v-if="totalUnread">{{ totalUnread }} 条未读</span></h1></div><button class="m01-button" @click="error = ''; refresh()">刷新消息</button></div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div v-if="route.query.itemId && !current" class="consult"><p>即将咨询商品 #{{ route.query.itemId }}。商品信息由商品服务核验。</p><button class="m01-button primary" :disabled="loading" @click="startConsultation">确认咨询卖家</button></div>
    <section class="messenger" aria-label="站内消息">
      <aside class="threads"><h2>会话列表</h2><p v-if="loading">正在加载会话…</p><p v-else-if="!threads.length" class="empty">暂无会话。可从商品详情发起咨询。</p>
        <button v-for="thread in threads" :key="thread.id" class="thread" :class="{ selected: thread.id === current?.id }" :disabled="sending" @click="select(thread.id)">
          <strong>{{ thread.peer?.nickname || '账号不可用' }} <b v-if="thread.unreadCount">{{ thread.unreadCount }}</b></strong><span>{{ thread.itemTitle }}</span><small>{{ thread.lastMessagePreview || (thread.readOnly ? '只读会话' : '站内沟通') }}</small>
        </button>
        <button v-if="listBefore" class="m01-button" @click="loadList(true).catch(e => error = e.message)">更多会话</button>
      </aside>
      <div v-if="current" class="chat">
        <header>
          <div class="chat-identity"><RouterLink v-if="current.peer" class="peer" :to="peerProfileRoute(current)"><UserAvatar :url="current.peer.avatarUrl" :nickname="current.peer.nickname" :size="40" /><h2>{{ current.peer.nickname }}</h2></RouterLink><button v-if="current.peer" class="m13-action" :disabled="blockBusy" @click="toggleBlock"><AppIcon name="shield" :size="16" />{{ activelyBlocked ? '解除' : '拉黑' }}</button></div>
          <h2 v-if="!current.peer">账号不可用</h2>
          <CreditBadge v-if="current.peer" :client="creditClient" :user-id="Number(current.peer.id)" />
          <div class="product"><button type="button" class="product-link" @click="router.push(`/items/${current.itemId}`)"><img v-if="current.itemThumbnailUrl && current.itemThumbnailUrl.startsWith('/uploads/')" :src="current.itemThumbnailUrl" alt="商品缩略图" /><span><strong>{{ current.itemTitle }}</strong><span class="product-meta">商品 #{{ current.itemId }} · {{ current.itemPrice == null ? '价格待商品服务提供' : `¥${current.itemPrice}` }} · {{ ({on_sale:'在售',sold:'已售',off_shelf:'已下架'})[current.itemStatus] || '状态不可用' }}</span></span></button><button v-if="canOpenOrder(current)" class="m01-button" @click="orderOpen = true">确认下单</button></div>
          <CreateOrderDialog v-model="orderOpen" :item-id="current.itemId" @created="refresh" @conflict="refresh" />
        </header>
        <p v-if="current.readOnly" class="readonly" role="status">{{ readOnlyText(current.readOnlyReason) }}</p>
        <div ref="historyContainer" class="history" aria-label="聊天记录" @scroll="onHistoryScroll"><button v-if="before" class="m01-button" :disabled="switching" @click="older">查看更早消息</button><p v-if="!messages.length" class="empty">还没有消息，开始站内沟通吧。</p><MessageBubble v-for="(message, index) in messages" :key="message.id" :message="message" :mine="message.senderId === session.user?.userId" :show-time="showSystemTime(messages, index)" /></div>
        <button v-if="hasNewMessages" class="new-messages" type="button" @click="scrollToBottom">有新消息，查看最新</button>
        <form class="composer" @submit.prevent="send"><label for="message-content">发送消息</label><div v-if="showRiskBanner(risk, dismissedRisk)" class="risk" role="status"><span>请在站内沟通，谨慎对待站外联系和提前付款。</span><button type="button" @click="dismissedRisk = true" aria-label="关闭安全提示">×</button></div><textarea id="message-content" v-model="draft" :disabled="current.readOnly || sending" rows="3" placeholder="在站内约定价格、时间和地点，请勿发送外部联系方式。"></textarea><div><small :class="{ over: textLength(draft) > 500 }">{{ textLength(draft) }}/500 字</small><button class="m01-button primary" :disabled="!canSend">{{ sending ? '发送中…' : '发送消息' }}</button></div></form>
      </div>
      <div v-else class="choose"><h2>{{ switching ? '正在加载聊天记录' : '选择一个会话' }}</h2><p>与买家或卖家在站内安心沟通。</p></div>
    </section>
  </main>
</template>

<style scoped>
.product-link { flex:1; min-width:0; border:0; background:transparent; text-align:left; display:flex; align-items:center; gap:10px; cursor:pointer; }
.product-meta { display:block; font-size:12px; color:#64748b; margin-top:5px; }
.messages-page { width: min(1120px,100%); margin: 32px auto; padding: 0 24px; }
.page-heading { display: flex; justify-content: space-between; align-items: center; gap: 15px; margin-bottom: 20px; }
.page-heading p { color: #64748b; font-size: 12px; } h1 { font-size: 25px; margin: 6px 0; } h1 span { font-size: 12px; color: #4f46e5; } h2 { font-size: 16px; margin: 0 0 10px; }
.messenger { display: grid; grid-template-columns: 290px minmax(0,1fr); border: 1px solid #e2e8f0; border-radius: 24px; overflow: hidden; background: white; min-height: 570px; box-shadow: 0 6px 24px #18254b06; }
.threads { padding: 20px 14px; background: #f8fafc; border-right: 1px solid #edf0f5; }
.thread { width: 100%; text-align: left; display: flex; flex-direction: column; gap: 8px; border: 1px solid transparent; background: transparent; padding: 15px; border-radius: 14px; color: #334155; margin: 8px 0; }
.thread.selected { background: white; border-color: #c7d2fe; }.thread span { font-size: 12px; overflow-wrap: anywhere; }.thread small { color: #64748b; }.thread b { background: #e11d48; color: white; border-radius: 15px; padding: 2px 7px; font-size: 11px; }
.chat { display: flex; flex-direction: column; min-width: 0; }.chat header { padding: 20px 24px; border-bottom: 1px solid #edf0f5; }.chat header p { font-size: 12px; color: #64748b; margin: 0; }
.peer { display:flex; align-items:center; gap:12px; color:inherit; text-decoration:none; }.peer h2 { margin:0; }.product { display:flex; align-items:center; gap:12px; padding-top:15px; }.product img { width:48px; height:48px; object-fit:cover; border-radius:8px; }.product div { flex:1; min-width:0; }.product strong { font-size:13px; overflow-wrap:anywhere; }.product p { margin-top:5px!important; }.risk { background:#fffbeb; color:#92400e; border-radius:8px; padding:10px; font-size:12px; gap:8px; }.risk button { border:0; background:transparent; color:inherit; font-size:20px; }
.chat-identity{display:flex;align-items:center;justify-content:space-between;gap:12px}
.history { flex: 1; padding: 15px 24px; max-height: 440px; min-height: 240px; overflow-y: auto; }.composer { padding: 20px 24px; border-top: 1px solid #edf0f5; }.composer label { display: block; font-size: 12px; margin-bottom: 9px; color: #64748b; }.composer textarea { width: 100%; border: 1px solid #dce2ec; border-radius: 12px; padding: 12px; font: inherit; resize: vertical; }.composer > div { display: flex; align-items: center; justify-content: space-between; margin-top: 10px; }.composer small { color: #64748b; }.composer .over { color: #be123c; }
.new-messages { align-self:center; border:1px solid #c7d2fe; border-radius:18px; background:#eef2ff; color:#4338ca; padding:7px 14px; font-size:12px; }
.empty,.choose p { color: #64748b; font-size: 13px; line-height: 1.8; }.choose { display: grid; place-content: center; padding: 30px; text-align: center; }.error { background: #fff1f2; color: #9f1239; padding: 14px; border-radius: 12px; font-size: 14px; }.readonly,.consult { padding: 14px 24px; background: #fffbeb; color: #92400e; font-size: 13px; }.consult { margin-bottom: 16px; border-radius: 14px; }
@media(max-width:700px) { .product-link { flex:1; min-width:0; border:0; background:transparent; text-align:left; display:flex; align-items:center; gap:10px; cursor:pointer; }
.product-meta { display:block; font-size:12px; color:#64748b; margin-top:5px; }
.messages-page { padding: 0 12px; margin: 20px auto; }.messenger { grid-template-columns: 1fr; }.threads { max-height: 230px; overflow-y: auto; border-bottom: 1px solid #edf0f5; }.chat header,.composer,.history { padding: 16px; }.page-heading { align-items: flex-start; }h1 { font-size: 21px; } }
</style>
