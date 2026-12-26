import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { customerStatus } from '../api/m14/index.js'

export const AI_DISCLAIMER = '信息来自商品描述与平台规则，最终以卖家回复为准'
export const stripDisclaimer = (text, disclaimer = AI_DISCLAIMER) => {
  let value = String(text || '').trim()
  if (!disclaimer) return value
  while (value.endsWith(disclaimer)) value = value.slice(0, -disclaimer.length).trimEnd()
  return value
}
export const agreementLabel = status => ({
  CONFIRMED: '已确认', UNCONFIRMED: '未确认', NOT_MENTIONED: '未提及', CONFLICT: '存在分歧'
})[status] || '未确认'
export const reasonText = reason => ({
  USER_RATE_LIMIT: '您的使用次数暂时达到上限，请稍后再试。',
  TIMEOUT: '智能客服响应超时，请稍后再试。',
  CIRCUIT_OPEN: '智能客服暂时不可用，请稍后再试。',
  PROBE_IN_PROGRESS: '智能客服正在恢复，请稍后再试。',
  RATE_LIMITED: '智能客服服务繁忙，请稍后再试。',
  UNCONFIGURED: '智能客服暂未启用。',
  NETWORK: '智能客服暂时无法连接。',
  PROVIDER_ERROR: '智能客服服务暂时不可用。',
  UNSAFE_CONTEXT: '这段内容无法安全处理，请通过站内咨询核实。',
  INVALID_MODEL_OUTPUT: '暂时无法生成可靠回答，请查看原始信息。',
  INVALID_RESPONSE: '智能客服返回结果异常，请稍后再试。',
  MODEL_FINISH_ERROR: '智能客服未能完成回答，请稍后再试。'
})[reason] || '智能客服暂时不可用，请稍后再试。'

/** context() returns { key, conversationId? }; a missing key disables requests. */
export function useAiAvailability(context, { retryMs = 30000 } = {}) {
  const state = ref(null), kind = ref('idle')
  const remaining = ref(null)
  let generation = 0, timer, ticker, disposed = false
  function setWait(seconds) {
    if (ticker) clearInterval(ticker)
    ticker = undefined
    remaining.value = Number.isFinite(seconds) && seconds > 0 ? Math.ceil(seconds) : null
    if (remaining.value == null) return
    const deadline = Date.now() + remaining.value * 1000
    ticker = setInterval(() => {
      remaining.value = Math.max(0, Math.ceil((deadline - Date.now()) / 1000))
      if (!remaining.value) { clearInterval(ticker); ticker = undefined; remaining.value = null }
    }, 250)
  }
  const canShow = computed(() => kind.value === 'available' || kind.value === 'user-limited')
  const canUse = computed(() => kind.value === 'available')
  function clear() { if (timer) clearTimeout(timer); timer = undefined }
  function schedule(delay = retryMs) {
    clear()
    if (!disposed) timer = setTimeout(refresh, delay)
  }
  async function refresh() {
    clear()
    const current = ++generation
    const scope = context()
    if (!scope?.key || disposed) { state.value = null; kind.value = 'idle'; return }
    try {
      const result = await customerStatus(scope.conversationId)
      if (current !== generation || disposed) return
      state.value = result
      kind.value = result.userRateLimited && result.gatewayState === 'AVAILABLE' ? 'user-limited' : result.available ? 'available' : 'unavailable'
      setWait(kind.value === 'user-limited' ? result.retryAfterSeconds : null)
      if (kind.value !== 'available') schedule(kind.value === 'user-limited' && remaining.value ? remaining.value * 1000 : retryMs)
    } catch {
      if (current !== generation || disposed) return
      state.value = null; kind.value = 'error'; schedule()
    }
  }
  function degraded(reason, seconds) {
    if (reason === 'USER_RATE_LIMIT') {
      ++generation; kind.value = 'user-limited'; setWait(seconds); schedule(remaining.value ? remaining.value * 1000 : retryMs)
    } else if (['TIMEOUT','NETWORK','PROVIDER_ERROR','CIRCUIT_OPEN','UNCONFIGURED','RATE_LIMITED','PROBE_IN_PROGRESS'].includes(reason)) {
      ++generation; kind.value = 'unavailable'; setWait(null); schedule()
    }
  }
  watch(() => context()?.key, () => {
    ++generation; clear(); setWait(null); state.value = null; kind.value = 'idle'; refresh()
  }, { immediate: true })
  watch(() => context()?.revision, () => { if (context()?.key) refresh() })
  onBeforeUnmount(() => { disposed = true; ++generation; clear(); setWait(null) })
  return { state, kind, canShow, canUse, remaining, refresh, degraded }
}
