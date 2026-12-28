import { assessMessage } from '../../src/utils/moderation.js'

// In-memory data for the isolated UI preview only. No AI service is called.
export function createPreviewConversations() {
  const threads = [
    { id: 11, peer: { id: 2, nickname: '图书同学' }, itemId: 21, itemTitle: '二手高数教材', itemPrice: 25, itemStatus: 'on_sale', buyer: true, readOnly: false },
    { id: 12, peer: { id: 4, nickname: '文具同学' }, itemId: 22, itemTitle: '笔记本', itemPrice: 12, itemStatus: 'on_sale', buyer: true, readOnly: false }
  ]
  const rows = new Map([
    [11, [
      { id: 1, senderId: 2, content: '你好，教材还在。', msgType: 'text' },
      { id: 2, senderId: 1, content: '你好，请问在哪里交易方便？', msgType: 'text' },
      { id: 3, senderId: 2, content: '可以在图书馆见面。', msgType: 'text' },
      { id: 4, senderId: null, content: '请在站内沟通。', msgType: 'system_notice', riskNotice: true }
    ]],
    [12, [{ id: 5, senderId: 4, content: '笔记本还在。', msgType: 'text' }]]
  ])
  for (const messages of rows.values()) for (const message of messages) message.createdAt = '2025-04-12T10:02:00'
  const readIds = new Map([[11, 2], [12, 0]])
  function counted(message) {
    return (message.msgType === 'text' && message.senderId !== 1) ||
      (message.msgType === 'system_notice' && !message.riskNotice)
  }
  function view(id) {
    const thread = threads.find(item => item.id === Number(id))
    if (!thread) return null
    const messages = rows.get(thread.id)
    return { ...thread, unreadCount: messages.filter(m => m.id > readIds.get(thread.id) && counted(m)).length,
      lastMessagePreview: messages.filter(counted).at(-1)?.content || '' }
  }
  return {
    list(limit = 30) {
      const all = threads.map(t => view(t.id))
      return { items: all.slice(0, limit), nextBeforeId: null, totalUnread: all.reduce((n, t) => n + t.unreadCount, 0) }
    },
    history(id, after = 0) {
      const conversation = view(id)
      if (!conversation) return null
      return { conversation, items: rows.get(conversation.id).filter(m => m.id > after), nextBeforeId: null }
    },
    send(id, content) {
      const messages = rows.get(Number(id))
      if (!messages || typeof content !== 'string' || !content.trim() || [...content].length > 500) return null
      if (assessMessage(content).hard) {
        throw Object.assign(new Error('消息包含违规内容或外部联系方式'), { code: 'CONTACT_BLOCKED' })
      }
      const nextId = Math.max(...[...rows.values()].flat().map(m => m.id)) + 1
      const message = { id: nextId, senderId: 1, content, msgType: 'text', createdAt: new Date().toISOString() }
      messages.push(message)
      return message
    },
    read(id, messageId) {
      const messages = rows.get(Number(id))
      if (!messages?.some(m => m.id === messageId)) return false
      readIds.set(Number(id), Math.max(readIds.get(Number(id)), messageId))
      return true
    }
  }
}
