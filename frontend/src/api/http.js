import axios from 'axios'

/**
 * 统一响应处理：{ code, message, data }
 * - 成功：直接返回 data
 * - 401：跳登录页并带回跳地址（A 模块登录页）
 * - 其他错误：抛出带 message 的 Error，供页面展示
 */
const http = axios.create({
  baseURL: '/api/v1',
  withCredentials: true,
  timeout: 10000
})

http.interceptors.request.use((config) => {
  const method = (config.method || '').toLowerCase()
  if (['post', 'put', 'delete', 'patch'].includes(method)) {
    // A 模块在页面注入 <meta name="csrf-token" content="...">
    const meta = document.querySelector('meta[name="csrf-token"]')
    if (meta && meta.content) {
      config.headers['X-CSRF-Token'] = meta.content
    }
  }
  return config
})

http.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && body.code && body.code !== 'OK') {
      return Promise.reject(new Error(body.message || body.code))
    }
    return body ? body.data : null
  },
  (err) => {
    const res = err.response
    if (res && res.status === 401) {
      const back = encodeURIComponent(window.location.pathname + window.location.search)
      window.location.href = `/login?redirect=${back}`
      return Promise.reject(new Error('登录态已失效'))
    }
    const msg = (res && res.data && res.data.message) || '网络异常，请稍后重试'
    return Promise.reject(new Error(msg))
  }
)

export default http
