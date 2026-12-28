import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { parse, compileScript } from '@vue/compiler-sfc'
import { transformSync } from 'esbuild'
import { createRenderer, defineComponent, h, nextTick, reactive } from 'vue'
import * as presentation from '../src/utils/orderPresentation.js'

const require = createRequire(import.meta.url)
const calls = [], pending = []
const { descriptor } = parse(readFileSync(new URL('../src/components/orders/OrderDetailDialog.vue', import.meta.url), 'utf8'))
const code = transformSync(compileScript(descriptor, { id: 'detail', inlineTemplate: true }).content, { format: 'cjs', loader: 'js' }).code
const mod = { exports: {} }
new Function('require', 'module', 'exports', code)(id => {
  if (id === '../../api/d.js') return { dClient: { eligibility: id => { calls.push(id); return new Promise((resolve, reject) => pending.push({ resolve, reject })) } } }
  if (id === '../../utils/orderPresentation.js') return presentation
  if (id === '../../utils/orderErrors.js') return { orderErrorMessage: () => '错误' }
  if (id === './OrderCover.vue') return defineComponent({ render: () => null })
  return require(id)
}, mod, mod.exports)
const renderer = createRenderer({
 createElement: type => ({ type, children: [], props: {} }),
 createText: text => ({ type: '#text', text }), createComment: text => ({ type: '#comment', text }),
 setText: (n,t) => { n.text=t }, setElementText: (n,t) => { n.text=t; n.children=[] },
 patchProp: (n,k,p,v) => { n.props[k]=v },
 insert: (n,p,a) => { n.parent=p; const i=a?p.children.indexOf(a):-1; if(i<0)p.children.push(n);else p.children.splice(i,0,n) },
 remove: n => { const a=n?.parent?.children; if(a){const i=a.indexOf(n);if(i>=0)a.splice(i,1)} },
 insertStaticContent: (s,p) => {const n={type:'#static',text:s,parent:p};p.children.push(n);return [n,n]},
 parentNode: n=>n?.parent, nextSibling: n=>{const a=n?.parent?.children; return a?.[a.indexOf(n)+1] || null},
})
const Dialog=defineComponent({ props:['modelValue'],setup:(p,{slots})=>()=>p.modelValue?h('dialog',slots.default?.()):null })
const Link=defineComponent({ props:['to'],setup:(p,{slots})=>()=>h('a',{to:p.to},slots.default?.()) })
const order=(id,status='completed')=>({orderId:id,itemId:id+10,status,itemTitleSnapshot:'商品',itemPriceSnapshot:1,buyerId:2,sellerId:1})
const text=n=>(n?.text||'')+(n?.children||[]).map(text).join('')
function find(n,fn){if(fn(n))return n;for(const c of n.children||[]){const x=find(c,fn);if(x)return x}}
async function flush(){for(let i=0;i<5;i++){await Promise.resolve();await nextTick()}}
async function mount(initial){
 calls.length=0;pending.length=0
 const props=reactive(initial),root={children:[]},app=renderer.createApp({render:()=>h(mod.exports.default,props)})
 app.component('el-dialog',Dialog);app.component('RouterLink',Link);app.mount(root);await flush()
 return {props,root,app}
}
test('open completed order loads eligibility and exposes correct links',async()=>{
 const {props,root,app}=await mount({modelValue:false,order:order(1),role:'buyer'})
 assert.deepEqual(calls,[]);props.modelValue=true;await flush()
 assert.deepEqual(calls,[1]);assert.match(text(root),/正在查询评价资格/)
 pending[0].resolve({canReview:true,reason:'AVAILABLE'});await flush()
 assert.deepEqual(find(root,n=>n.type==='a'&&text(n)==='去评价').props.to,{name:'review',params:{orderId:1}})
 assert.deepEqual(find(root,n=>n.type==='a'&&text(n)==='举报订单').props.to,{path:'/reports/new',query:{targetType:'order',targetId:1,orderId:1,returnTo:'/orders'}})
 props.order=order(2,'pending_trade');await flush();assert.deepEqual(calls,[1]);assert.doesNotMatch(text(root),/待接入/)
 app.unmount()
})
test('existing review is visible and expired order cannot be reviewed',async()=>{
 const {props,root,app}=await mount({modelValue:true,order:order(1),role:'seller'})
 pending[0].resolve({canReview:false,reason:'REVIEW_EXISTS',review:{level:'good',content:'物品很好',images:[]}});await flush()
 assert.match(text(root),/已评价/)
 find(root,n=>n.type==='button'&&text(n)==='查看已有评价').props.onClick();await flush();assert.match(text(root),/物品很好/)
 props.order=order(2);await flush();pending[1].resolve({canReview:false,reason:'REVIEW_EXPIRED'});await flush()
 assert.match(text(root),/评价已截止/);assert.equal(find(root,n=>n.type==='a'&&text(n)==='去评价'),undefined);app.unmount()
})
test('failure can retry and stale result does not overwrite another order',async()=>{
 const {props,root,app}=await mount({modelValue:true,order:order(1),role:'buyer'})
 props.order=order(2);await flush();pending[0].resolve({canReview:true});pending[1].reject(new Error('network'));await flush()
 assert.match(text(root),/评价资格暂时无法查询/)
 find(root,n=>n.type==='button'&&text(n)==='重试').props.onClick();await flush();assert.deepEqual(calls,[1,2,2])
 pending[2].resolve({canReview:false,reason:'REVIEW_EXPIRED'});await flush();assert.match(text(root),/评价已截止/);app.unmount()
})
