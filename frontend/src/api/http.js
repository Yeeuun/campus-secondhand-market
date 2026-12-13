import axios from 'axios'

// Same-origin /api requests are proxied by Vite in development. Browser cookies
// are sent with the request; no test identity, user ID or token is injected here.
const http = axios.create({ baseURL: '/api/v1', withCredentials: true, timeout: 12000 })

// A module must provide the CSRF token source and header contract before writes
// are enabled. Keep this hook empty until that contract is confirmed.
export function setCsrfHeader(name, value) {
  if (name && value) http.defaults.headers.common[name] = value
}

http.interceptors.response.use(
  response => {
    const body = response.data
    if (!body || body.code !== 'OK') {
      return Promise.reject({ status: response.status, code: body?.code || 'BAD_RESPONSE', message: body?.message || '响应格式异常' })
    }
    return body.data
  },
  error => Promise.reject({
    status: error.response?.status || 0,
    code: error.response?.data?.code || 'NETWORK_ERROR',
    message: error.response?.data?.message || '网络连接失败，请稍后重试',
  }),
)

export default http
