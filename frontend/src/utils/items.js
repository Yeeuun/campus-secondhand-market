export const STATUS_TEXT = {
  on_sale: '在售',
  sold: '已售',
  off_shelf: '已下架'
}

/** 成色码严格对齐 SRS V1.3：1 全新、2 几乎全新、3 轻微使用痕迹、4 明显使用痕迹 */
export const CONDITION_OPTIONS = [
  { value: 1, label: '全新' },
  { value: 2, label: '几乎全新' },
  { value: 3, label: '轻微使用痕迹' },
  { value: 4, label: '明显使用痕迹' }
]

export const CONDITION_TEXT = {
  1: '全新',
  2: '几乎全新',
  3: '轻微使用痕迹',
  4: '明显使用痕迹'
}

export function conditionText(code) {
  return CONDITION_TEXT[code] || '—'
}

/** 语义类名，由各页面的 scoped 样式定义，不依赖 Tailwind */
export const STATUS_CLASS = {
  on_sale: 'badge-on-sale',
  sold: 'badge-sold',
  off_shelf: 'badge-off-shelf'
}
