<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import OrderCover from './OrderCover.vue'
import { dClient } from '../../api/d.js'
import { ACTION_LABEL, CANCEL_BY, ORDER_STATUS, appointmentExpired, availableActions, formatDateTime } from '../../utils/orderPresentation.js'
import { orderErrorMessage } from '../../utils/orderErrors.js'
const props = defineProps({ modelValue: Boolean, order: Object, role: String, loading: Boolean, error: Object, busy: Boolean, viewOnly: Boolean })
const emit = defineEmits(['update:modelValue', 'operate', 'retry'])
const actions = computed(() => props.order && !props.viewOnly ? availableActions(props.order, props.role) : [])
const status = computed(() => ORDER_STATUS[props.order?.status]?.label || props.order?.status)
const eligibility = ref(null)
const eligibilityLoading = ref(false)
const eligibilityError = ref(false)
const showReview = ref(false)
let eligibilitySequence = 0

async function loadEligibility() {
  const current = ++eligibilitySequence
  eligibility.value = null
  eligibilityError.value = false
  showReview.value = false
  if (!props.modelValue || props.loading || props.error || props.order?.status !== 'completed') {
    eligibilityLoading.value = false
    return
  }
  const orderId = props.order.orderId
  eligibilityLoading.value = true
  try {
    const result = await dClient.eligibility(orderId)
    if (current === eligibilitySequence) eligibility.value = result
  } catch {
    if (current === eligibilitySequence) eligibilityError.value = true
  } finally {
    if (current === eligibilitySequence) eligibilityLoading.value = false
  }
}
watch(() => [props.modelValue, props.loading, props.error, props.order?.orderId, props.order?.status], loadEligibility, { immediate: true })
onBeforeUnmount(() => { eligibilitySequence++ })
const reviewLevel = computed(() => ({ good: '好评', medium: '中评', bad: '差评' })[eligibility.value?.review?.level] || '评价')
</script>

<template>
  <el-dialog :model-value="modelValue" class="m04-order-detail-dialog" title="订单详情" width="min(620px, calc(100vw - 28px))" @update:model-value="emit('update:modelValue', $event)">
    <div v-if="loading" class="detail-state">正在加载订单…</div>
    <div v-else-if="error" class="detail-state" role="alert">{{ orderErrorMessage(error) }} <button class="action-btn" @click="emit('retry')">重试</button></div>
    <template v-else-if="order">
      <div class="detail-item"><OrderCover :src="order.itemCoverSnapshot" :title="order.itemTitleSnapshot" /><div><div class="section-kicker">订单 #{{ order.orderId }}</div><h3>{{ order.itemTitleSnapshot }}</h3><strong class="detail-price">¥{{ Number(order.itemPriceSnapshot).toFixed(2) }}</strong></div><span class="status-pill" :class="`tone-${ORDER_STATUS[order.status]?.tone || 'muted'}`">{{ status }}</span></div>
      <p v-if="appointmentExpired(order)" class="detail-warning" role="status">预约时间已过，不能接单；可拒绝或取消申请。</p>
      <div class="detail-grid"><div><span>预约时间</span><strong>{{ formatDateTime(order.appointTime) }}</strong></div><div><span>交易地点</span><strong>{{ order.appointPlace }}</strong></div><div><span>买家</span><strong><RouterLink :to="{ name: 'public-profile', params: { id: order.buyerId } }">{{ order.buyerNickname || '昵称暂不可用' }}</RouterLink></strong></div><div><span>卖家</span><strong><RouterLink :to="{ name: 'public-profile', params: { id: order.sellerId } }">{{ order.sellerNickname || '昵称暂不可用' }}</RouterLink></strong></div></div>
      <h4>交易进度</h4>
      <ul class="detail-timeline"><li v-if="order.createdAt">创建申请 <time>{{ formatDateTime(order.createdAt) }}</time></li><li v-if="order.agreedAt">卖家接单 <time>{{ formatDateTime(order.agreedAt) }}</time></li><li v-if="order.buyerConfirmedAt">买家确认 <time>{{ formatDateTime(order.buyerConfirmedAt) }}</time></li><li v-if="order.sellerConfirmedAt">卖家确认 <time>{{ formatDateTime(order.sellerConfirmedAt) }}</time></li><li v-if="order.completedAt">订单完成 <time>{{ formatDateTime(order.completedAt) }}</time></li><li v-if="order.status === 'cancelled'"><span>已取消<span v-if="CANCEL_BY[order.cancelBy]"> · {{ CANCEL_BY[order.cancelBy] }}</span></span><time v-if="order.cancelledAt">{{ formatDateTime(order.cancelledAt) }}</time><p v-if="order.cancelReason" class="detail-cancel-reason">{{ order.cancelReason }}</p></li><li v-if="order.status === 'rejected'">卖家已拒绝</li></ul>
      <p class="detail-confirm">买家{{ order.buyerConfirmedAt ? '已确认' : '未确认' }} · 卖家{{ order.sellerConfirmedAt ? '已确认' : '未确认' }}<span v-if="order.updatedAt"> · 最后更新 {{ formatDateTime(order.updatedAt) }}</span></p>
      <div class="detail-reserved">
        <div v-if="order.status === 'completed'" class="detail-review" aria-live="polite">
          <span v-if="eligibilityLoading" role="status">正在查询评价资格…</span>
          <span v-else-if="eligibilityError" role="alert">评价资格暂时无法查询 <button type="button" class="action-btn" @click="loadEligibility">重试</button></span>
          <template v-else-if="eligibility">
            <RouterLink v-if="eligibility.canReview" class="action-btn" :to="{ name: 'review', params: { orderId: order.orderId } }">去评价</RouterLink>
            <template v-else-if="eligibility.reason === 'REVIEW_EXISTS'">
              <span>已评价</span>
              <button v-if="eligibility.review" type="button" class="action-btn" :aria-expanded="showReview" @click="showReview = !showReview">{{ showReview ? '收起评价' : '查看已有评价' }}</button>
              <div v-if="showReview && eligibility.review" class="detail-review-content">
                <strong>{{ reviewLevel }}</strong><span v-if="eligibility.review.isAutoGood"> · 默认评价</span>
                <p>{{ eligibility.review.content || '（无文字评价）' }}</p>
                <time v-if="eligibility.review.createdAt">{{ formatDateTime(eligibility.review.createdAt) }}</time>
                <div v-if="eligibility.review.images?.length" class="detail-review-images"><a v-for="image in eligibility.review.images" :key="image" :href="image" target="_blank" rel="noopener noreferrer"><img :src="image" alt="评价图片" /></a></div>
              </div>
            </template>
            <span v-else-if="eligibility.reason === 'REVIEW_EXPIRED'">评价已截止</span>
            <span v-else>当前无法评价</span>
          </template>
        </div>
        <RouterLink class="action-btn" :to="{ path: '/reports/new', query: { targetType: 'order', targetId: order.orderId, orderId: order.orderId, returnTo: '/orders' } }">举报订单</RouterLink>
      </div>
      <div class="dialog-actions"><button v-for="action in actions" :key="action" class="action-btn" :class="{ primary: action === 'accept' || action === 'complete' }" :disabled="busy" @click="emit('operate', { order, action })">{{ busy ? '处理中…' : ACTION_LABEL[action] }}</button></div>
    </template>
  </el-dialog>
</template>

<style scoped>
.detail-reserved { display: flex; flex-wrap: wrap; align-items: flex-start; gap: 12px; }
.detail-review { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.detail-reserved .action-btn { display: inline-block; text-decoration: none; cursor: pointer; }
.detail-review-content { flex-basis: 100%; padding: 10px 12px; border-radius: 9px; background: #f7f9fc; color: #334155; overflow-wrap: anywhere; }
.detail-review-content p { margin: 6px 0; white-space: pre-wrap; }
.detail-review-images { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.detail-review-images img { width: 64px; height: 64px; object-fit: cover; border-radius: 6px; }
:global(.m04-order-detail-dialog.el-dialog) { --el-dialog-margin-top: 5vh; display: flex; flex-direction: column; max-height: 90vh; max-height: 90dvh; border-radius: 20px; padding: 22px 24px; color: #0f172a; }
:global(.m04-order-detail-dialog .el-dialog__header) { flex: 0 0 auto; margin: 0; padding: 0 32px 18px 0; border-bottom: 1px solid #edf0f5; }
:global(.m04-order-detail-dialog .el-dialog__headerbtn) { top: 12px; right: 12px; }
:global(.m04-order-detail-dialog .el-dialog__body) { min-height: 0; overflow-y: auto; overflow-x: hidden; padding: 18px 0 0; color: #334155; }
:global(.m04-order-detail-dialog .detail-price) { color: #4f46e5; }
:global(.m04-order-detail-dialog .detail-grid) { background: #f7f9fc; }
:global(.m04-order-detail-dialog .action-btn) { border: 1px solid #dce2ec; border-radius: 10px; background: #fff; color: #475569; padding: 8px 12px; cursor: pointer; font-size: 12px; }
:global(.m04-order-detail-dialog .action-btn:hover:not(:disabled)) { background: #f1f5ff; border-color: #bec9ef; }
:global(.m04-order-detail-dialog .dialog-actions .action-btn.primary) { border-color: transparent; color: #fff; background: linear-gradient(100deg, #4f46e5, #2563eb); }
@media (max-width: 560px) { :global(.m04-order-detail-dialog.el-dialog) { padding: 18px; } }
</style>
