<script setup>
import { computed } from 'vue'
import OrderCover from './OrderCover.vue'
import { ACTION_LABEL, CANCEL_BY, ORDER_STATUS, appointmentExpired, availableActions, formatDateTime } from '../../utils/orderPresentation.js'
import { orderErrorMessage } from '../../utils/orderErrors.js'
const props = defineProps({ modelValue: Boolean, order: Object, role: String, loading: Boolean, error: Object, busy: Boolean })
const emit = defineEmits(['update:modelValue', 'operate', 'retry'])
const actions = computed(() => props.order ? availableActions(props.order, props.role) : [])
const status = computed(() => ORDER_STATUS[props.order?.status]?.label || props.order?.status)
</script>

<template>
  <el-dialog :model-value="modelValue" title="订单详情" width="min(620px, calc(100vw - 28px))" @update:model-value="emit('update:modelValue', $event)">
    <div v-if="loading" class="detail-state">正在加载订单…</div>
    <div v-else-if="error" class="detail-state" role="alert">{{ orderErrorMessage(error) }} <button class="action-btn" @click="emit('retry')">重试</button></div>
    <template v-else-if="order">
      <div class="detail-item"><OrderCover :src="order.itemCoverSnapshot" :title="order.itemTitleSnapshot" /><div><div class="section-kicker">订单 #{{ order.orderId }} · 商品 #{{ order.itemId }}</div><h3>{{ order.itemTitleSnapshot }}</h3><strong class="detail-price">¥{{ Number(order.itemPriceSnapshot).toFixed(2) }}</strong></div><span class="status-pill" :class="`tone-${ORDER_STATUS[order.status]?.tone || 'muted'}`">{{ status }}</span></div>
      <p v-if="appointmentExpired(order)" class="detail-warning" role="status">预约时间已过，不能接单；可拒绝或取消申请。</p>
      <div class="detail-grid"><div><span>预约时间</span><strong>{{ formatDateTime(order.appointTime) }}</strong></div><div><span>交易地点</span><strong>{{ order.appointPlace }}</strong></div><div><span>买家编号</span><strong>{{ order.buyerId }}</strong></div><div><span>卖家编号</span><strong>{{ order.sellerId }}</strong></div></div>
      <h4>交易进度</h4>
      <ul class="detail-timeline"><li v-if="order.createdAt">创建申请 <time>{{ formatDateTime(order.createdAt) }}</time></li><li v-if="order.agreedAt">卖家接单 <time>{{ formatDateTime(order.agreedAt) }}</time></li><li v-if="order.buyerConfirmedAt">买家确认 <time>{{ formatDateTime(order.buyerConfirmedAt) }}</time></li><li v-if="order.sellerConfirmedAt">卖家确认 <time>{{ formatDateTime(order.sellerConfirmedAt) }}</time></li><li v-if="order.completedAt">订单完成 <time>{{ formatDateTime(order.completedAt) }}</time></li><li v-if="order.status === 'cancelled'"><span>已取消<span v-if="CANCEL_BY[order.cancelBy]"> · {{ CANCEL_BY[order.cancelBy] }}</span></span><time v-if="order.cancelledAt">{{ formatDateTime(order.cancelledAt) }}</time><p v-if="order.cancelReason" class="detail-cancel-reason">{{ order.cancelReason }}</p></li><li v-if="order.status === 'rejected'">卖家已拒绝</li></ul>
      <p class="detail-confirm">买家{{ order.buyerConfirmedAt ? '已确认' : '未确认' }} · 卖家{{ order.sellerConfirmedAt ? '已确认' : '未确认' }}<span v-if="order.updatedAt"> · 最后更新 {{ formatDateTime(order.updatedAt) }}</span></p>
      <div class="detail-reserved"><slot v-if="order.status === 'completed'" name="review" :order="order">评价功能待接入</slot><span v-if="order.status === 'completed'"> · </span><slot name="report" :order="order">举报功能待接入</slot></div>
      <div class="dialog-actions"><button v-for="action in actions" :key="action" class="action-btn" :class="{ primary: action === 'accept' || action === 'complete' }" :disabled="busy" @click="emit('operate', { order, action })">{{ busy ? '处理中…' : ACTION_LABEL[action] }}</button></div>
    </template>
  </el-dialog>
</template>
