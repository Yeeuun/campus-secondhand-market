export const WANTED_STATUS_LABELS = {
  open: '求购中',
  closed: '已关闭',
  off_shelf: '已下架',
}

export const WANTED_CONDITION_LABELS = {
  1: '全新',
  2: '几乎全新',
  3: '轻微使用痕迹',
  4: '明显使用痕迹',
}

export const WANTED_CONDITION_OPTIONS = [
  { value: null, label: '不限成色' },
  { value: 1, label: '全新' },
  { value: 2, label: '几乎全新' },
  { value: 3, label: '轻微使用痕迹' },
  { value: 4, label: '明显使用痕迹' },
]

export function wantedConditionLabel(value) {
  if (value == null || value === '') return '不限成色'
  return WANTED_CONDITION_LABELS[Number(value)] || '不限成色'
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
  const rawCondition = form.conditionExpectation
  return {
    title: String(form.title ?? '').trim(),
    categoryId: form.categoryId == null || form.categoryId === '' ? null : Number(form.categoryId),
    conditionExpectation: rawCondition == null || rawCondition === '' ? null : Number(rawCondition),
    maxPrice: form.maxPrice === '' || form.maxPrice == null ? null : Number(form.maxPrice),
    description: String(form.description ?? '').trim(),
  }
}