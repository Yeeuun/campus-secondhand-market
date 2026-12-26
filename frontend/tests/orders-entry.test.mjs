import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { parse, compileScript } from '@vue/compiler-sfc'
import { transformSync } from 'esbuild'
import { createRenderer, defineComponent, h, nextTick, reactive } from 'vue'
import { orderErrorMessage } from '../src/utils/orderErrors.js'
import { canGoBack } from '../src/utils/backNavigation.js'

const require = createRequire(import.meta.url)
const state = { route: null, lists: 0, creates: [], failure: null, replacements: [], navigation: [] }
const api = {
  listOrders: async () => { state.lists++; return { items: [], total: 0 } },
  createOrder: async body => { state.creates.push(body); if (state.failure) throw state.failure; return { orderId: 1 } },
  getOrder: async () => ({}), acceptOrder: async () => {}, rejectOrder: async () => {},
  cancelOrder: async () => {}, completeOrder: async () => {},
}
const messages = { success() {}, error() {}, warning() {} }
const router = {
  useRoute: () => state.route,
  useRouter: () => ({
    replace: async location => { state.replacements.push(location); state.route.query = location.query },
    back: () => state.navigation.push('back'),
    push: location => state.navigation.push(location),
  }),
}
function compile(path, dependencies = {}) {
  const source = readFileSync(new URL(path, import.meta.url), 'utf8')
  const { descriptor, errors } = parse(source)
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: path, inlineTemplate: true })
  const code = transformSync(script.content, { format: 'cjs', loader: 'js' }).code
  const module = { exports: {} }
  const localRequire = id => {
    if (id === 'vue-router') return router
    if (id === 'element-plus') return { ElMessage: messages, ElMessageBox: {} }
    if (id.endsWith('/api/orders.js')) return api
    if (id.endsWith('/utils/orderErrors.js')) return { orderErrorMessage }
    if (id.endsWith('/utils/backNavigation.js')) return { canGoBack }
    if (id.endsWith('/utils/orderPresentation.js')) return { ACTION_LABEL: {}, appointmentExpired: () => false }
    if (id in dependencies) return dependencies[id]
    return require(id)
  }
  new Function('require', 'module', 'exports', code)(localRequire, module, module.exports)
  return module.exports.default
}
const Dialog = compile('../src/components/orders/CreateOrderDialog.vue')
const BackLink = compile('../src/components/ProfileBackLink.vue')
const Stub = defineComponent({ render: () => null })
const Orders = compile('../src/views/orders/OrdersView.vue', {
  '../../components/orders/CreateOrderDialog.vue': Dialog,
  '../../components/orders/OrderCard.vue': Stub,
  '../../components/orders/OrderDetailDialog.vue': Stub,
  '../../components/ProfileBackLink.vue': BackLink,
})
const renderer = createRenderer({
  createElement: type => ({ type, children: [], props: {}, listeners: {}, addEventListener(name, fn) { this.listeners[name] = fn }, removeEventListener() {} }),
  createText: text => ({ type: '#text', text }), createComment: text => ({ type: '#comment', text }),
  setText: (node, text) => { node.text = text }, setElementText: (node, text) => { node.text = text; node.children = [] },
  patchProp: (node, key, previous, value) => { node.props[key] = value },
  insert: (node, parent, anchor) => { node.parent = parent; const i = anchor ? parent.children.indexOf(anchor) : -1; if (i < 0) parent.children.push(node); else parent.children.splice(i, 0, node) },
  remove: node => { const list = node.parent?.children; if (list) { const i = list.indexOf(node); if (i >= 0) list.splice(i, 1) } },
  insertStaticContent: (content, parent) => { const node = { type: '#static', text: content, parent }; parent.children.push(node); return [node, node] },
  parentNode: node => node.parent, nextSibling: () => null,
})
const ElDialog = defineComponent({ props: ['modelValue'], setup: (props, { slots }) => () => props.modelValue ? h('dialog', slots.default?.()) : null })
async function flush() { for (let i = 0; i < 4; i++) { await Promise.resolve(); await nextTick() } }
function find(node, predicate) {
  if (predicate(node)) return node
  for (const child of node.children || []) { const found = find(child, predicate); if (found) return found }
}
function textOf(node) { return (node?.text || '') + (node?.children || []).map(textOf).join('') }
async function mount(query = {}) {
  state.route = reactive({ path: '/orders', query, hash: '#section' })
  state.lists = 0; state.creates = []; state.failure = null; state.replacements = []
  const root = { children: [] }
  const app = renderer.createApp(Orders)
  app.component('el-dialog', ElDialog)
  for (const name of ['el-skeleton', 'el-button', 'el-pagination']) app.component(name, Stub)
  app.mount(root)
  await flush()
  return { root, app }
}

test('orders list has a heading, role tabs and a back button', async () => {
  const { root, app } = await mount()
  try {
    assert.match(textOf(root), /我的订单/)
    assert.ok(find(root, node => node.type === 'button' && node.props.id === 'buyer-tab'))
    assert.ok(find(root, node => node.type === 'button' && node.props.class === 'profile-back-link'))
  } finally { app.unmount() }
})

test('orders back button returns to the personal homepage', async () => {
  const originalWindow = globalThis.window
  const { root, app } = await mount()
  try {
    const back = find(root, node => node.type === 'button' && node.props.class === 'profile-back-link')
    assert.match(textOf(back), /返回个人主页/)
    state.navigation = []
    // 从其它页面（例如商品详情）进入订单页时，统一落到个人主页
    for (const previous of ['/items/42?tab=detail', '', '/reports/new?targetId=42', 'https://example.com', '//example.com']) {
      globalThis.window = { history: { state: { back: previous } } }
      back.props.onClick()
    }
    assert.deepEqual(state.navigation, ['/me', '/me', '/me', '/me', '/me'])
    // 上一页正好是个人主页时走历史回退，避免历史里堆积重复的 /me
    state.navigation = []
    globalThis.window = { history: { state: { back: '/me' } } }
    back.props.onClick()
    assert.deepEqual(state.navigation, ['back'])
  } finally {
    if (originalWindow === undefined) delete globalThis.window
    else globalThis.window = originalWindow
    app.unmount()
  }
})
async function enterAndSubmit(root) {
  const input = find(root, node => node.type === 'input' && node.props.id === 'appoint-time')
  const textarea = find(root, node => node.type === 'textarea' && node.props.id === 'appoint-place')
  input.value = '2099-01-01T12:00'; input.listeners.input({ target: input })
  textarea.value = '图书馆'; textarea.listeners.input({ target: textarea })
  await flush()
  await find(root, node => node.type === 'form').props.onSubmit({ preventDefault() {} })
  await flush()
}

test('order entry opens valid IDs, clears query on close, and switches products', async () => {
  const { root, app } = await mount({ itemId: '123', keep: 'yes' })
  const today = new Date()
  const timeInput = find(root, node => node.type === 'input' && node.props.id === 'appoint-time')
  assert.equal(timeInput.props.type, 'datetime-local')
  assert.equal(timeInput.props.min, `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}T00:00`)
  assert.match(textOf(find(root, node => node.type === 'dialog')), /商品 #123/)
  const close = find(root, node => node.type === 'button' && textOf(node) === '返回')
  close.props.onClick(); await flush()
  assert.equal(find(root, node => node.type === 'dialog'), undefined)
  assert.deepEqual(state.replacements[0], { path: '/orders', query: { keep: 'yes' }, hash: '#section' })
  await flush(); assert.equal(find(root, node => node.type === 'dialog'), undefined)
  state.route.query = { itemId: '124' }; await flush()
  assert.match(textOf(find(root, node => node.type === 'dialog')), /商品 #124/)
  const input = find(root, node => node.type === 'input' && node.props.id === 'appoint-time')
  input.value = '2099-01-01T12:00'; input.listeners.input({ target: input }); await flush()
  state.route.query = { itemId: '125' }; await flush()
  assert.match(textOf(find(root, node => node.type === 'dialog')), /商品 #125/)
  assert.notEqual(find(root, node => node.type === 'input' && node.props.id === 'appoint-time'), input)
  app.unmount()
})

test('missing or invalid item ID keeps list visible without creating an order', async () => {
  const { root, app } = await mount()
  assert.equal(state.lists, 1)
  for (const itemId of ['0', '-1', '1e2', '1.5', ' 3', '9007199254740992', ['1', '2']]) {
    state.route.query = { itemId }; await flush()
    assert.equal(find(root, node => node.type === 'dialog'), undefined)
  }
  assert.equal(state.creates.length, 0)
  app.unmount()
})

test('successful submission refreshes list; conversation 409 remains visible and refreshes', async () => {
  const { root, app } = await mount({ itemId: '123' })
  await enterAndSubmit(root)
  assert.equal(state.creates[0].itemId, 123)
  assert.equal(state.lists, 2)
  assert.equal(find(root, node => node.type === 'dialog'), undefined)
  state.route.query = { itemId: '124' }; state.failure = { status: 409, code: 'ORDER_CONVERSATION_REQUIRED' }
  await flush(); await enterAndSubmit(root)
  assert.match(textOf(find(root, node => node.type === 'dialog')), /请先点击咨询卖家/)
  assert.equal(state.creates[1].itemId, 124)
  assert.equal(state.lists, 3)
  state.failure = { status: 409, code: 'ORDER_DUPLICATE_PENDING' }
  await enterAndSubmit(root)
  assert.match(textOf(find(root, node => node.type === 'dialog')), /待确认申请/)
  assert.equal(state.lists, 4)
  app.unmount()
})

test('chat uses the unchanged dialog props and event contract', () => {
  const source = readFileSync(new URL('../src/views/MessagesView.vue', import.meta.url), 'utf8')
  assert.match(source, /<CreateOrderDialog v-if="current\.itemId > 0" v-model="orderOpen" :item-id="current\.itemId" @created="onOrderCreated" @conflict="onOrderCreated"\s*\/>/)
  assert.match(source, /function onOrderCreated\(\) \{ refresh\(\); orderPanel\.value\?\.reload\(\) \}/)
  assert.deepEqual(Dialog.props, { modelValue: Boolean, itemId: { type: [Number, String], required: true }, demoMode: Boolean })
})
