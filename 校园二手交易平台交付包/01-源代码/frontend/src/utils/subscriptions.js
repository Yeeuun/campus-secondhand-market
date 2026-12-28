export const MAX_SUBSCRIPTIONS = 10
export const MAX_KEYWORD_LENGTH = 30

/**
 * 关键词订阅表单归一化：关键词去首尾空白，空分类/空价格按 null 提交。
 * 返回 { keyword, categoryId, maxPrice, enabled }。
 */
export function subscriptionPayload(form) {
  const keyword = String(form?.keyword ?? '').trim()
  const rawCategory = form?.categoryId
  const categoryId = rawCategory === '' || rawCategory == null ? null : Number(rawCategory)
  const rawPrice = form?.maxPrice
  const priceText = String(rawPrice ?? '').trim()
  const maxPrice = priceText === '' ? null : Number(priceText)
  return { keyword, categoryId, maxPrice, enabled: form?.enabled !== false }
}

/** 前端校验，返回错误文案；通过时返回空字符串。 */
export function validateSubscription(payload) {
  if (!payload || !payload.keyword) return '关键词不能为空'
  if (payload.keyword.length > MAX_KEYWORD_LENGTH) return `关键词不得超过 ${MAX_KEYWORD_LENGTH} 个字符`
  if (payload.categoryId != null && (!Number.isInteger(payload.categoryId) || payload.categoryId < 1)) {
    return '请选择有效的商品分类'
  }
  if (payload.maxPrice != null) {
    if (!Number.isFinite(payload.maxPrice)) return '最高价请输入数字'
    if (payload.maxPrice < 0) return '最高价不得小于 0'
    if (payload.maxPrice > 99999.99) return '最高价不得超过 99999.99'
    if (!/^\d+(\.\d{1,2})?$/.test(String(payload.maxPrice))) return '最高价最多两位小数'
  }
  return ''
}

export function subscriptionCategoryLabel(categoryId, categories = []) {
  if (categoryId == null) return '不限分类'
  const matched = categories.find(item => Number(item.id) === Number(categoryId))
  return matched ? matched.name : `分类 #${categoryId}`
}

export function subscriptionPriceLabel(maxPrice) {
  if (maxPrice == null || maxPrice === '') return '不限价格'
  const value = Number(maxPrice)
  return Number.isFinite(value) ? `最高 ¥${value.toFixed(2)}` : '不限价格'
}