import { http } from './m01/http.js'

/** M11 求购用户侧接口：发布、编辑、展示、本人关闭与重开。 */
export function listWantedPosts() {
  return http.get('/wanted-posts').then(r => r.data.data)
}

/** 求购广场分页（SRS 6.2）：返回 { items, total, page, pageSize }。 */
export function listWantedPostsPage(page = 1, pageSize = 20) {
  return http.get('/wanted-posts/page', { params: { page, size: pageSize } }).then(r => r.data.data)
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

/** 求购详情 Top 5 在售商品本地撮合。 */
export function getWantedMatches(id) {
  return http.get(`/wanted-posts/${id}/matches`).then(r => r.data.data)
}

/** 卖家发布新商品时获取匹配的求购需求（本地分类 + 关键词评分）。 */
export function getWantedRecommendations(params) {
  return http.get('/wanted-posts/recommendations', { params }).then(r => r.data.data)
}

/** 我有闲置，联系买家：创建或复用与求购发布人的站内会话。 */
export function contactWantedBuyer(id) {
  return http.post(`/wanted-posts/${id}/contact`).then(r => r.data.data)
}