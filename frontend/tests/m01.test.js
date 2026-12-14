import test from 'node:test'
import assert from 'node:assert/strict'
import { avatarError, canonicalEmail, emailError, nicknameError, remainingSeconds, safeRedirect } from '../src/utils/m01.js'
import { clearCsrf, http, onSessionInvalid } from '../src/api/m01/http.js'

test('campus domain uses exact equality and preserves the local part', () => {
  assert.equal(canonicalEmail(' Student@MAIL.SZPU.EDU.CN '), 'Student@mail.szpu.edu.cn')
  assert.equal(emailError('Student@mail.szpu.edu.cn'), '')
  for (const value of ['a@mail.szpu.edu.cn.evil.com', 'a@sub.mail.szpu.edu.cn', 'a@evilmail.szpu.edu.cn', 'a@@mail.szpu.edu.cn', 'a..b@mail.szpu.edu.cn', 'A <a@mail.szpu.edu.cn>']) {
    assert.notEqual(emailError(value), '')
  }
  assert.equal(emailError('a@new.edu.cn', ['new.edu.cn']), '')
})

test('nickname validates Unicode character boundaries and control characters', () => {
  assert.equal(nicknameError('同学'.repeat(32)), '')
  assert.equal(nicknameError('😀'.repeat(64)), '')
  assert.notEqual(nicknameError('😀'.repeat(65)), '')
  assert.notEqual(nicknameError('  '), '')
  assert.notEqual(nicknameError('a\nb'), '')
})

test('avatar file limits are checked before upload', () => {
  assert.equal(avatarError({ name: 'avatar.png', type: 'image/png', size: 2 * 1024 * 1024 }), '')
  assert.notEqual(avatarError({ name: 'avatar.png', type: 'image/png', size: 2 * 1024 * 1024 + 1 }), '')
  assert.notEqual(avatarError({ name: 'avatar.svg', type: 'image/svg+xml', size: 100 }), '')
  assert.notEqual(avatarError({ name: 'avatar.png', type: 'image/jpeg', size: 0 }), '')
})

test('countdown follows a deadline even after a background tab was throttled', () => {
  assert.equal(remainingSeconds(61000, 1000), 60)
  assert.equal(remainingSeconds(61000, 60001), 1)
  assert.equal(remainingSeconds(61000, 61000), 0)
  assert.equal(remainingSeconds(61000, 100000), 0)
})

test('post-login redirect cannot leave the known internal routes', () => {
  assert.equal(safeRedirect('/profiles/12'), '/profiles/12')
  assert.equal(safeRedirect('/orders'), '/orders')
  assert.equal(safeRedirect('/orders?itemId=42'), '/orders?itemId=42')
  for (const value of ['//evil.com', 'https://evil.com', '/me?next=evil', '/unknown', undefined]) assert.equal(safeRedirect(value), '/me')
})

function response(config, data) { return { config, status: 200, statusText: 'OK', headers: {}, data: { code: 'OK', data } } }
function failure(config, status, code) { return Object.assign(new Error('test-only adapter failure'), { config, response: { status, data: { code, message: '测试错误' } } }) }

// Adapters below are isolated tests of HTTP middleware, never used by the application.
test('concurrent writes share initial CSRF fetch and always use credentials', async () => {
  clearCsrf()
  const original = http.defaults.adapter
  let tokenRequests = 0
  http.defaults.adapter = async config => {
    assert.equal(config.withCredentials, true)
    if (config.url === '/auth/csrf') { tokenRequests++; return response(config, { token: 'test-token' }) }
    assert.equal(config.headers.get('X-CSRF-TOKEN'), 'test-token')
    return response(config, {})
  }
  try {
    await Promise.all([http.post('/test-a', {}), http.patch('/test-b', {})])
    assert.equal(tokenRequests, 1)
  } finally { http.defaults.adapter = original; clearCsrf() }
})

test('401 clears local CSRF and notifies the Session owner', async () => {
  clearCsrf()
  const original = http.defaults.adapter
  const events = []
  const unsubscribe = onSessionInvalid(event => events.push(event))
  http.defaults.adapter = async config => { throw failure(config, 401, 'SESSION_EXPIRED') }
  try {
    await assert.rejects(http.get('/users/me'), error => error.status === 401 && error.code === 'SESSION_EXPIRED')
    assert.equal(events.length, 1)
  } finally { unsubscribe(); http.defaults.adapter = original; clearCsrf() }
})

test('CSRF failure refreshes the token but never automatically replays a write', async () => {
  clearCsrf()
  const original = http.defaults.adapter
  let tokens = 0; let writes = 0
  http.defaults.adapter = async config => {
    if (config.url === '/auth/csrf') return response(config, { token: `test-${++tokens}` })
    writes++
    if (writes === 1) throw failure(config, 403, 'CSRF_INVALID')
    assert.equal(config.headers.get('X-CSRF-TOKEN'), 'test-2')
    return response(config, {})
  }
  try {
    await assert.rejects(http.patch('/users/me', {}), error => error.code === 'CSRF_INVALID')
    assert.equal(writes, 1)
    assert.equal(tokens, 2)
    await http.patch('/users/me', {})
    assert.equal(writes, 2)
  } finally { http.defaults.adapter = original; clearCsrf() }
})
