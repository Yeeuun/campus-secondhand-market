import test from 'node:test'
import assert from 'node:assert/strict'
import { mergeMessages, validMessage, textLength, readOnlyText, startPolling } from '../src/utils/messages.js'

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
