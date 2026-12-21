import { http } from './m01/http.js'

/** M11 求购用户侧接口：发布、编辑、展示、本人关闭与重开。 */
export function listWantedPosts() {
  return http.get('/wanted-posts').then(r => r.data.data)
}

export function listMyWantedPosts() {
  return http.get('/wanted-posts/mine').then(r => r.data.data)
}

export function getWantedPost(id) {
  return http.get(`/wanted-posts/${id}`).then(r => r.data.data)
}

export function createWantedPost(payload) {
  return http.post('/wanted-posts', payload).then(r => r.data.data)
}

export function updateWantedPost(id, payload) {
  return http.put(`/wanted-posts/${id}`, payload).then(r => r.data.data)
}

export function closeWantedPost(id) {
  return http.put(`/wanted-posts/${id}/close`).then(r => r.data.data)
}

/** 仅本人 closed 帖子可重开；管理员处置后的 off_shelf 会返回 409 WANTED_POST_STATE_CONFLICT。 */
export function reopenWantedPost(id) {
  return http.put(`/wanted-posts/${id}/reopen`).then(r => r.data.data)
}