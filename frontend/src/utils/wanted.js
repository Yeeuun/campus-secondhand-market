export const WANTED_STATUS_LABELS = {
  open: '求购中',
  closed: '已关闭',
  off_shelf: '已下架',
}

export function wantedStatusLabel(status) {
  return WANTED_STATUS_LABELS[status] || '状态未知'
}

export function wantedStatusHint(status) {
  if (status === 'open') return '求购广场可见'
  if (status === 'closed') return '本人可重新开启'
  if (status === 'off_shelf') return '管理员已处置下架，不可重新开启'
  return ''
}

export function canEditWanted(status) {
  return status === 'open' || status === 'closed'
}

export function canCloseWanted(status) {
  return status === 'open'
}

/** 只有本人主动关闭的 closed 帖子显示「重新开启」；off_shelf 永远不显示。 */
export function canReopenWanted(status) {
  return status === 'closed'
}

export function formatWantedPrice(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number.toFixed(2) : '0.00'
}

export function wantedPayload(form) {
  return {
    title: String(form.title ?? '').trim(),
    categoryId: form.categoryId == null || form.categoryId === '' ? null : Number(form.categoryId),
    maxPrice: form.maxPrice === '' || form.maxPrice == null ? null : Number(form.maxPrice),
    description: String(form.description ?? '').trim(),
  }
}