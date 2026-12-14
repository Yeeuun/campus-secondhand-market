<script setup>
import { computed } from 'vue'
import OrderCover from './OrderCover.vue'
import { ACTION_LABEL, ORDER_STATUS, appointmentExpired, availableActions, formatDateTime } from '../../utils/orderPresentation.js'

const props = defineProps({ order: { type: Object, required: true }, role: { type: String, required: true }, busy: Boolean })
const emit = defineEmits(['operate', 'detail'])
const actions = computed(() => availableActions(props.order, props.role))
const status = computed(() => ORDER_STATUS[props.order.status] || { label: props.order.status, tone: 'muted' })
const ownConfirmed = computed(() => props.role === 'buyer' ? !!props.order.buyerConfirmedAt : !!props.order.sellerConfirmedAt)
</script>

<template>
  <article class="order-card">
    <div class="order-card-top">
      <div class="order-id"><span class="order-id-dot" aria-hidden="true"></span>订单 #{{ order.orderId }} <span class="middle-dot">·</span> 商品编号 {{ order.itemId }}</div>
      <span class="status-pill" :class="`tone-${status.tone}`">{{ status.label }}</span>
    </div>
    <div class="order-card-body">
      <OrderCover :src="order.itemCoverSnapshot" :title="order.itemTitleSnapshot" />
      <div class="order-main">
        <div class="item-title-row"><h3>{{ order.itemTitleSnapshot }}</h3><span class="item-caption">¥{{ Number(order.itemPriceSnapshot).toFixed(2) }}</span></div>
        <p v-if="appointmentExpired(order)" class="detail-warning">预约时间已过，不能接单</p>
        <div class="order-meta"><span class="meta-icon" aria-hidden="true">◷</span><span>预约时间</span><strong>{{ formatDateTime(order.appointTime) }}</strong></div>
        <div class="order-meta"><span class="meta-icon" aria-hidden="true">⌖</span><span>交易地点</span><strong>{{ order.appointPlace }}</strong></div>
        <div v-if="order.status === 'pending_trade' || order.status === 'completed'" class="confirm-row">
          <span class="confirm-chip" :class="{ checked: order.buyerConfirmedAt }"><i aria-hidden="true">{{ order.buyerConfirmedAt ? '✓' : '·' }}</i>买家{{ order.buyerConfirmedAt ? '已确认' : '待确认' }}</span>
          <span class="confirm-line" aria-hidden="true"></span>
          <span class="confirm-chip" :class="{ checked: order.sellerConfirmedAt }"><i aria-hidden="true">{{ order.sellerConfirmedAt ? '✓' : '·' }}</i>卖家{{ order.sellerConfirmedAt ? '已确认' : '待确认' }}</span>
          <span v-if="ownConfirmed && order.status === 'pending_trade'" class="own-confirmed">我已确认</span>
        </div>
      </div>
    </div>
    <div class="order-card-bottom">
      <div class="counterparty">{{ role === 'buyer' ? '卖家' : '买家' }}编号 {{ role === 'buyer' ? order.sellerId : order.buyerId }} <span>· 资料待 A 模块接入</span></div>
      <div class="order-actions">
        <RouterLink v-if="order.status === 'completed'" class="action-btn" :to="`/orders/${order.orderId}/review`">评价交易</RouterLink>
        <RouterLink class="action-btn" :to="{ path: '/reports/new', query: { targetType: 'order', targetId: order.orderId } }">举报订单</RouterLink>
        <button type="button" class="action-btn" @click="emit('detail', order.orderId)">查看详情</button>
        <span v-if="actions.length === 0" class="closed-note">此订单暂无可用操作</span>
        <button v-for="action in actions" :key="action" type="button" class="action-btn" :class="{ primary: action === 'accept' || action === 'complete' }" :disabled="busy" @click="emit('operate', { order, action })">{{ busy ? '处理中…' : ACTION_LABEL[action] }}</button>
      </div>
    </div>
  </article>
</template>
