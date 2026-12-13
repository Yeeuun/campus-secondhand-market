import test from 'node:test'
import assert from 'node:assert/strict'
import { demoPage, demoCreate, demoOperate } from '../src/utils/demoOrders.js'
import { appointmentExpired, availableActions } from '../src/utils/orderPresentation.js'

test('expired seller request can only be rejected or cancelled', () => {
  const expired = { status: 'pending_confirm', appointTime: '2020-01-01T10:00:00' }
  assert.equal(appointmentExpired(expired), true)
  assert.deepEqual(availableActions(expired, 'seller'), ['reject', 'cancel'])
  assert.deepEqual(availableActions(expired, 'buyer'), ['cancel'])
})

test('isolated demo creates, cancels, confirms and protects terminal orders', () => {
  const initial = demoPage('buyer', 1, 3)
  assert.equal(initial.total, 4)
  const created = demoCreate({ itemId: 999, appointTime: '2027-01-10T12:00:00', appointPlace: '图书馆' })
  assert.equal(demoPage('buyer', 1, 3).items[0].orderId, created.orderId)
  assert.equal(demoPage('buyer', 1, 3).total, 5)
  assert.equal(demoOperate(created.orderId, 'cancel', 'buyer').status, 'cancelled')
  const cancelled = demoPage('buyer', 1, 10).items.find(order => order.orderId === created.orderId)
  assert.equal(cancelled.cancelBy, 'buyer')
  assert.equal(cancelled.cancelReason, '买家取消待确认申请')
  assert.ok(cancelled.cancelledAt)
  assert.throws(() => demoOperate(created.orderId, 'cancel', 'buyer'), error => error.status === 409)
  const oldCancelled = demoPage('buyer', 1, 10).items.find(order => order.orderId === 1008)
  assert.equal(oldCancelled.cancelReason, null)
  assert.equal(oldCancelled.cancelledAt, null)
  assert.equal(demoOperate(1042, 'complete', 'buyer').status, 'pending_trade')
  assert.equal(demoPage('buyer', 1, 3).items.find(order => order.orderId === 1042).buyerConfirmedAt !== null, true)
  assert.equal(demoPage('buyer', 1, 3).items.find(order => order.orderId === 1042).sellerConfirmedAt, null)
  assert.equal(demoOperate(1018, 'reject', 'seller').status, 'rejected')
  assert.equal(demoPage('seller', 1, 3).items.find(order => order.orderId === 1018).status, 'rejected')
})
