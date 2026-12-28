export const ORDER_STATUS = Object.freeze({
  pending_confirm: { label: '待卖家确认', tone: 'amber' },
  pending_trade: { label: '待线下交易', tone: 'teal' },
  completed: { label: '已完成', tone: 'green' },
  rejected: { label: '已拒绝', tone: 'muted' },
  cancelled: { label: '已取消', tone: 'muted' },
})

export const CANCEL_BY = Object.freeze({
  buyer: '买家', seller: '卖家', admin: '管理员', system: '系统',
})

export function appointmentExpired(order, now = Date.now()) {
  if (order.status !== 'pending_confirm' || !order.appointTime) return false
  const time = new Date(order.appointTime).getTime()
  return Number.isFinite(time) && time <= now
}

export function availableActions(order, role) {
  if (order.status === 'pending_confirm') {
    return role === 'seller' ? (appointmentExpired(order) ? ['reject', 'cancel'] : ['accept', 'reject', 'cancel']) : ['cancel']
  }
  if (order.status === 'pending_trade') {
    const confirmed = role === 'buyer' ? order.buyerConfirmedAt : order.sellerConfirmedAt
    return confirmed ? ['cancel'] : ['complete', 'cancel']
  }
  return []
}

export const ACTION_LABEL = Object.freeze({
  accept: '确认接单', reject: '拒绝申请', cancel: '取消订单', complete: '确认完成',
})

export function formatDateTime(value) {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 16)
}
