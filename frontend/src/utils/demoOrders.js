// Development display only. Never use as a fallback after an API error.
export const DEMO_ORDERS = Object.freeze([
  { orderId: 1042, itemId: 218, buyerId: 2, sellerId: 1, status: 'pending_trade', appointTime: '2026-12-15T16:30:00', appointPlace: '图书馆南门', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1038, itemId: 176, buyerId: 2, sellerId: 3, status: 'pending_confirm', appointTime: '2026-12-16T12:00:00', appointPlace: '大学生活动中心一楼', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1026, itemId: 151, buyerId: 2, sellerId: 4, status: 'completed', appointTime: '2026-12-10T18:00:00', appointPlace: '东区宿舍楼下', buyerConfirmedAt: '2026-12-10T18:12:00', sellerConfirmedAt: '2026-12-10T18:15:00' },
  { orderId: 1018, itemId: 132, buyerId: 5, sellerId: 2, status: 'pending_confirm', appointTime: '2026-12-17T14:00:00', appointPlace: '校门口服务站', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1012, itemId: 119, buyerId: 6, sellerId: 2, status: 'rejected', appointTime: '2026-12-11T10:00:00', appointPlace: '教学楼 A 座', buyerConfirmedAt: null, sellerConfirmedAt: null },
  { orderId: 1008, itemId: 108, buyerId: 2, sellerId: 7, status: 'cancelled', appointTime: '2026-12-09T15:00:00', appointPlace: '二食堂门口', buyerConfirmedAt: null, sellerConfirmedAt: null },
])

export function demoPage(role, page, pageSize) {
  const rows = DEMO_ORDERS.filter(row => role === 'buyer' ? row.buyerId === 2 : row.sellerId === 2)
  return { items: rows.slice((page - 1) * pageSize, page * pageSize), total: rows.length }
}
