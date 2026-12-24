import { http } from './m01/http.js'

/** M03 关键词订阅管理（仅当前登录用户本人数据）。 */
export function listSubscriptions() {
  return http.get('/subscriptions').then(r => r.data.data)
}

export function createSubscription(payload) {
  return http.post('/subscriptions', payload).then(r => r.data.data)
}

export function updateSubscription(id, payload) {
  return http.put(`/subscriptions/${id}`, payload).then(r => r.data.data)
}

export function deleteSubscription(id) {
  return http.delete(`/subscriptions/${id}`).then(r => r.data.data)
}