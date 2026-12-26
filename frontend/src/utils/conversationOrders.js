const positiveId = value => Number.isSafeInteger(value) && value > 0

// M05 uniquely identifies a conversation by item and buyer. M04 also returns the seller.
export function conversationOrderScope(thread, userId) {
  const peerId = thread?.peer?.id
  if (!positiveId(thread?.itemId) || !positiveId(userId) || !positiveId(peerId) ||
      userId === peerId || typeof thread.buyer !== 'boolean') return null
  return {
    itemId: thread.itemId,
    buyerId: thread.buyer ? userId : peerId,
    sellerId: thread.buyer ? peerId : userId,
    role: thread.buyer ? 'buyer' : 'seller'
  }
}

export function matchesConversationOrder(order, scope) {
  return Boolean(scope && positiveId(order?.orderId) && order.itemId === scope.itemId &&
    order.buyerId === scope.buyerId && order.sellerId === scope.sellerId)
}

// The M04 list is paginated and a conversation can have several historical orders.
export async function loadConversationOrders(listOrders, scope) {
  if (!scope) return []
  const pageSize = 100, found = new Map()
  let page = 1, total = Infinity
  while ((page - 1) * pageSize < total) {
    const response = await listOrders({ role: scope.role, page, pageSize })
    if (!Array.isArray(response?.items) || !Number.isSafeInteger(response.total) || response.total < 0)
      throw new Error('订单列表返回格式异常，请刷新重试。')
    total = Math.min(total, response.total)
    for (const order of response.items) {
      if (matchesConversationOrder(order, scope)) found.set(order.orderId, order)
    }
    if (!response.items.length) break
    page++
  }
  return [...found.values()].sort((a, b) => b.orderId - a.orderId)
}

export function conversationOrderActions(order, scope, blocked) {
  if (!matchesConversationOrder(order, scope)) return []
  // FR-P2-13-03 permits rejecting or cancelling an existing request after blocking.
  if (scope.role === 'seller' && order.status === 'pending_confirm') return blocked ? ['reject'] : ['accept', 'reject']
  if (order.status === 'pending_trade') {
    const progress = conversationTradeProgress(order, scope)
    return [...(progress === 'awaiting-self' ? ['complete'] : []), ...(scope.role === 'buyer' ? ['cancel'] : [])]
  }
  if (scope.role === 'buyer' && order.status === 'pending_confirm') return ['cancel']
  return []
}

export function conversationTradeProgress(order, scope) {
  if (!matchesConversationOrder(order, scope)) return null
  if (order.status === 'completed') return 'completed'
  if (order.status !== 'pending_trade' || !['buyer', 'seller'].includes(scope.role) ||
      !Object.hasOwn(order, 'buyerConfirmedAt') || !Object.hasOwn(order, 'sellerConfirmedAt')) return null
  const own = scope.role === 'buyer' ? order.buyerConfirmedAt : order.sellerConfirmedAt
  const other = scope.role === 'buyer' ? order.sellerConfirmedAt : order.buyerConfirmedAt
  if (own && !other) return 'awaiting-other'
  if (!own) return 'awaiting-self'
  return 'awaiting-refresh'
}

// Keep every ongoing order visible. Completed and closed orders remain available on demand.
export function groupConversationOrders(orders) {
  const current = [], other = []
  for (const order of orders) {
    if (['pending_confirm', 'pending_trade'].includes(order.status)) current.push(order)
    else other.push(order)
  }
  return { current, other }
}
