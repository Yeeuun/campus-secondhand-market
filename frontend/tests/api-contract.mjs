import test from 'node:test'
import assert from 'node:assert/strict'
import { http, clearCsrf } from '../src/api/m01/http.js'
import { listOrders, getOrder, createOrder, acceptOrder, rejectOrder, cancelOrder, completeOrder } from '../src/api/orders.js'
import { orderErrorMessage } from '../src/utils/orderErrors.js'

const calls = []
http.defaults.adapter = async config => {
  if (config.url === '/auth/csrf') return { config, status: 200, headers: {}, data: { code: 'OK', data: { token: 'test-csrf', headerName: 'X-CSRF-TOKEN' } } }
  calls.push(config)
  return { config, status: 200, headers: {}, data: { code: 'OK', message: '操作成功', data: { orderId: 12, status: 'pending_confirm' } } }
}

test('order methods use the actual routes and no identity header', async () => {
  await listOrders({ role: 'buyer', page: 2, pageSize: 20 })
  await getOrder(12)
  await createOrder({ itemId: 8, appointTime: '2026-12-20T12:00:00', appointPlace: '图书馆' })
  await acceptOrder(12)
  await rejectOrder(12)
  await cancelOrder(12)
  await completeOrder(12)
  assert.deepEqual(calls.map(({ method, url }) => `${method} ${url}`), [
    'get /orders', 'get /orders/12', 'post /orders', 'put /orders/12/accept', 'put /orders/12/reject', 'put /orders/12/cancel', 'put /orders/12/complete',
  ])
  assert.deepEqual(calls[0].params, { role: 'buyer', page: 2, pageSize: 20 })
  assert.equal(JSON.parse(calls[2].data).itemId, 8)
  assert.equal(calls.every(call => call.withCredentials === true && !call.headers['X-M04-Test-User']), true)
  assert.equal(calls.slice(2).every(call => call.headers['X-CSRF-TOKEN'] === 'test-csrf'), true)
})

test('HTTP failures keep status/code for UI handling', async () => {
  for (const status of [400, 401, 403, 409, 503]) {
    http.defaults.adapter = async () => Promise.reject({ response: { status, data: { code: 'TEST_CODE', message: 'server message' } } })
    await assert.rejects(listOrders({ role: 'buyer' }), error => error.status === status && error.code === 'TEST_CODE')
  }
  clearCsrf()
  http.defaults.adapter = async () => Promise.reject(new Error('offline'))
  await assert.rejects(listOrders({ role: 'buyer' }), error => error.status === 0 && error.code === 'NETWORK_ERROR')
  assert.match(orderErrorMessage({ status: 409 }), /刷新/)
  assert.equal(orderErrorMessage({ status: 409, code: 'ORDER_CONVERSATION_REQUIRED' }), '请先点击咨询卖家，沟通约定时间地点后再下单。')
  assert.match(orderErrorMessage({ status: 409, code: 'ORDER_DUPLICATE_PENDING' }), /待确认/)
  assert.match(orderErrorMessage({ status: 401 }), /登录/)
})
