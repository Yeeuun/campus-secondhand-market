import test from 'node:test'
import assert from 'node:assert/strict'
import {
  canCloseWanted,
  canEditWanted,
  canReopenWanted,
  formatWantedPrice,
  wantedConditionLabel,
  wantedPayload,
  wantedStatusHint,
  wantedStatusLabel,
} from '../src/utils/wanted.js'

test('求购状态文案与操作边界：仅 closed 可重开，off_shelf 不可重开或编辑', () => {
  assert.equal(wantedStatusLabel('open'), '求购中')
  assert.equal(wantedStatusLabel('closed'), '已关闭')
  assert.equal(wantedStatusLabel('off_shelf'), '已下架')
  assert.equal(wantedStatusLabel('unknown'), '状态未知')
  assert.match(wantedStatusHint('off_shelf'), /不可重新开启/)

  assert.equal(canReopenWanted('closed'), true)
  assert.equal(canReopenWanted('open'), false)
  assert.equal(canReopenWanted('off_shelf'), false)
  assert.equal(canEditWanted('off_shelf'), false)
  assert.equal(canEditWanted('closed'), true)
  assert.equal(canCloseWanted('open'), true)
  assert.equal(canCloseWanted('off_shelf'), false)
})

test('求购表单归一化：去首尾空白并转换数字字段（含成色期望）', () => {
  assert.deepEqual(wantedPayload({
    title: '  求购高数教材 ',
    categoryId: '3',
    conditionExpectation: '2',
    maxPrice: '25.50',
    description: ' 九成新以上 ',
  }), {
    title: '求购高数教材',
    categoryId: 3,
    conditionExpectation: 2,
    maxPrice: 25.5,
    description: '九成新以上',
  })
  assert.deepEqual(wantedPayload({ title: 'x', categoryId: '', conditionExpectation: '', maxPrice: '', description: '' }), {
    title: 'x', categoryId: null, conditionExpectation: null, maxPrice: null, description: '',
  })
  assert.equal(wantedConditionLabel(null), '不限成色')
  assert.equal(wantedConditionLabel(3), '轻微使用痕迹')
})

test('求购预算展示保留两位小数', () => {
  assert.equal(formatWantedPrice('30'), '30.00')
  assert.equal(formatWantedPrice(45.5), '45.50')
  assert.equal(formatWantedPrice('bad'), '0.00')
})