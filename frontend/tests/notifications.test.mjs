import test from 'node:test'
import assert from 'node:assert/strict'
import { http, clearCsrf } from '../src/api/m01/http.js'
import { listNotifications, readNotification, readAllNotifications } from '../src/api/notifications.js'
import { notificationItemRoute, mergeNotificationPages } from '../src/utils/notifications.js'

test('M11 notification API reuses Session and CSRF for reads and writes', async () => {
  clearCsrf()
  const calls = []
  http.defaults.adapter = async config => {
    if (config.url === '/auth/csrf') return { config, status: 200, data: { code: 'OK', data: { token: 'm11-csrf' } } }
    calls.push(config)
    return { config, status: 200, data: { code: 'OK', data: config.method === 'get'
      ? { items: [{ id: 9, refType: 'item', refId: 42, isRead: false }], nextBeforeId: 9, unreadCount: 1 }
      : null } }
  }
  const page = await listNotifications({ beforeId: 10, limit: 1 })
  await readNotification(9)
  await readAllNotifications()
  assert.equal(page.items.length, 1)
  assert.deepEqual(calls.map(call => `${call.method} ${call.url}`), [
    'get /notifications', 'put /notifications/9/read', 'put /notifications/read-all'
  ])
  assert.equal(calls[0].params.beforeId, 10)
  assert.equal(calls.every(call => call.withCredentials), true)
  assert.equal(calls.slice(1).every(call => call.headers['X-CSRF-TOKEN'] === 'm11-csrf'), true)
})

test('M11 notification item routes never create a conversation and pagination avoids duplicates', () => {
  const first = { id: 9, refType: 'item', refId: 42 }
  assert.equal(notificationItemRoute(first), '/items/42')
  assert.equal(notificationItemRoute({ refType: 'item', refId: 0 }), null)
  assert.equal(notificationItemRoute({ refType: 'conversation', refId: 42 }), null)
  assert.deepEqual(mergeNotificationPages([first], [first, { id: 8, refType: 'item', refId: 43 }]).map(x => x.id), [9, 8])
})
