import axios from 'axios'

// Cookie is owned by the browser. CSRF is kept only in this module's memory.
export const http = axios.create({ baseURL: '/api/v1', withCredentials: true, timeout: 15000 })
let csrfToken = null
let csrfPromise = null
let csrfGeneration = 0
const sessionListeners = new Set()

export class ApiError extends Error {
  constructor(message, status = 0, code = 'NETWORK_ERROR') {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

export function onSessionInvalid(listener) {
  sessionListeners.add(listener)
  return () => sessionListeners.delete(listener)
}

export function clearCsrf() {
  csrfGeneration++
  csrfToken = null
  csrfPromise = null
}

export async function ensureCsrf() {
  if (csrfToken) return csrfToken
  if (!csrfPromise) {
    const generation = csrfGeneration
    const pending = http.get('/auth/csrf').then(({ data }) => {
      if (!data.data?.token) throw new ApiError('安全验证初始化失败，请重试。')
      if (generation === csrfGeneration) csrfToken = data.data.token
      return data.data.token
    }).finally(() => {
      if (csrfPromise === pending) csrfPromise = null
    })
    csrfPromise = pending
  }
  return csrfPromise
}

export async function refreshCsrf() {
  clearCsrf()
  return ensureCsrf()
}

http.interceptors.request.use(async config => {
  if (!['get', 'head', 'options'].includes((config.method || 'get').toLowerCase())) {
    config.headers.set('X-CSRF-TOKEN', await ensureCsrf())
  }
  return config
})

http.interceptors.response.use(response => {
  if (response.data?.code !== 'OK') {
    throw new ApiError('服务返回了无法识别的结果，请稍后重试。', response.status, 'INVALID_RESPONSE')
  }
  return response
}, async error => {
  if (error instanceof ApiError) throw error
  const status = error.response?.status || 0
  const code = error.response?.data?.code || 'NETWORK_ERROR'
  let message = error.response?.data?.message || '暂时无法连接服务，请检查后端是否已启动后重试。'
  if (status === 401 || code === 'ACCOUNT_BANNED') {
    clearCsrf()
    sessionListeners.forEach(listener => listener({ code, silent: error.config?.silentSessionExpiry }))
  }
  if (code === 'CSRF_INVALID') {
    clearCsrf()
    try {
      await ensureCsrf()
      message = '安全验证已刷新，请再次确认并提交操作。'
    } catch {
      message = '安全验证已失效，暂时无法刷新，请检查连接后重试。'
    }
    // Never replay a write automatically: the user confirms by clicking again.
  } else if (status === 403 && code === 'FORBIDDEN') {
    message = '你没有执行此操作的权限，请检查头像归属或账号权限。'
  }
  throw new ApiError(message, status, code)
})
