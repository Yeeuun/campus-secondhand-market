<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { listOrders, getOrder, acceptOrder, rejectOrder, cancelOrder, completeOrder } from '../../api/orders.js'
import { conversationOrderScope, matchesConversationOrder, loadConversationOrders, conversationOrderActions, conversationTradeProgress, groupConversationOrders } from '../../utils/conversationOrders.js'
import { ORDER_STATUS, formatDateTime, appointmentExpired } from '../../utils/orderPresentation.js'
import { startPolling } from '../../utils/messages.js'
import OrderDetailDialog from './OrderDetailDialog.vue'

const props = defineProps({ thread: { type: Object, required: true }, userId: Number })
const emit = defineEmits(['changed'])
const scope = computed(() => conversationOrderScope(props.thread, props.userId))
const blocked = computed(() => props.thread.readOnlyReason === 'USER_BLOCKED')
const orders = ref([]), loadError = ref(''), actionError = ref(''), busy = ref(false)
const expanded = ref(false), notice = ref('')
const mobileOpen = ref(new Set())
const groups = computed(() => groupConversationOrders(orders.value))
function toggleOrder(id) {
  const next = new Set(mobileOpen.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  mobileOpen.value = next
}
const detailOpen = ref(false), detail = ref(null), detailError = ref(null), detailLoading = ref(false), detailId = ref(null)
let alive = true, sequence = 0, detailSequence = 0, stop = () => {}

async function reload() {
  if (!scope.value || busy.value) return
  const selected = ++sequence
  try {
    const rows = await loadConversationOrders(listOrders, scope.value)
    if (alive && selected === sequence) { orders.value = rows; loadError.value = '' }
  } catch (error) {
    if (alive && selected === sequence) { orders.value = []; loadError.value = error.message || '订单加载失败，请重试。' }
  }
}
defineExpose({ reload })
onMounted(() => { reload(); stop = startPolling(reload) })
onUnmounted(() => { alive = false; sequence++; detailSequence++; stop() })

function actions(order) {
  return conversationOrderActions(order, scope.value, blocked.value || props.thread.readOnlyReason === 'ACCOUNT_UNAVAILABLE')
}
function canAccept(order) {
  return !props.thread.readOnly && props.thread.itemStatus === 'on_sale' && !appointmentExpired(order)
}
function acceptHint(order) {
  if (blocked.value) return '双方存在屏蔽关系，无法确认订单。'
  if (props.thread.readOnly) return '当前会话为只读，无法确认订单。'
  if (props.thread.itemStatus === 'sold') return '商品已售，无法确认订单。'
  if (props.thread.itemStatus !== 'on_sale') return '商品当前不可交易，无法确认订单。'
  if (appointmentExpired(order)) return '预约时间已过，无法确认订单。'
  return ''
}
async function operate(order, action) {
  if (busy.value || !actions(order).includes(action) || (action === 'accept' && !canAccept(order))) return
  const labels = { accept: '确认接单', reject: '拒绝订单', cancel: '取消订单', complete: '确认交易完成' }
  sequence++
  busy.value = true
  actionError.value = ''
  notice.value = ''
  try {
    await ElMessageBox.confirm('确定要' + labels[action] + ' #' + order.orderId + ' 吗？', '请确认订单操作', {
      confirmButtonText: labels[action], cancelButtonText: '返回', type: 'warning'
    })
    if (!alive || !actions(order).includes(action) || (action === 'accept' && !canAccept(order))) return
    const result = await ({ accept: acceptOrder, reject: rejectOrder, cancel: cancelOrder, complete: completeOrder })[action](order.orderId)
    if (alive) {
      notice.value = action === 'complete'
        ? (result?.status === 'completed' ? '订单 #' + order.orderId + ' 已完成，可展开其他订单查看。' : '订单 #' + order.orderId + ' 已确认，等待对方确认。')
        : '订单 #' + order.orderId + ' 操作成功。'
      emit('changed')
    }
  } catch (error) {
    if (alive && error !== 'cancel' && error !== 'close') {
      actionError.value = error.message || '订单操作失败，请刷新后重试。'
      emit('changed')
    }
  } finally {
    if (alive) { busy.value = false; await reload(); if (detailOpen.value && detailId.value) await viewOrder({ orderId: detailId.value }) }
  }
}
async function viewOrder(order) {
  detailId.value = order.orderId
  const selected = ++detailSequence
  detailOpen.value = true; detail.value = null; detailError.value = null; detailLoading.value = true
  try {
    const result = await getOrder(order.orderId)
    if (!matchesConversationOrder(result, scope.value)) throw new Error('订单与当前会话不匹配。')
    if (alive && selected === detailSequence) detail.value = result
  } catch (error) {
    if (alive && selected === detailSequence) detailError.value = error
  } finally { if (alive && selected === detailSequence) detailLoading.value = false }
}
</script>

<template>
  <section v-if="scope && (orders.length || loadError || actionError || notice)" class="conversation-orders" aria-label="会话关联订单">
    <p v-if="notice" class="order-notice" role="status">{{ notice }}</p>
    <p v-if="actionError" class="order-error" role="alert">{{ actionError }}</p>
    <p v-if="loadError" class="order-error" role="alert">{{ loadError }} <button type="button" @click="reload">重试</button></p>
    <div class="order-section-title" v-if="groups.current.length">进行中订单 · {{ groups.current.length }}</div>
    <template v-for="group in ['current', 'other']" :key="group">
      <button v-if="group === 'other' && groups.other.length" type="button" class="other-toggle"
        :aria-expanded="expanded" aria-controls="other-conversation-orders" @click="expanded = !expanded">
        {{ expanded ? '收起其他订单' : '查看其他订单' }}（{{ groups.other.length }}）
      </button>
      <div v-show="group === 'current' || expanded" :id="group === 'other' ? 'other-conversation-orders' : undefined" class="order-list">
    <article v-for="order in groups[group]" :key="order.orderId" class="conversation-order">
      <div class="order-heading">
        <strong>订单 #{{ order.orderId }}</strong>
        <span class="order-status">{{ ORDER_STATUS[order.status]?.label || order.status }}</span>
        <button type="button" class="order-mobile-toggle" :aria-expanded="mobileOpen.has(order.orderId)"
          :aria-label="'订单 #' + order.orderId + (mobileOpen.has(order.orderId) ? ' 收起操作' : ' 操作')"
          :aria-controls="'order-actions-' + order.orderId" @click="toggleOrder(order.orderId)">
          {{ mobileOpen.has(order.orderId) ? '收起操作' : '操作' }}
        </button>
      </div>
      <div class="order-facts">
        <span>成交价 ¥{{ Number(order.itemPriceSnapshot).toFixed(2) }}</span>
        <span>面交 {{ formatDateTime(order.appointTime) }}</span>
        <span>地点 {{ order.appointPlace || '—' }}</span>
      </div>
      <p v-if="conversationTradeProgress(order, scope) === 'awaiting-other'" class="trade-progress" role="status">我已确认交易完成，等待对方确认</p>
      <p v-else-if="conversationTradeProgress(order, scope) === 'awaiting-refresh'" class="trade-progress" role="status">双方已确认，等待订单状态更新</p>
      <p v-else-if="conversationTradeProgress(order, scope) === 'completed'" class="trade-progress" role="status">交易已完成</p>
      <p v-else-if="order.status === 'pending_trade' && !conversationTradeProgress(order, scope)" class="order-hint">确认状态暂不可用，请刷新订单。</p>
      <p v-if="order.status === 'pending_confirm' && scope.role === 'seller' && acceptHint(order)" class="order-hint">{{ acceptHint(order) }}</p>
      <div class="order-controls" :id="'order-actions-' + order.orderId" :class="{ 'mobile-open': mobileOpen.has(order.orderId) }">
        <button type="button" @click="viewOrder(order)">查看订单</button>
        <button v-for="action in actions(order)" :key="action" type="button"
          :class="{ primary: action === 'accept' || action === 'complete' }" :disabled="busy || (action === 'accept' && !canAccept(order))"
          @click="operate(order, action)">{{ busy ? '处理中…' : ({ accept: '确认接单', reject: '拒绝订单', cancel: '取消订单', complete: '确认交易完成' })[action] }}</button>
      </div>
    </article>
      </div>
    </template>
    <OrderDetailDialog v-model="detailOpen" :order="detail" :role="scope.role" :loading="detailLoading"
      :error="detailError" view-only @retry="viewOrder({ orderId: detailId })" />
  </section>
</template>

<style scoped>
.conversation-orders { flex:none; display:grid; gap:5px; padding:7px 20px; background:#f8f9ff; max-height:min(28dvh, 250px); overflow-y:auto; overscroll-behavior:contain; }
.order-section-title { color:#64748b; font-size:12px; font-weight:600; }
.order-list { display:grid; gap:4px; }
.order-list:empty { display:none; }
.conversation-order { border: 1px solid #dce3f5; background: white; border-radius: 8px; padding: 6px 9px; display:flex; flex-wrap:wrap; align-items:center; gap:3px 10px; }
.order-heading, .order-facts, .order-controls { display: flex; align-items: center; flex-wrap: wrap; gap: 5px 12px; }
.order-heading { color: #334155; font-size: 13px; }
.order-status { color: #4338ca; font-size: 12px; }
.order-facts { color: #475569; font-size: 12px; overflow-wrap: anywhere; }
.order-controls { margin-left:auto; gap: 6px; }
.other-toggle { justify-self:start; border:0; background:transparent; color:#4338ca; font:inherit; font-size:12px; padding:3px 0; cursor:pointer; }
.other-toggle:focus-visible { outline:2px solid #6366f1; outline-offset:2px; }
.order-notice { margin:0; color:#166534; font-size:12px; }
.order-mobile-toggle { display:none; }
@media (max-width:760px) {
  .conversation-orders { padding:6px 12px; max-height:25dvh; }
  .conversation-order { gap:3px; padding:5px 8px; }
  .order-heading, .order-facts { width:100%; }
  .order-heading { gap:6px; }
  .order-mobile-toggle { display:block; margin-left:auto; border:0; background:transparent; color:#4338ca; font:inherit; font-size:12px; padding:3px; cursor:pointer; }
  .order-controls { margin-left:0; }
  .order-controls:not(.mobile-open) { display:none; }
}
.order-controls button, .order-error button { border: 1px solid #c7d2fe; border-radius: 7px; color: #4338ca; background: white; padding: 4px 9px; font: inherit; font-size: 12px; cursor: pointer; }
.order-controls button.primary { color: white; background: #4f46e5; }
.order-controls button:disabled { opacity: .55; cursor: not-allowed; }
.order-error, .order-hint { margin: 4px 0 0; color: #92400e; font-size: 12px; }
.trade-progress { margin:0; color:#0f766e; font-size:12px; font-weight:600; }
.order-error { color: #9f1239; }
</style>
