import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { parse, compileScript } from '@vue/compiler-sfc'
import { transformSync } from 'esbuild'
import { createRenderer, defineComponent, h, nextTick, ref } from 'vue'

const require = createRequire(import.meta.url)
const calls = []
let status = async () => ({ available: true, gatewayState: 'AVAILABLE', summaryEligible: true })
let ask = async () => ({ answer: '标价为 ¥100。', disclaimer: '信息来自商品描述与平台规则，最终以卖家回复为准', sources: [], needsHuman: true })
let summarize = async () => ({ price: { status: 'UNCONFIRMED', value: '100元' }, summary: '价格未确认' })
function evaluate(source, deps = {}) {
  const code = transformSync(source, { format: 'cjs', loader: 'js' }).code
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)(id => deps[id] || require(id), module, module.exports)
  return module.exports
}
const api = {
  customerStatus: id => { calls.push(['status', id]); return status(id) },
  askCustomer: body => { calls.push(['ask', body]); return ask(body) },
  summarizeConversation: id => { calls.push(['summary', id]); return summarize(id) }
}
const helpers = evaluate(readFileSync(new URL('../src/composables/useAiAvailability.js', import.meta.url), 'utf8'), { '../api/m14/index.js': api })
function component(path, dependencies = {}) {
  const { descriptor, errors } = parse(readFileSync(new URL(path, import.meta.url), 'utf8'))
  assert.deepEqual(errors, [])
  return evaluate(compileScript(descriptor, { id: path, inlineTemplate: true }).content, {
    '../../api/m14/index.js': api, '../../composables/useAiAvailability.js': helpers, ...dependencies
  }).default
}
const Customer = component('../src/components/m14/AiCustomerPanel.vue')
const Summary = component('../src/components/m14/AiSummaryPanel.vue')
const CustomerDialog = component('../src/components/m14/AiCustomerDialog.vue', {
  './AiCustomerPanel.vue': Customer
})
const renderer = createRenderer({
  createElement: type => ({ type, children: [], props: {} }),
  createText: text => ({ type: '#text', text }),
  createComment: text => ({ type: '#comment', text }),
  setText: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text; node.children = [] },
  patchProp: (node, key, old, value) => { node.props[key] = value },
  insert: (node, parent, anchor) => { node.parent = parent; const i = anchor ? parent.children.indexOf(anchor) : -1; if (i < 0) parent.children.push(node); else parent.children.splice(i, 0, node) },
  remove: node => { const list = node.parent?.children; if (list) { const i = list.indexOf(node); if (i >= 0) list.splice(i, 1) } },
  insertStaticContent: (content, parent) => { const node = { type: '#static', text: content, parent }; parent.children.push(node); return [node, node] },
  parentNode: node => node.parent,
  nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null
})
const find = (node, predicate) => predicate(node) ? node : (node.children || []).map(child => find(child, predicate)).find(Boolean)
const text = node => (node?.text || '') + (node?.children || []).map(text).join('')
async function flush() { for (let i = 0; i < 5; i++) { await Promise.resolve(); await nextTick() } }
function deferred() { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }

test('labels and disclaimer are displayed once', () => {
  assert.equal(helpers.stripDisclaimer('价格。' + helpers.AI_DISCLAIMER + helpers.AI_DISCLAIMER), '价格。')
  assert.equal(helpers.agreementLabel('UNCONFIRMED'), '未确认')
  assert.equal(helpers.agreementLabel('CONFLICT'), '存在分歧')
})
test('home asks without product context and offers search instead of seller consultation', async () => {
  calls.length = 0
  ask = async () => ({ answer: '请使用首页搜索筛选。', disclaimer: '信息来自平台公开规则，最终以平台说明为准',
    guidance: 'SEARCH', needsHuman: false, sources: [] })
  let searched = false
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, { scene: 'HOME', onSearch: () => { searched = true } }) }))
  const root = { children: [] }; app.mount(root); await flush()
  find(root, n => n.type === 'button' && text(n).includes('交易流程')).props.onClick()
  await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  assert.deepEqual(calls[0][1], { itemId: null, conversationId: null, scene: 'HOME', history: [], question: '交易流程是什么？' })
  find(root, n => n.type === 'textarea').props.onInput({ target: { value: '那价格呢？' } })
  await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  assert.deepEqual(calls[1][1].history, [{ question: '交易流程是什么？', answer: '请使用首页搜索筛选。' }])
  find(root, n => n.type === 'button' && text(n).includes('首页搜索筛选')).props.onClick()
  assert.equal(searched, true)
  assert.equal(find(root, n => n.type === 'button' && text(n).includes('咨询卖家')), undefined)
  app.unmount()
})
test('home offers wanted navigation only for wanted guidance', async () => {
  ask = async () => ({ answer: '登录后可发布求购。', guidance: 'WANTED', needsHuman: false })
  let wanted = false
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, {
    scene: 'HOME', wantedAvailable: true, onWanted: () => { wanted = true }
  }) }))
  const root = { children: [] }; app.mount(root); await flush()
  find(root, n => n.type === 'textarea').props.onInput({ target: { value: '如何发布求购？' } })
  await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  find(root, n => n.type === 'button' && text(n).includes('前往求购专区')).props.onClick()
  assert.equal(wanted, true)
  assert.equal(find(root, n => n.type === 'button' && text(n).includes('首页搜索筛选')), undefined)
  app.unmount()
})

test('home falls back to search when wanted route is unavailable', async () => {
  ask = async () => ({ answer: '登录后可发布求购。', guidance: 'WANTED' })
  let searched = false
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, {
    scene: 'HOME', wantedAvailable: false, onSearch: () => { searched = true }
  }) }))
  const root = { children: [] }; app.mount(root); await flush()
  find(root, n => n.type === 'textarea').props.onInput({ target: { value: '如何发布求购？' } })
  await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  assert.match(text(root), /尚未接入求购专区/)
  assert.equal(find(root, n => n.type === 'button' && text(n).includes('前往求购专区')), undefined)
  find(root, n => n.type === 'button' && text(n).includes('首页搜索筛选')).props.onClick()
  assert.equal(searched, true)
  app.unmount()
})

test('customer sends scoped questions, emits consultation, drops stale responses', async () => {
  calls.length = 0
  const id = ref(1), pending = deferred()
  ask = () => pending.promise
  let consulted = false
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, { itemId: id.value, onConsult: () => { consulted = true } }) }))
  const root = { children: [] }; app.mount(root); await flush()
  const quick = find(root, n => n.type === 'button' && text(n).includes('商品多少钱'))
  quick.props.onClick(); await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  assert.equal(calls[0][1].itemId, 1)
  id.value = 2; await flush()
  pending.resolve({ answer: '旧回答', needsHuman: true }); await flush()
  assert.doesNotMatch(text(root), /旧回答/)
  ask = async () => ({ answer: '价格。' + helpers.AI_DISCLAIMER, disclaimer: helpers.AI_DISCLAIMER, needsHuman: true })
  find(root, n => n.type === 'button' && text(n).includes('商品多少钱')).props.onClick(); await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  find(root, n => n.type === 'button' && text(n).includes('咨询卖家')).props.onClick()
  assert.equal(consulted, true)
  app.unmount()
})

test('customer dialog closes in place for home, item and conversation scenes', async () => {
  for (const scene of ['HOME', 'ITEM', 'CONVERSATION']) {
    const open = ref(true), pageState = ref('保留原页面状态')
    const app = renderer.createApp(defineComponent({ setup: () => () => h('section', [
      h('p', pageState.value), h(CustomerDialog, { modelValue: open.value, scene,
        itemId: scene === 'ITEM' ? 10 : null, conversationId: scene === 'CONVERSATION' ? 20 : null,
        'onUpdate:modelValue': value => { open.value = value } })
    ]) }))
    app.component('el-dialog', defineComponent({ props: ['modelValue'], emits: ['update:modelValue'],
      setup: (props, { slots, emit }) => () => props.modelValue ? h('dialog', [
        h('button', { class: 'dialog-close', onClick: () => emit('update:modelValue', false) }, '关闭'), slots.default?.(), slots.footer?.()
      ]) : null }))
    const root = { children: [] }; app.mount(root); await flush()
    find(root, n => n.type === 'button' && n.props.class === 'dialog-close').props.onClick(); await flush()
    assert.equal(open.value, false)
    assert.equal(find(root, n => n.type === 'dialog'), undefined)
    assert.match(text(root), /保留原页面状态/)
    app.unmount()
  }
})
test('summary requires eligibility and clears old conversation results', async () => {
  const id = ref(1), eligible = ref(false), pending = deferred()
  summarize = () => pending.promise
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Summary, { conversationId: id.value, eligible: eligible.value, usable: true }) }))
  app.component('el-dialog', defineComponent({
    props: ['modelValue'],
    setup: (props, { slots }) => () => props.modelValue ? h('dialog', [slots.default?.(), slots.footer?.()]) : null
  }))
  const root = { children: [] }; app.mount(root); await flush()
  assert.equal(find(root, n => n.type === 'button'), undefined)
  eligible.value = true; await flush()
  find(root, n => n.type === 'button').props.onClick(); await flush()
  id.value = 2; await flush()
  pending.resolve({ summary: '旧摘要' }); await flush()
  assert.doesNotMatch(text(root), /旧摘要/)
  summarize = async () => ({ price: { status: 'UNCONFIRMED', value: '100元' }, summary: '价格未确认' })
  find(root, n => n.type === 'button').props.onClick(); await flush()
  await flush()
  assert.match(text(root), /未确认/)
  find(root, n => n.type === 'button' && text(n) === '完成').props.onClick(); await flush()
  assert.equal(find(root, n => n.type === 'dialog'), undefined)
  assert.ok(find(root, n => n.type === 'button' && text(n).includes('一键会话摘要')))
  app.unmount()
})
test('availability ignores stale status and distinguishes personal limits', async () => {
  calls.length = 0
  const id = ref(1), pending = deferred()
  status = n => n === 1 ? pending.promise : Promise.resolve({ available: false, gatewayState: 'AVAILABLE', userRateLimited: true })
  let ai
  const app = renderer.createApp(defineComponent({ setup() { ai = helpers.useAiAvailability(() => ({ key: id.value, conversationId: id.value })); return () => h('div') } }))
  app.mount({ children: [] }); id.value = 2; await flush()
  assert.equal(ai.kind.value, 'user-limited'); assert.equal(ai.canShow.value, true); assert.equal(ai.canUse.value, false)
  pending.resolve({ available: true, gatewayState: 'AVAILABLE' }); await flush()
  assert.equal(ai.kind.value, 'user-limited')
  ai.degraded('TIMEOUT'); assert.equal(ai.canShow.value, false)
  app.unmount()
})

test('personal limit has no consultation or fallback and is excluded from history', async () => {
  calls.length = 0
  let count = 0, wait
  ask = async () => ++count === 1
    ? { degraded: true, reason: 'USER_RATE_LIMIT', retryAfterSeconds: 12, needsHuman: false }
    : { answer: 'ok', degraded: false, needsHuman: false }
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, {
    itemId: 1, onDegraded: (reason, seconds) => { wait = [reason, seconds] }
  }) }))
  const root = { children: [] }; app.mount(root); await flush()
  const submit = async value => {
    find(root, n => n.type === 'textarea').props.onInput({ target: { value } })
    await flush()
    find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  }
  await submit('first')
  assert.deepEqual(wait, ['USER_RATE_LIMIT', 12])
  assert.match(text(root), /12/)
  assert.equal(find(root, n => n.type === 'button' && text(n).includes('咨询卖家')), undefined)
  await submit('second')
  assert.deepEqual(calls[1][1].history, [])
  app.unmount()
})

test('history rolls over four turns and resets when item changes', async () => {
  calls.length = 0
  const id = ref(4)
  ask = async () => ({ answer: 'ok', degraded: false })
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, { itemId: id.value, scene: 'ITEM' }) }))
  const root = { children: [] }; app.mount(root); await flush()
  async function send(value) {
    find(root, n => n.type === 'textarea').props.onInput({ target: { value } })
    await flush()
    find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  }
  for (let i = 1; i <= 6; i++) await send(String(i))
  assert.deepEqual(calls[5][1].history.map(t => t.question), ['2', '3', '4', '5'])
  id.value = 5; await flush(); await send('new')
  assert.deepEqual(calls[6][1].history, [])
  app.unmount()
})

test('summary eligibility refreshes on new messages in the same conversation', async () => {
  const revision = ref(9)
  status = async () => ({ available: true, gatewayState: 'AVAILABLE', summaryEligible: revision.value >= 10 })
  let ai
  const app = renderer.createApp(defineComponent({ setup() {
    ai = helpers.useAiAvailability(() => ({ key: 20, conversationId: 20, revision: revision.value }))
    return () => h('div')
  } }))
  app.mount({ children: [] }); await flush()
  assert.equal(ai.state.value.summaryEligible, false)
  revision.value = 10; await flush()
  assert.equal(ai.state.value.summaryEligible, true)
  app.unmount()
})

test('read-only conversation suppresses consultation action', async () => {
  ask = async () => ({ answer: '请核实', needsHuman: true, degraded: false })
  const app = renderer.createApp(defineComponent({ setup: () => () => h(Customer, {
    scene: 'CONVERSATION', conversationId: 20, canConsult: false
  }) }))
  const root = { children: [] }; app.mount(root); await flush()
  find(root, n => n.type === 'textarea').props.onInput({ target: { value: '问题' } })
  await flush()
  find(root, n => n.type === 'form').props.onSubmit({ preventDefault() {} }); await flush()
  assert.equal(find(root, n => n.type === 'button' && text(n).includes('咨询卖家')), undefined)
  app.unmount()
})
