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

/**
 * 价格输入框在失焦或回车时补齐两位小数：'12' → '12.00'、'12.5' → '12.50'、'12.' → '12.00'。
 * 空串、非数字、超过两位小数或超过上限的输入原样返回，交由表单校验给出提示，避免静默改写用户输入。
 */
export function normalizePriceInput(raw, max = 99999.99) {
  const text = String(raw ?? '').trim()
  if (text === '' || !/^\d+(\.\d{0,2})?$/.test(text)) return text
  const value = Number(text)
  if (!Number.isFinite(value) || value > max) return text
  return value.toFixed(2)
}

/**
 * 判断商品列表页是否处于「检索态」（关键词或任一筛选条件非空）。
 * 检索态下不展示「猜你喜欢」，避免推荐区压住搜索结果、必须下滑才能看到。
 */
export function hasActiveQuery(query = {}) {
  const keyword = String(query.keyword ?? '').trim()
  const { minPrice, maxPrice, categoryId } = query
  return Boolean(
    keyword ||
      (categoryId !== null && categoryId !== undefined && categoryId !== '') ||
      (minPrice !== '' && minPrice !== null && minPrice !== undefined) ||
      (maxPrice !== '' && maxPrice !== null && maxPrice !== undefined) ||
      (Array.isArray(query.conditions) && query.conditions.length > 0)
  )
}

/** 语义类名，由各页面的 scoped 样式定义，不依赖 Tailwind */
export const STATUS_CLASS = {
  on_sale: 'badge-on-sale',
  sold: 'badge-sold',
  off_shelf: 'badge-off-shelf'
}
