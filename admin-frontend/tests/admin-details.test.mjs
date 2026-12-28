import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { parse, compileScript } from '@vue/compiler-sfc'
import { createRenderer, h, nextTick } from 'vue'

// Exercise the compiled Vue component with a small in-memory renderer, without browser dependencies.
globalThis.document = { activeElement: null }
globalThis.adminDetailTestApi = {}
async function loadComponent(file) {
  const source = readFileSync(new URL(file, import.meta.url), 'utf8')
  const { descriptor } = parse(source)
  const code = compileScript(descriptor, { id: 'admin-detail-test', inlineTemplate: true }).content
    .replace(/from (['"])vue\1/g, `from ${JSON.stringify(import.meta.resolve('vue'))}`)
    .replace("import { adminApi } from '../api/adminApi.js'", 'const adminApi = globalThis.adminDetailTestApi')
  return (await import('data:text/javascript;base64,' + Buffer.from(code).toString('base64'))).default
}
const Dialog = await loadComponent('../src/components/AdminDetailDialog.vue')
const ModerationDialog = await loadComponent('../src/components/ModerationDetailDialog.vue')
const node = (type, text = '') => ({
  type, text, children: [], props: {}, listeners: {},
  focus() { document.activeElement = this },
  addEventListener(event, handler) { this.listeners[event] = handler },
  removeEventListener(event) { delete this.listeners[event] },
})
const renderer = createRenderer({
  createElement: node, createText: (text) => node('text', text), createComment: () => node('comment'),
  setText: (el, text) => { el.text = text },
  setElementText: (el, text) => { el.text = text; el.children = [] },
  patchProp: (el, key, previous, value) => { el.props[key] = value; if (key === 'value') el.value = value },
  parentNode: (el) => el.parent,
  nextSibling: (el) => el.parent?.children[el.parent.children.indexOf(el) + 1],
  insert(el, parent, anchor) {
    el.parent = parent
    const index = parent.children.indexOf(anchor)
    parent.children.splice(index < 0 ? parent.children.length : index, 0, el)
  },
  remove(el) { el.parent.children.splice(el.parent.children.indexOf(el), 1) },
})
const nodes = (root) => [root, ...root.children.flatMap(nodes)]
const text = (root) => nodes(root).map((el) => el.text).join(' ')
const flush = async () => { await new Promise(setImmediate); await nextTick() }
function mount(t, kind, api, options = {}) {
  Object.assign(globalThis.adminDetailTestApi, api)
  const root = node('root'), events = []
  const app = renderer.createApp(options.component || Dialog, { kind, row: { id: 7, seller: '卖家' }, ...options.props,
    onReview: (...args) => events.push(args), onModerate: (...args) => events.push(args), onError: (error) => events.push(error) })
  app.mount(root)
  t.after(() => app.unmount())
  return { root, events, app }
}
const item = { id: 7, title: '教材', price: 12, seller: { nickname: '卖家' },
  description: '完整描述\n第二行', auditStatus: 'pending', status: 'on_sale', images: ['/uploads/book.jpg'] }

test('product shows full description and images, and opens review with a readable seller', async (t) => {
  const { root, events } = mount(t, 'product', { getProductDetail: async () => item })
  assert.match(text(root), /正在加载详情/)
  await flush()
  assert.match(text(root), /完整描述\n第二行/)
  assert.match(text(root), /先发后审/)
  assert.equal(nodes(root).find((el) => el.type === 'img').props.src, '/uploads/book.jpg')
  nodes(root).find((el) => el.type === 'button' && el.text === '通过').props.onClick()
  assert.equal(events[0][0], 'product')
  assert.equal(events[0][1].seller, '卖家')
  assert.equal(events[0][2], 'approve')
})

test('approved on-sale product can still be forced off shelf', async (t) => {
  const { root, events } = mount(t, 'product', { getProductDetail: async () => ({ ...item, auditStatus: 'approved' }) })
  await flush()
  const buttons = nodes(root).filter((el) => el.type === 'button')
  assert.equal(buttons.some((button) => button.text === '通过'), false)
  buttons.find((button) => button.text === '强制下架').props.onClick()
  assert.equal(events[0][2], 'remove')
})

test('detail loads scoped AI history independently of the queue', async (t) => {
  let requested
  const { root } = mount(t, 'product', { getProductDetail: async () => item,
    getAiAuditHistory: async (type, id) => {
      requested = [type, id]
      return [{ id: 9, createdAt: '2026-12-24T10:00:00', status: 'success', riskLevel: 'high', summary: '最近核查' },
        { id: 8, createdAt: '2026-12-23T10:00:00', status: 'success', riskLevel: 'low', summary: '历史核查' }]
    } })
  await flush()
  assert.deepEqual(requested, ['item', 7])
  assert.match(text(root), /最近核查/)
  assert.match(text(root), /历史核查/)
})

test('processed product and report stay readable without decision buttons', async (t) => {
  const { root } = mount(t, 'report', { getReportDetail: async () => ({ report: {
    targetType: 'item', targetId: 7, description: '完整举报说明', status: 'upheld', resolution: '图文不符，已下架',
  } }), getProductDetail: async () => ({ ...item, auditStatus: 'rejected', status: 'off_shelf' }) })
  await flush()
  assert.match(text(root), /完整举报说明/)
  assert.match(text(root), /图文不符，已下架/)
  assert.match(text(root), /已下架/)
  assert.deepEqual(nodes(root).filter((el) => el.type === 'button').map((el) => el.text), ['×', '关闭'])
})

test('missing related product keeps the report visible and actionable', async (t) => {
  const { root, events } = mount(t, 'report', { getReportDetail: async () => ({ report: {
    id: 7, targetType: 'item', targetId: 99, description: '举报原文', status: 'pending',
  } }), getProductDetail: async () => { throw new Error('商品不存在') } })
  await flush()
  assert.match(text(root), /举报原文/)
  assert.match(text(root), /商品不存在/)
  nodes(root).find((el) => el.type === 'button' && el.text === '成立并处置').props.onClick()
  assert.equal(events[0][1].id, 7)
})

test('failed detail can be retried and session expiry is reported to the parent', async (t) => {
  let attempts = 0
  const { root, events } = mount(t, 'product', { getProductDetail: async () => {
    if (++attempts === 1) throw new Error('网络异常')
    throw Object.assign(new Error('请重新登录'), { status: 401 })
  } })
  await flush()
  assert.match(text(root), /网络异常/)
  nodes(root).find((el) => el.type === 'button' && el.text === '重新加载').props.onClick()
  await flush()
  assert.equal(attempts, 2)
  assert.equal(events[0].status, 401)
})

test('resolution focus translates raw action codes into readable Chinese', async (t) => {
  const { root } = mount(t, 'report', { getReportDetail: async () => ({ report: {
    id: 7, targetType: 'item', targetId: 7, status: 'upheld',
    resolution: 'force_off_shelf_item；已核实商品违规并强制下架',
  } }) }, { props: { focus: 'resolution' } })
  await flush()
  assert.match(text(root), /处理详情 #7/)
  assert.match(text(root), /已强制下架商品；已核实商品违规并强制下架/)
  assert.equal(text(root).includes('force_off_shelf_item'), false)
})

test('moderation detail dialog shows full record and emits a reasoned decision', async (t) => {
  const { root, events } = mount(t, 'review', { lookupModerationTarget: async () => ({
    id: 7, orderId: 12, level: '五星', content: '完整评价正文', hidden: false,
  }) }, { component: ModerationDialog })
  await flush()
  assert.match(text(root), /评价详情 #7/)
  assert.match(text(root), /完整评价正文/)
  const submit = nodes(root).find((el) => el.type === 'button' && el.text === '隐藏评价并重算信誉')
  assert.equal(submit.props.disabled, true)
  const textarea = nodes(root).find((el) => el.type === 'textarea')
  textarea.value = '虚假评价'
  textarea.listeners.input({ target: textarea })
  await flush()
  assert.equal(submit.props.disabled, false)
  submit.props.onClick()
  assert.deepEqual(events[0], ['review', 7, '虚假评价'])
})
