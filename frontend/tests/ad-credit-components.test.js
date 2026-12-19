import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { parse, compileScript } from '@vue/compiler-sfc'
import { createRenderer, h, nextTick, ref } from 'vue'

// Mount the production SFC with Vue's renderer without requiring a DOM runtime.
// D 的信用徽章会通过 useCreditRefresh 访问 window/document 事件，这里给一个最小桩，避免 node 环境报错。
globalThis.window ??= { addEventListener() {}, removeEventListener() {}, setInterval: () => 1, clearInterval() {} }
globalThis.document ??= { addEventListener() {}, removeEventListener() {}, visibilityState: 'visible' }
const componentUrl = new URL('../src/components/CreditBadge.vue', import.meta.url)
const source = await readFile(componentUrl, 'utf8')
const { descriptor } = parse(source)
const compiled = compileScript(descriptor, { id: 'ad-credit-test', inlineTemplate: true }).content
  .replace(/from (["'])vue\1/g, `from '${import.meta.resolve('vue')}'`)
  .replace(/from (["'])(\.{1,2}\/[^"']+)\1/g, (_, _q, spec) => `from '${new URL(spec, componentUrl).href}'`)
const { default: CreditBadge } = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

function node(type, text = '') { return { type, text, props: {}, children: [], parent: null } }
const renderer = createRenderer({
  createElement: type => node(type), createText: text => node('#text', text), createComment: text => node('#comment', text),
  setText: (n, text) => { n.text = text }, setElementText: (n, text) => { n.text = text; n.children = [] },
  patchProp: (n, key, oldValue, value) => { n.props[key] = value },
  parentNode: n => n.parent,
  nextSibling: n => n.parent?.children[n.parent.children.indexOf(n) + 1] ?? null,
  insert(n, parent, anchor = null) {
    if (n.parent) { const siblings = n.parent.children; siblings.splice(siblings.indexOf(n), 1) }
    n.parent = parent
    const index = anchor ? parent.children.indexOf(anchor) : -1
    if (index < 0) parent.children.push(n); else parent.children.splice(index, 0, n)
  },
  remove(n) { if (n.parent) { const siblings = n.parent.children; siblings.splice(siblings.indexOf(n), 1); n.parent = null } }
})
function allText(n) { return n.text + n.children.map(allText).join('') }
function hasClass(n, name) { return String(n.props.class || '').split(' ').includes(name) || n.children.some(c => hasClass(c, name)) }
async function settle() { await Promise.resolve(); await nextTick(); await nextTick() }

test('A/D credit badge renders the 59/60 boundary and refreshes on peer change', async () => {
  const id = ref(2)
  const client = { credit: async userId => userId === 2
    ? { score: 59, label: '信用待观察', lowCredit: true, warning: '该用户近期信用偏低，请核实后再面交' }
    : { score: 60, label: '信用待观察', lowCredit: false, warning: '' } }
  const root = node('root')
  const app = renderer.createApp({ render: () => h(CreditBadge, { client, userId: id.value }) })
  app.mount(root)
  await settle()
  assert.match(allText(root), /59/); assert.equal(hasClass(root, 'd-credit-warning'), true)
  id.value = 3
  await settle()
  assert.match(allText(root), /60/); assert.equal(hasClass(root, 'd-credit-warning'), false)
  app.unmount()
})
