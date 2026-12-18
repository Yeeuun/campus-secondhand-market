import test from 'node:test'
import assert from 'node:assert/strict'
import { reportReturnTarget } from '../src/utils/dPresentation.js'
import { formatDateTime } from '../src/utils/orderPresentation.js'

test('review deadline renders only year month day hour and minute', () => {
  assert.equal(formatDateTime('2026-12-16T12:34:56.123456'), '2026-12-16 12:34')
})
test('reports return to order, profile or item source with safe local fallback', () => {
  assert.deepEqual(reportReturnTarget({ targetType: 'order', targetId: '100' }), { path: '/orders', label: '返回订单' })
  assert.equal(reportReturnTarget({ targetType: 'item', targetId: '10' }).path, '/items/10')
  assert.equal(reportReturnTarget({ itemId: '10' }).path, '/items/10')
  assert.equal(reportReturnTarget({ targetType: 'user', targetId: '2' }).path, '/profiles/2')
  assert.equal(reportReturnTarget({ returnTo: '/orders?role=seller' }).path, '/orders?role=seller')
  for (const returnTo of ['//evil.test', '/\\evil.test', 'https://evil.test', '/login']) {
    assert.equal(reportReturnTarget({ returnTo }).path, '/items')
  }
})
