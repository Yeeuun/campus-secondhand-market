import test from 'node:test'
import assert from 'node:assert/strict'
import { canPreviewImage, stepImageIndex, imagePosition, resolvePreviewKey, previewHint } from '../src/utils/itemImagePreview.js'

test('只有站内路径与 http(s) 地址可以放大，空值和非字符串一律不开预览', () => {
  assert.equal(canPreviewImage('/uploads/202612/mouse.png'), true)
  assert.equal(canPreviewImage('https://cdn.example.org/a.png'), true)
  assert.equal(canPreviewImage('HTTP://cdn.example.org/a.png'), true)
  assert.equal(canPreviewImage(''), false)
  assert.equal(canPreviewImage('   '), false)
  assert.equal(canPreviewImage(null), false)
  assert.equal(canPreviewImage(undefined), false)
  assert.equal(canPreviewImage('javascript:alert(1)'), false)
  assert.equal(canPreviewImage('//evil.example.org/a.png'), false)
  assert.equal(canPreviewImage('uploads/a.png'), false)
})

test('多图索引首尾环绕，长度非法时固定回到第一张', () => {
  assert.equal(stepImageIndex(0, 1, 3), 1)
  assert.equal(stepImageIndex(2, 1, 3), 0)
  assert.equal(stepImageIndex(0, -1, 3), 2)
  assert.equal(stepImageIndex(1, -1, 3), 0)
  assert.equal(stepImageIndex(0, 1, 1), 0)
  assert.equal(stepImageIndex(0, 1, 0), 0)
  assert.equal(stepImageIndex(0, 1, null), 0)
  assert.equal(stepImageIndex(5, 0, 3), 2)
})

test('页码在 1..length 之间，空图集显示 0/0', () => {
  assert.deepEqual(imagePosition(0, 3), { current: 1, total: 3 })
  assert.deepEqual(imagePosition(2, 3), { current: 3, total: 3 })
  assert.deepEqual(imagePosition(9, 3), { current: 3, total: 3 })
  assert.deepEqual(imagePosition(0, 0), { current: 0, total: 0 })
  assert.deepEqual(imagePosition(0, null), { current: 0, total: 0 })
})

test('Esc 关闭、左右方向键切换，其余按键不拦截页面本身', () => {
  assert.equal(resolvePreviewKey('Escape'), 'close')
  assert.equal(resolvePreviewKey('ArrowLeft'), 'prev')
  assert.equal(resolvePreviewKey('ArrowRight'), 'next')
  assert.equal(resolvePreviewKey('Enter'), null)
  assert.equal(resolvePreviewKey('a'), null)
  assert.equal(resolvePreviewKey(undefined), null)
})

test('底部提示：单图只讲关闭，多图带页码与切换说明', () => {
  assert.equal(previewHint(0, 1), '点击空白处或按 Esc 关闭')
  assert.equal(previewHint(0, 0), '点击空白处或按 Esc 关闭')
  assert.equal(previewHint(1, 3), '2/3 · 左右方向键切换 · 点击空白处或按 Esc 关闭')
})