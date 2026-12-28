export function reportReturnTarget(query) {
  if (typeof query.returnTo === 'string' && query.returnTo.startsWith('/') && !query.returnTo.startsWith('//')) {
    const url = new URL(query.returnTo, 'https://campus.local')
    if (url.origin === 'https://campus.local' && /^\/(orders|items(?:\/\d+)?|profiles\/\d+)$/.test(url.pathname)) {
      return { path: url.pathname + url.search + url.hash, label: url.pathname === '/orders' ? '返回订单' : url.pathname.startsWith('/profiles/') ? '返回用户主页' : '返回商品' }
    }
  }
  if (query.targetType === 'order') return { path: '/orders', label: '返回订单' }
  const id = Number(query.targetId ?? query.itemId)
  if (Number.isSafeInteger(id) && id > 0) {
    if (query.targetType === 'user') return { path: `/profiles/${id}`, label: '返回用户主页' }
    if (query.targetType === 'item' || query.itemId) return { path: `/items/${id}`, label: '返回商品详情' }
  }
  return { path: '/items', label: '返回商品列表' }
}
