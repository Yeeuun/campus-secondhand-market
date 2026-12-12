import { reactive, readonly } from 'vue'
import * as api from '../api/m01/index.js'
import { clearCsrf, onSessionInvalid } from '../api/m01/http.js'

const state = reactive({ user: null, phase: 'idle', error: '', notice: '' })
let restoring = null
export const session = readonly(state)

onSessionInvalid(({ code, silent }) => {
  const wasLoggedIn = Boolean(state.user)
  state.user = null
  if (code === 'ACCOUNT_BANNED') state.notice = '账号已被封禁，暂时无法登录或操作。'
  else if (wasLoggedIn && !silent) state.notice = '登录已过期，请重新验证校园邮箱。'
})

export function clearNotice() { state.notice = '' }

export function restoreSession(force = false) {
  if (restoring) return restoring
  if (!force && state.phase === 'ready') return Promise.resolve()
  state.phase = 'loading'
  state.error = ''
  restoring = api.getMe({ silent: true }).then(user => {
    state.user = user
    state.phase = 'ready'
  }).catch(error => {
    if (error.status === 401 || error.code === 'ACCOUNT_BANNED') {
      state.user = null
      state.phase = 'ready'
    } else {
      state.phase = 'error'
      state.error = error.message
    }
  }).finally(() => { restoring = null })
  return restoring
}

export async function reloadUser() {
  state.user = await api.getMe()
  return state.user
}

export async function signIn(email, code) {
  await api.login(email, code)
  // Backend rotated both the Session ID and CSRF state.
  try {
    await api.refreshCsrf()
    await reloadUser()
    state.notice = ''
  } catch (error) {
    state.phase = 'error'
    state.error = '登录验证已完成，但资料加载失败。请点击重试连接，无需再次获取验证码。'
    throw error
  }
}

export async function signOut() {
  await api.logout()
  state.user = null
  state.notice = '已安全退出登录。'
  clearCsrf()
}
