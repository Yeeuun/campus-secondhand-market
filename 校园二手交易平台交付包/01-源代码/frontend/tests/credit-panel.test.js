import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { parse, compileScript } from '@vue/compiler-sfc'
import { createRenderer, h, nextTick } from 'vue'

globalThis.window ??= { addEventListener() {}, removeEventListener() {}, setInterval: () => 1, clearInterval() {} }
globalThis.document ??= { addEventListener() {}, removeEventListener() {}, visibilityState: 'visible' }
const moduleUrl = source => `data:text/javascript;base64,${Buffer.from(source).toString('base64')}`
const status = moduleUrl("export default { inheritAttrs: false, setup(_, { slots }) { return () => slots.default?.() } }")
async function component(name, replacements = {}) {
  const url = new URL(`../src/components/${name}.vue`, import.meta.url)
  const { descriptor } = parse(await readFile(url, 'utf8'))
  let source = compileScript(descriptor, { id: name, inlineTemplate: true }).content
  source = source.replace(/from (["'])vue\1/g, `from '${import.meta.resolve('vue')}'`)
    .replace(/from (["'])(\.{1,2}\/[^"']+)\1/g, (_, _quote, path) =>
      `from '${replacements[path] || new URL(path, url).href}'`)
  return { url: moduleUrl(source), ...(await import(moduleUrl(source))) }
}
const badge = await component('CreditBadge')
const { default: Panel } = await component('CreditPanel', {
  './CreditBadge.vue': badge.url, './StatusMessage.vue': status
})
const node = (type, text = '') => ({ type, text, props: {}, children: [], parent: null })
const renderer = createRenderer({
  createElement: type => node(type), createText: text => node('#text', text), createComment: text => node('#comment', text),
  setText: (n, text) => { n.text = text },
  setElementText: (n, text) => { n.text = text; n.children = [] },
  patchProp: (n, key, _old, value) => { n.props[key] = value },
  parentNode: n => n.parent,
  nextSibling: n => n.parent?.children[n.parent.children.indexOf(n) + 1],
  insert(n, parent, anchor = null) {
    if (n.parent) { const siblings = n.parent.children; siblings.splice(siblings.indexOf(n), 1) }
    n.parent = parent
    const index = anchor ? parent.children.indexOf(anchor) : -1
    if (index < 0) parent.children.push(n); else parent.children.splice(index, 0, n)
  },
  remove(n) { if (n.parent) { n.parent.children.splice(n.parent.children.indexOf(n), 1); n.parent = null } }
})
const text = n => n.text + n.children.map(text).join('')
function find(n, predicate) { return predicate(n) ? n : n.children.map(c => find(c, predicate)).find(Boolean) }
async function settle() { for (let i = 0; i < 5; i++) { await Promise.resolve(); await nextTick() } }

test('个人信誉页展示真实响应、低信用提示与分页', async () => {
  const calls = []
  const client = {
    credit: async () => ({ score: 59, label: '信用待观察', lowCredit: true, warning: '请核实后再面交' }),
    creditLogs: async params => {
      calls.push(params)
      return { total: 11, items: [{ id: params.page, reasonType: 'review', delta: -5, balance: 59, refId: 8, voided: true }] }
    }
  }
  const root = node('root'), app = renderer.createApp({ render: () => h(Panel, { client, userId: 2 }) })
  app.mount(root); await settle()
  assert.match(text(root), /我的信誉分/); assert.match(text(root), /59/)
  assert.match(text(root), /请核实后再面交/); assert.match(text(root), /计分权重已剔除/)
  const next = find(root, n => n.type === 'button' && text(n) === '下一页')
  next.props.onClick(); await settle()
  assert.deepEqual(calls, [{ page: 1, pageSize: 10 }, { page: 2, pageSize: 10 }])
  assert.match(text(root), /第 2 页/); app.unmount()
})

test('个人信誉流水失败可重试并显示空态', async () => {
  let attempts = 0
  const client = {
    credit: async () => ({ score: 100, label: '信用良好' }),
    creditLogs: async () => { if (!attempts++) throw new Error('加载失败'); return { items: [], total: 0 } }
  }
  const root = node('root'), app = renderer.createApp({ render: () => h(Panel, { client, userId: 1 }) })
  app.mount(root); await settle()
  assert.match(text(root), /加载失败/)
  find(root, n => n.type === 'button' && text(n) === '重新加载').props.onClick()
  await settle(); assert.match(text(root), /暂无信用变动记录/); app.unmount()
})
