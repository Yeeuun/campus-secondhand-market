import test from 'node:test'
import assert from 'node:assert/strict'
import { http, clearCsrf } from '../src/api/m01/http.js'
import { getBlocks, blockUser, unblockUser } from '../src/api/blocks.js'
import { isOwnProfile, profileMenu } from '../src/utils/publicProfile.js'
import { readOnlyText, canSendThread } from '../src/utils/messages.js'

test('M13 API uses session Axios routes, server fields and CSRF', async () => {
  const calls = []
  clearCsrf()
  http.defaults.adapter = async config => {
    if (config.url === '/auth/csrf') return { config, status: 200, data: { code: 'OK', data: { token: 'csrf-m13' } } }
    calls.push(config)
    return { config, status: 200, data: { code: 'OK', data: config.method === 'get' ? [{ id: 7, nickname: '小张', avatarUrl: null, blockedAt: '2026-12-17T12:00:00Z' }] : null } }
  }
  assert.equal((await getBlocks())[0].nickname, '小张')
  await blockUser(7); await unblockUser(7)
  assert.deepEqual(calls.map(call => `${call.method} ${call.url}`), ['get /blocks', 'post /blocks', 'delete /blocks/7'])
  assert.deepEqual(JSON.parse(calls[1].data), { blockedId: 7 })
  assert.equal(calls.every(call => call.withCredentials), true)
  assert.equal(calls.slice(1).every(call => call.headers['X-CSRF-TOKEN'] === 'csrf-m13'), true)
})

test('own profile has no block action and blacklist entry exists', () => {
  assert.equal(isOwnProfile(7, '7'), true)
  assert.equal(isOwnProfile(7, 8), false)
  assert.equal(profileMenu(7).some(entry => entry.to === '/me/blocks'), true)
  assert.equal(readOnlyText('USER_BLOCKED'), '对方或您已设置屏蔽，无法继续交互')
  assert.equal(canSendThread({ readOnly: true, readOnlyReason: 'USER_BLOCKED' }, '你好'), false)
  assert.equal(canSendThread({ readOnly: true, readOnlyReason: 'ITEM_OFF_SHELF' }, '你好'), false)
  assert.equal(canSendThread({ readOnly: false }, '你好'), true)
})
