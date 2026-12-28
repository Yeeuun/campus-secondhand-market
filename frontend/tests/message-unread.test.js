import test from 'node:test'
import assert from 'node:assert/strict'
import { confirmConversationRead, onConversationRead } from '../src/utils/messageUnread.js'
import { createPreviewConversations } from './fixtures/previewConversations.js'

test('preview reads only the selected conversation and preserves counts across requests', () => {
  const service = createPreviewConversations()
  assert.equal(service.list().totalUnread, 2)
  assert.equal(service.history(11).conversation.unreadCount, 1)
  assert.equal(service.read(11, 4), true)
  assert.equal(service.list().totalUnread, 1)
  assert.equal(service.history(11).conversation.unreadCount, 0)
  assert.equal(service.history(12).conversation.unreadCount, 1)
  assert.equal(service.read(12, 5), true)
  assert.equal(service.list().totalUnread, 0)
  assert.equal(service.read(11, 1), true)
  assert.equal(service.list().totalUnread, 0)
})

test('risk notices and own messages do not count and invalid reads leave state unchanged', () => {
  const service = createPreviewConversations()
  assert.equal(service.history(11).items.at(-1).riskNotice, true)
  assert.equal(service.history(11).conversation.unreadCount, 1)
  assert.equal(service.read(11, 5), false)
  assert.equal(service.list().totalUnread, 2)
  assert.equal(service.history(11, 4).items.length, 0)
})

test('read confirmation refreshes badges only after successful requests', async () => {
  const target = new EventTarget()
  let updates = 0
  const unsubscribe = onConversationRead(target, () => updates++)
  const rows = [{ id: 3 }]
  assert.equal(await confirmConversationRead(async (id, messageId) => {
    assert.equal(id, 11)
    assert.equal(messageId, 3)
    assert.equal(updates, 0)
  }, 11, rows, target), true)
  assert.equal(updates, 1)
  await assert.rejects(confirmConversationRead(async () => { throw Error('failed') }, 11, rows, target))
  assert.equal(await confirmConversationRead(async () => assert.fail(), 11, [], target), false)
  assert.equal(updates, 1)
  unsubscribe()
  await confirmConversationRead(async () => {}, 11, rows, target)
  assert.equal(updates, 1)
})
