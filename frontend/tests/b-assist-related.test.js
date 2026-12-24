import test from 'node:test'
import assert from 'node:assert/strict'
import { http } from '../src/api/m01/http.js'
import { assistItemPublish, listRelatedItems } from '../src/api/m02/index.js'

const calls = []
http.defaults.adapter = async config => {
  if (config.url === '/auth/csrf') {
    return { config, status: 200, headers: {}, data: { code: 'OK', data: { token: 'test-csrf', headerName: 'X-CSRF-TOKEN' } } }
  }
  calls.push(config)
  const data = config.url === '/items/assist'
    ? { source: 'local', aiAvailable: false, conditionTerm: '轻微使用痕迹', titleSuggestion: '台灯 轻微使用痕迹', descriptionSuggestion: '【成色】轻微使用痕迹：……', tips: ['如实描述瑕疵'] }
    : [{ id: 11, title: '相关商品', price: 9.9, condition: 2, coverUrl: null, status: 'on_sale', createdAt: '2026-12-19 10:00:00' }]
  return { config, status: 200, headers: {}, data: { code: 'OK', message: '操作成功', data } }
}

test('M12 发布辅助调用 POST /items/assist 并透传已填内容', async () => {
  const result = await assistItemPublish({ title: '台灯', description: '九成新', condition: 3, categoryId: 2 })
  const call = calls.find(c => c.url === '/items/assist')
  assert.ok(call)
  assert.equal(call.method, 'post')
  assert.deepEqual(JSON.parse(call.data), { title: '台灯', description: '九成新', condition: 3, categoryId: 2 })
  assert.equal(result.source, 'local')
  assert.equal(result.conditionTerm, '轻微使用痕迹')
})

test('M11 相关推荐调用 GET /items/:id/related 并带 limit', async () => {
  const result = await listRelatedItems(7, 4)
  const call = calls.find(c => c.url === '/items/7/related')
  assert.ok(call)
  assert.equal(call.method, 'get')
  assert.deepEqual(call.params, { limit: 4 })
  assert.equal(Array.isArray(result), true)
  assert.equal(result[0].id, 11)
})