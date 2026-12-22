const VIEWED_KEY = 'campus_recent_items_v1'
const SEARCH_KEY = 'campus_recent_searches_v1'

function storage() {
  try {
    return typeof window !== 'undefined' && window.localStorage ? window.localStorage : null
  } catch {
    return null
  }
}

function readArray(key) {
  const store = storage()
  if (!store) return []
  try {
    const parsed = JSON.parse(store.getItem(key) || '[]')
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

function writeArray(key, value) {
  const store = storage()
  if (!store) return
  try {
    store.setItem(key, JSON.stringify(value))
  } catch {
    // 隐私模式或存储已满时静默忽略，不影响首页推荐回退
  }
}

/** 记录最近浏览的商品 ID，最多保留 10 个。 */
export function rememberViewedItem(itemId) {
  const id = Number(itemId)
  if (!Number.isInteger(id) || id <= 0) return
  const list = readArray(VIEWED_KEY).map(Number).filter(value => Number.isInteger(value) && value > 0)
  const next = [id, ...list.filter(value => value !== id)].slice(0, 10)
  writeArray(VIEWED_KEY, next)
}

/** 记录最近一次有效检索条件，最多保留 5 条。 */
export function rememberSearch({ keyword = '', categoryId = null } = {}) {
  const cleanKeyword = String(keyword || '').trim().slice(0, 40)
  const cleanCategory = categoryId == null || categoryId === '' || !Number.isFinite(Number(categoryId))
    ? null
    : Number(categoryId)
  if (!cleanKeyword && cleanCategory == null) return
  const list = readArray(SEARCH_KEY).filter(entry => entry && typeof entry === 'object')
  const next = [{ keyword: cleanKeyword, categoryId: cleanCategory }, ...list.filter(entry =>
    entry.keyword !== cleanKeyword || entry.categoryId !== cleanCategory)].slice(0, 5)
  writeArray(SEARCH_KEY, next)
}

/** 组装传给 /items/recommended 的偏好参数；无历史时返回空对象走最新兜底。 */
export function recommendationPrefs() {
  const recentItemIds = readArray(VIEWED_KEY)
    .map(Number)
    .filter(value => Number.isInteger(value) && value > 0)
    .slice(0, 10)
  const searches = readArray(SEARCH_KEY).filter(entry => entry && typeof entry === 'object')
  const keyword = searches.find(entry => entry.keyword)?.keyword || ''
  const categoryId = searches.find(entry => entry.categoryId != null)?.categoryId ?? null
  const prefs = {}
  if (recentItemIds.length) prefs.recentItemIds = recentItemIds
  if (keyword) prefs.keyword = keyword
  if (categoryId != null) prefs.categoryId = categoryId
  return prefs
}

/** 测试辅助：清空本地行为记录。 */
export function clearRecommendationPrefs() {
  const store = storage()
  if (!store) return
  try {
    store.removeItem(VIEWED_KEY)
    store.removeItem(SEARCH_KEY)
  } catch {
    // ignore
  }
}