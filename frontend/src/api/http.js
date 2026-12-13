import { http as authenticatedHttp } from './m01/http.js'

// B 页面使用 data 结果；认证、Cookie、CSRF、401/403 统一由 A 的客户端处理。
const unwrap = request => request.then(response => response.data?.data ?? null)
const http = {
  get: (url, config) => unwrap(authenticatedHttp.get(url, config)),
  post: (url, body, config) => unwrap(authenticatedHttp.post(url, body, config)),
  put: (url, body, config) => unwrap(authenticatedHttp.put(url, body, config)),
  delete: (url, config) => unwrap(authenticatedHttp.delete(url, config)),
  patch: (url, body, config) => unwrap(authenticatedHttp.patch(url, body, config)),
}

export default http
