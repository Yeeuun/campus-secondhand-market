import test from 'node:test'
import assert from 'node:assert/strict'
import { conversationOrderScope, matchesConversationOrder, loadConversationOrders, conversationOrderActions, conversationTradeProgress, groupConversationOrders } from '../src/utils/conversationOrders.js'

const buyer = { itemId: 10, buyer: true, peer: { id: 2 } }
const seller = { itemId: 10, buyer: false, peer: { id: 1 } }
const order = { orderId: 5, itemId: 10, buyerId: 1, sellerId: 2, status: 'pending_confirm' }

test('scopes orders to the exact item and both conversation participants', () => {
  const scope = conversationOrderScope(buyer, 1)
  assert.equal(matchesConversationOrder(order, scope), true)
  for (const change of [{ itemId: 11 }, { buyerId: 3 }, { sellerId: 4 }])
    assert.equal(matchesConversationOrder({ ...order, ...change }, scope), false)
  assert.equal(conversationOrderScope(buyer, 2), null)
  assert.equal(conversationOrderScope({ ...buyer, itemId: -1 }, 1), null)
  assert.equal(conversationOrderScope({ ...buyer, peer: null }, 1), null)
  assert.deepEqual(conversationOrderScope(seller, 2), { itemId: 10, buyerId: 1, sellerId: 2, role: 'seller' })
})

test('loads every page and preserves multiple matching orders without unrelated orders', async () => {
  const pages = []
  const rows = await loadConversationOrders(async params => {
    pages.push(params)
    return params.page === 1
      ? { total: 101, items: [order, { ...order, orderId: 6, buyerId: 9 }] }
      : { total: 101, items: [{ ...order, orderId: 7, status: 'cancelled' }] }
  }, conversationOrderScope(buyer, 1))
  assert.deepEqual(rows.map(row => row.orderId), [7, 5])
  assert.deepEqual(pages.map(p => p.page), [1, 2])
  assert.ok(pages.every(p => p.role === 'buyer'))
})

test('role and block boundaries retain cancellation and rejection of existing orders', () => {
  const b = conversationOrderScope(buyer, 1), s = conversationOrderScope(seller, 2)
  assert.deepEqual(conversationOrderActions(order, b, false), ['cancel'])
  assert.deepEqual(conversationOrderActions(order, s, false), ['accept', 'reject'])
  assert.deepEqual(conversationOrderActions(order, s, true), ['reject'])
  assert.deepEqual(conversationOrderActions(order, b, true), ['cancel'])
  assert.deepEqual(conversationOrderActions({ ...order, status: 'pending_trade' }, b, true), ['cancel'])
  assert.deepEqual(conversationOrderActions({ ...order, status: 'cancelled' }, s, false), [])
  assert.deepEqual(conversationOrderActions({ ...order, buyerId: 9 }, s, false), [])
})

test('both participants can confirm pending trade once, even after blocking', () => {
  const b = conversationOrderScope(buyer, 1), s = conversationOrderScope(seller, 2)
  const trade = { ...order, status: 'pending_trade', buyerConfirmedAt: null, sellerConfirmedAt: null }
  assert.equal(conversationTradeProgress(trade, b), 'awaiting-self')
  assert.deepEqual(conversationOrderActions(trade, b, true), ['complete', 'cancel'])
  assert.deepEqual(conversationOrderActions(trade, s, true), ['complete'])
  const buyerFirst = { ...trade, buyerConfirmedAt: '2026-12-24T12:00:00' }
  assert.equal(conversationTradeProgress(buyerFirst, b), 'awaiting-other')
  assert.deepEqual(conversationOrderActions(buyerFirst, b, true), ['cancel'])
  assert.deepEqual(conversationOrderActions(buyerFirst, s, true), ['complete'])
  const sellerFirst = { ...trade, sellerConfirmedAt: '2026-12-24T12:00:00' }
  assert.equal(conversationTradeProgress(sellerFirst, s), 'awaiting-other')
  assert.deepEqual(conversationOrderActions(sellerFirst, s, true), [])
  assert.deepEqual(conversationOrderActions(sellerFirst, b, true), ['complete', 'cancel'])
  const both = { ...buyerFirst, sellerConfirmedAt: '2026-12-24T12:01:00' }
  assert.equal(conversationTradeProgress(both, b), 'awaiting-refresh')
  assert.deepEqual(conversationOrderActions(both, b, false), ['cancel'])
  for (const status of ['completed', 'cancelled', 'rejected']) {
    assert.ok(!conversationOrderActions({ ...both, status }, b, false).includes('complete'))
    assert.ok(!conversationOrderActions({ ...both, status }, s, false).includes('complete'))
  }
  assert.equal(conversationTradeProgress({ ...both, status: 'completed', buyerConfirmedAt: null, sellerConfirmedAt: null }, b), 'completed')
  assert.deepEqual(conversationOrderActions({ ...trade, sellerId: 3 }, b, false), [])
  assert.equal(conversationTradeProgress({ ...trade, sellerId: 3 }, b), null)
  assert.equal(conversationTradeProgress({ ...order, status: 'pending_trade' }, b), null)
})

test('keeps every ongoing order and separates history without choosing a single order', () => {
  const rows = [order, { ...order, orderId: 6, status: 'pending_trade' },
    { ...order, orderId: 7, status: 'cancelled' }, { ...order, orderId: 8 },
    { ...order, orderId: 9, status: 'completed' }]
  const groups = groupConversationOrders(rows)
  assert.deepEqual(groups.current.map(row => row.orderId), [5, 6, 8])
  assert.deepEqual(groups.other.map(row => row.orderId), [7, 9])
  assert.deepEqual(groupConversationOrders([]), { current: [], other: [] })
})
