const readEvent = 'conversation-read-confirmed'

export async function confirmConversationRead(markRead, threadId, rows, target) {
  if (!rows.length) return false
  await markRead(threadId, rows.at(-1).id)
  target.dispatchEvent(new Event(readEvent))
  return true
}

export function onConversationRead(target, update) {
  target.addEventListener(readEvent, update)
  return () => target.removeEventListener(readEvent, update)
}
