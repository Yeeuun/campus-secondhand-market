export const textLength = text => Array.from(text).length
export const validMessage = text => Boolean(text.trim()) && textLength(text) <= 500
export const canSendThread = (thread, draft, sending = false, switching = false) => Boolean(thread && !thread.readOnly && validMessage(draft) && !sending && !switching)
export const canOpenOrder = thread => Boolean(thread?.buyer && thread.itemStatus === 'on_sale' && !thread.readOnly)
export const peerProfileRoute = thread => thread?.peer ? `/profiles/${thread.peer.id}?fromConversation=${thread.id}` : null
export const showRiskBanner = (risk, dismissed) => (risk.hard || risk.soft) && !dismissed
export const nearBottom = element => !element || element.scrollHeight - element.clientHeight - element.scrollTop <= 48
export function showSystemTime(rows, index) {
  const current = rows[index], previous = rows[index - 1]
  if (current?.msgType !== 'system_notice' || previous?.msgType !== 'system_notice') return true
  const currentTime = new Date(current.createdAt).getTime(), previousTime = new Date(previous.createdAt).getTime()
  return !Number.isFinite(currentTime) || !Number.isFinite(previousTime) || Math.floor(currentTime / 60000) !== Math.floor(previousTime / 60000)
}
export function mergeMessages(current, incoming) {
  return [...new Map([...current, ...incoming].map(message => [message.id, message])).values()].sort((a, b) => a.id - b.id)
}
export const readOnlyText = reason => ({
  USER_BLOCKED: '对方或您已设置屏蔽，无法继续交互',
  ITEM_OFF_SHELF: '商品已下架，会话只读，历史消息仍可查看。',
  ACCOUNT_UNAVAILABLE: '一方账号不可用，会话只读。',
  ITEM_UNAVAILABLE: '商品服务暂不可用，暂时无法发送，历史消息仍保留。',
}[reason] || '当前会话只读。')

// Non-overlapping polling, released on page leave. Hidden tabs do not issue requests.
export function startPolling(work, visible = () => !document.hidden, delay = 5000) {
  let stopped = false
  let timer
  async function tick() {
    if (stopped) return
    try { if (visible()) await work() } finally { if (!stopped) timer = setTimeout(tick, delay) }
  }
  timer = setTimeout(tick, delay)
  return () => { stopped = true; clearTimeout(timer) }
}

/** Ignore Enter used by an IME to confirm a composition. */
export function shouldSendOnEnter(event, composing = false) {
  return event.key === 'Enter' && !event.shiftKey && !event.ctrlKey && !event.altKey && !event.metaKey &&
    !composing && !event.isComposing && event.keyCode !== 229
}
