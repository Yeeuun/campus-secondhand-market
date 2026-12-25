import { shouldSendOnEnter } from '../src/utils/messages.js'
import test from 'node:test'
import assert from 'node:assert/strict'
import { mergeMessages, validMessage, textLength, readOnlyText, startPolling, showSystemTime, showRiskBanner } from '../src/utils/messages.js'
import { assessMessage } from '../src/utils/moderation.js'

test('TC-P2-10-* single soft term shows local warning independently of AI cooldown', () => {
  assert.equal(showRiskBanner(assessMessage('私聊'), false), true)
  assert.equal(showRiskBanner(assessMessage('正常沟通'), false), false)
  assert.equal(assessMessage('微信 13800138000').hard, true)
})

test('500 Unicode characters allowed; blank and 501 rejected', () => {
  assert.equal(textLength('😀'.repeat(500)), 500)
  assert.equal(validMessage('😀'.repeat(500)), true)
  assert.equal(validMessage('a'.repeat(501)), false)
  assert.equal(validMessage(' \n\t'), false)
})
test('history merging deduplicates and keeps stable ascending message IDs', () => {
  assert.deepEqual(mergeMessages([{ id: 3 }, { id: 1 }], [{ id: 2 }, { id: 3 }]).map(x => x.id), [1, 2, 3])
})
test('read-only reasons have visible explanations', () => {
  for (const reason of ['ITEM_OFF_SHELF', 'ACCOUNT_UNAVAILABLE', 'ITEM_UNAVAILABLE']) assert.match(readOnlyText(reason), /只读|无法发送/)
  assert.equal(readOnlyText('USER_BLOCKED'), '对方或您已设置屏蔽，无法继续交互')
})
test('consecutive system notices in one minute share the time label', () => {
  const rows = [
    { msgType: 'system_notice', createdAt: '2026-12-18T08:30:01Z' },
    { msgType: 'system_notice', createdAt: '2026-12-18T08:30:40Z' },
    { msgType: 'text', createdAt: '2026-12-18T08:30:50Z' },
    { msgType: 'system_notice', createdAt: '2026-12-18T08:30:55Z' },
    { msgType: 'system_notice', createdAt: '2026-12-18T08:31:00Z' },
  ]
  assert.deepEqual(rows.map((_, index) => showSystemTime(rows, index)), [true, false, true, true, true])
})
test('polling is non-overlapping, skips hidden tabs and stops on leave', async () => {
  let active = 0, max = 0, calls = 0, visible = false
  const stop = startPolling(async () => {
    calls++; active++; max = Math.max(active, max)
    await new Promise(resolve => setTimeout(resolve, 8)); active--
  }, () => visible, 5)
  await new Promise(resolve => setTimeout(resolve, 20)); assert.equal(calls, 0)
  visible = true
  await new Promise(resolve => setTimeout(resolve, 50)); stop()
  const count = calls
  await new Promise(resolve => setTimeout(resolve, 30))
  assert.ok(count >= 1); assert.equal(calls, count); assert.equal(max, 1)
})

test('Enter sends only outside IME composition and without modifiers', () => {
  assert.equal(shouldSendOnEnter({ key: 'Enter' }), true)
  for (const flag of ['shiftKey', 'ctrlKey', 'altKey', 'metaKey', 'isComposing']) {
    assert.equal(shouldSendOnEnter({ key: 'Enter', [flag]: true }), false)
  }
  assert.equal(shouldSendOnEnter({ key: 'Enter', keyCode: 229 }), false)
  assert.equal(shouldSendOnEnter({ key: 'Enter' }, true), false)
  assert.equal(shouldSendOnEnter({ key: 'a' }), false)
})
