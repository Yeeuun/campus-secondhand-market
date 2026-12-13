import http from './http'

/** 上传单张图片，返回相对 URL（usage: item / avatar / review） */
export function uploadImage(file, usage = 'item') {
  const form = new FormData()
  form.append('file', file)
  form.append('usage', usage)
  return http.post('/uploads', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }).then((data) => data.url)
}

export function publishItem(payload) {
  return http.post('/items', payload)
}

export function updateItem(id, payload) {
  return http.put(`/items/${id}`, payload)
}

/** params: keyword, categoryId, minPrice, maxPrice, conditions[], page, pageSize */
export function listItems(params) {
  return http.get('/items', { params, paramsSerializer: { indexes: null } })
}

export function listMyItems(params) {
  return http.get('/items/mine', { params, paramsSerializer: { indexes: null } })
}

export function getItem(id) {
  return http.get(`/items/${id}`)
}

export function changeItemStatus(id, action, reason) {
  return http.put(`/items/${id}/status`, { action, reason })
}

export function addFavorite(itemId) {
  return http.post('/favorites', { itemId })
}

export function removeFavorite(itemId) {
  return http.delete('/favorites', { params: { itemId } })
}

export function listFavorites(params) {
  return http.get('/favorites', { params })
}

/** E 模块提供；B 页面只读消费 */
export function listCategories() {
  return http.get('/categories')
}
