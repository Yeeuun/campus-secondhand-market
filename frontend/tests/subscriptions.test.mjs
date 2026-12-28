import test from 'node:test'
import assert from 'node:assert/strict'
import {
  subscriptionCategoryLabel, subscriptionPayload, subscriptionPriceLabel, validateSubscription,
} from '../src/utils/subscriptions.js'

test('订阅表单归一化：空白分类和价格按 null 提交', () => {
  assert.deepEqual(subscriptionPayload({ keyword: ' 高数 ', categoryId: '', maxPrice: ' ', enabled: false }), {
    keyword: '高数', categoryId: null, maxPrice: null, enabled: false,
  })
  assert.deepEqual(subscriptionPayload({ keyword: '教材', categoryId: '1', maxPrice: '30.5', enabled: true }), {
    keyword: '教材', categoryId: 1, maxPrice: 30.5, enabled: true,
  })
})

test('订阅校验覆盖关键词、分类与价格边界', () => {
  assert.equal(validateSubscription({ keyword: '', categoryId: null, maxPrice: null, enabled: true }), '关键词不能为空')
  assert.equal(validateSubscription({ keyword: 'a'.repeat(31), categoryId: null, maxPrice: null, enabled: true }), '关键词不得超过 30 个字符')
  assert.equal(validateSubscription({ keyword: '高数', categoryId: 0, maxPrice: null, enabled: true }), '请选择有效的商品分类')
  assert.equal(validateSubscription({ keyword: '高数', categoryId: null, maxPrice: -1, enabled: true }), '最高价不得小于 0')
  assert.equal(validateSubscription({ keyword: '高数', categoryId: null, maxPrice: 1.234, enabled: true }), '最高价最多两位小数')
  assert.equal(validateSubscription({ keyword: '高数', categoryId: 1, maxPrice: 30.5, enabled: true }), '')
})

test('订阅列表分类与价格标签可读', () => {
  const categories = [{ id: 1, name: '教材书籍' }]
  assert.equal(subscriptionCategoryLabel(null, categories), '不限分类')
  assert.equal(subscriptionCategoryLabel(1, categories), '教材书籍')
  assert.equal(subscriptionCategoryLabel(9, categories), '分类 #9')
  assert.equal(subscriptionPriceLabel(null), '不限价格')
  assert.equal(subscriptionPriceLabel('25.5'), '最高 ¥25.50')
})