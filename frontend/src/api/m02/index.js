import { http } from '../m01/http.js'

/**
 * M02 商品发布与三态管理 / M03 检索与收藏。
 * 复用 M01 的 axios 实例：自动携带会话 Cookie 与 X-CSRF-TOKEN。
 */

/** 上传单张图片，后端返回 { url } 相对路径（usage: item / avatar / review） */
export function uploadImage(file, usage = 'item') {
  const form = new FormData()
  form.append('file', file)
  form.append('usage', usage)
  return http.post('/uploads', form).then(r => r.data.data.url)
}

export function publishItem(payload) {
  return http.post('/items', payload).then(r => r.data.data)
}

export function updateItem(id, payload) {
  return http.put(`/items/${id}`, payload).then(r => r.data.data)
}

/** params: keyword, categoryId, minPrice, maxPrice, conditions[], page, pageSize */
export function listItems(params) {
  return http.get('/items', { params, paramsSerializer: { indexes: null } }).then(r => r.data.data)
}

export function listMyItems(params) {
  return http.get('/items/mine', { params, paramsSerializer: { indexes: null } }).then(r => r.data.data)
}

/** 公开主页商品：status = on_sale | sold */
export function listItemsBySeller(sellerId, params = {}) {
  return http.get(`/items/by-seller/${sellerId}`, { params }).then(r => r.data.data)
}

export function getItem(id) {
  return http.get(`/items/${id}`).then(r => r.data.data)
}

/** action = on_shelf | off_shelf */
export function changeItemStatus(id, action, reason) {
  return http.put(`/items/${id}/status`, { action, reason }).then(r => r.data.data)
}

export function addFavorite(itemId) {
  return http.post('/favorites', { itemId }).then(r => r.data.data)
}

export function removeFavorite(itemId) {
  return http.delete('/favorites', { params: { itemId } }).then(r => r.data.data)
}

export function listFavorites(params) {
  return http.get('/favorites', { params }).then(r => r.data.data)
}

/** A（M05）提供的会话资格查询：{ itemId, hasConversation, canOrder }；只查询，不创建会话 */
export function getConversationEligibility(itemId) {
  return http.get(`/conversations/by-item/${itemId}/me`).then(r => r.data.data)
}

/** E 模块提供；B 页面只读消费 */
export function listCategories() {
  return http.get('/categories').then(r => r.data.data)
}

/**
 * M12 发布辅助：根据已填写的标题/描述/成色/分类生成标题与描述建议。
 * 返回 { source: 'ai' | 'local', aiAvailable, conditionTerm, titleSuggestion, descriptionSuggestion, tips }；
 * 只返回建议，不写库、不自动发布。
 */
export function assistItemPublish(payload) {
  return http.post('/items/assist', payload).then(r => r.data.data)
}

/** M11 相关推荐（基础匹配）：同分类在售商品，已由后端按拉黑关系过滤 */
export function listRelatedItems(id, limit = 4) {
  return http.get(`/items/${id}/related`, { params: { limit } }).then(r => r.data.data)
}

/** M12 猜你喜欢：结合近期浏览/收藏/检索偏好，后端本地规则排序并过滤拉黑与本人商品 */
export function listRecommendedItems(params = {}) {
  return http.get('/items/recommended', {
    params,
    paramsSerializer: { indexes: null },
  }).then(r => r.data.data)
}
