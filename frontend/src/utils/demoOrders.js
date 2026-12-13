// Development-only in-memory store. Imported dynamically only in Vite dev mode.
const seed = [
  { orderId: 1042, itemId: 218, buyerId: 2, sellerId: 1, status: 'pending_trade', appointTime: '2026-12-15T16:30:00', appointPlace: '图书馆南门', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1038, itemId: 176, buyerId: 2, sellerId: 3, status: 'pending_confirm', appointTime: '2026-12-16T12:00:00', appointPlace: '大学生活动中心一楼', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1026, itemId: 151, buyerId: 2, sellerId: 4, status: 'completed', appointTime: '2026-12-10T18:00:00', appointPlace: '东区宿舍楼下', buyerConfirmedAt: '2026-12-10T18:12:00', sellerConfirmedAt: '2026-12-10T18:15:00' },
  { orderId: 1018, itemId: 132, buyerId: 5, sellerId: 2, status: 'pending_confirm', appointTime: '2026-12-17T14:00:00', appointPlace: '校门口服务站', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1012, itemId: 119, buyerId: 6, sellerId: 2, status: 'rejected', appointTime: '2026-12-11T10:00:00', appointPlace: '教学楼 A 座', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1008, itemId: 108, buyerId: 2, sellerId: 7, status: 'cancelled', appointTime: '2026-12-09T15:00:00', appointPlace: '二食堂门口', buyerConfirmedAt: null, sellerConfirmedAt: null },
]
const orders = seed.map(order => ({ ...order }))
let nextId = 1043
const actorId = 2 // Only in isolated development data; never sent to backend.

export function demoPage(role, page, pageSize) {
  const rows = orders.filter(row => role === 'buyer' ? row.buyerId === actorId : row.sellerId === actorId)
  return { items: rows.slice((page - 1) * pageSize, page * pageSize).map(row => ({ ...row })), total: rows.length }
}

export function demoCreate({ itemId, appointTime, appointPlace }) {
  if (!Number.isSafeInteger(Number(itemId)) || Number(itemId) <= 0) throw new Error('商品编号无效')
  const order = { orderId: nextId++, itemId: Number(itemId), buyerId: actorId, sellerId: 1,
    status: 'pending_confirm', appointTime, appointPlace, buyerConfirmedAt: null, sellerConfirmedAt: null }
  orders.unshift(order)
  return { orderId: order.orderId, status: order.status }
}

export function demoOperate(orderId, action, role) {
  const order = orders.find(row => row.orderId === Number(orderId))
  if (!order) throw { status: 404, message: '演示订单不存在' }
  const participant = role === 'buyer' ? order.buyerId === actorId : order.sellerId === actorId
  if (!participant) throw { status: 403, message: '无权操作此订单' }
  const conflict = () => { throw { status: 409, message: '订单状态已变化，请刷新' } }
  if (action === 'accept' || action === 'reject') {
    if (role !== 'seller' || order.status !== 'pending_confirm') conflict()
    order.status = action === 'accept' ? 'pending_trade' : 'rejected'
    if (action === 'accept') {
      orders.filter(row => row.itemId === order.itemId && row.orderId !== order.orderId && row.status === 'pending_confirm')
        .forEach(row => { row.status = 'cancelled' })
    }
  } else if (action === 'cancel') {
    if (!['pending_confirm', 'pending_trade'].includes(order.status)) conflict()
    order.status = 'cancelled'
  } else if (action === 'complete') {
    if (order.status !== 'pending_trade') conflict()
    const field = role === 'buyer' ? 'buyerConfirmedAt' : 'sellerConfirmedAt'
    if (!order[field]) order[field] = new Date().toISOString().slice(0, 19)
    if (order.buyerConfirmedAt && order.sellerConfirmedAt) order.status = 'completed'
  } else throw new Error('未知操作')
  return { orderId: order.orderId, status: order.status }
}
