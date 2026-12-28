export function profileMenu(userId) {
  return [
    { label: '个人资料', icon: 'user', to: '/me' },
    { label: '我的公开主页', icon: 'globe', to: `/profiles/${userId}` },
    { label: '我的信誉分', icon: 'award', to: '/me/credit' },
    { label: '我的订单', icon: 'order', to: '/orders' },
    { label: '我的发布', icon: 'package', to: '/my/items' },
    { label: '我的求购', icon: 'book', to: '/my/wanted' },
    { label: '我的收藏', icon: 'heart', to: '/my/favorites' },
    { label: '关键词订阅', icon: 'mail', to: '/me/subscriptions' },
    { label: '黑名单', icon: 'shield', to: '/me/blocks' },
  ]
}

export function isOwnProfile(currentId, profileId) {
  return currentId != null && profileId != null && String(currentId) === String(profileId)
}

export function userReportLocation(userId, returnTo) {
  const query = { targetType: 'user', targetId: String(userId) }
  // 带上来源路径，举报页的返回标签与无历史时的落点都能回到这个主页（含 fromConversation 等查询参数）。
  if (typeof returnTo === 'string' && returnTo.startsWith('/') && !returnTo.startsWith('//')) query.returnTo = returnTo
  return { path: '/reports/new', query }
}

export function reviewLevelLabel(level) {
  return ({ good: '好评', medium: '中评', bad: '差评' })[level] || '评价等级未知'
}

export function reviewImages(images) {
  return Array.isArray(images) ? images.filter(url => typeof url === 'string' &&
    /^\/uploads\/(?:\d{6}\/)?[A-Za-z0-9_-]+\.(?:jpe?g|png)$/i.test(url)).slice(0, 3) : []
}

export function reviewTime(value) {
  if (!value || typeof value !== 'string') return '评价时间暂未提供'
  const local = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?$/.test(value)
  const date = new Date(local ? value + '+08:00' : value)
  if (Number.isNaN(date.getTime())) return '评价时间暂未提供'
  return new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).format(date)
}
