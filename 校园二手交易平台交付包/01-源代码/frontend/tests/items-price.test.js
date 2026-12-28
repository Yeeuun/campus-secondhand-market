import test from 'node:test'
import assert from 'node:assert/strict'
import { normalizePriceInput } from '../src/utils/items.js'

test('价格失焦/回车补齐两位小数', () => {
  assert.equal(normalizePriceInput('12'), '12.00')
  assert.equal(normalizePriceInput('12.5'), '12.50')
  assert.equal(normalizePriceInput('12.'), '12.00')
  assert.equal(normalizePriceInput('0'), '0.00')
  assert.equal(normalizePriceInput(' 8 '), '8.00')
  assert.equal(normalizePriceInput('120.50'), '120.50')
})

test('非法或越界输入原样返回，交给表单校验提示', () => {
  assert.equal(normalizePriceInput(''), '')
  assert.equal(normalizePriceInput(null), '')
  assert.equal(normalizePriceInput('abc'), 'abc')
  assert.equal(normalizePriceInput('12abc'), '12abc')
  assert.equal(normalizePriceInput('-5'), '-5')
  assert.equal(normalizePriceInput('12.345'), '12.345')
  assert.equal(normalizePriceInput('100000'), '100000')
})

test('上限边界按默认 99999.99 处理，可覆盖', () => {
  assert.equal(normalizePriceInput('99999.99'), '99999.99')
  assert.equal(normalizePriceInput('100000'), '100000')
  assert.equal(normalizePriceInput('50', 40), '50')
  assert.equal(normalizePriceInput('40', 40), '40.00')
})