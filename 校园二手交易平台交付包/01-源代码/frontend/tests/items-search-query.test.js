import test from 'node:test'
import assert from 'node:assert/strict'
import { hasActiveQuery } from '../src/utils/items.js'

const empty = { keyword: '', categoryId: null, minPrice: '', maxPrice: '', conditions: [] }

test('浏览态（无关键词、无筛选）不算检索', () => {
  assert.equal(hasActiveQuery(empty), false)
  assert.equal(hasActiveQuery({}), false)
  assert.equal(hasActiveQuery({ keyword: '   ' }), false)
  assert.equal(hasActiveQuery({ conditions: [] }), false)
})

test('关键词或任一筛选条件都算检索态', () => {
  assert.equal(hasActiveQuery({ ...empty, keyword: '灯' }), true)
  assert.equal(hasActiveQuery({ ...empty, categoryId: 3 }), true)
  assert.equal(hasActiveQuery({ ...empty, minPrice: '0' }), true)
  assert.equal(hasActiveQuery({ ...empty, maxPrice: '50' }), true)
  assert.equal(hasActiveQuery({ ...empty, conditions: [2] }), true)
})

test('categoryId 空值按未筛选处理，价格为 0 仍算筛选', () => {
  assert.equal(hasActiveQuery({ ...empty, categoryId: '' }), false)
  assert.equal(hasActiveQuery({ ...empty, categoryId: 0 }), true)
  assert.equal(hasActiveQuery({ ...empty, minPrice: 0 }), true)
})