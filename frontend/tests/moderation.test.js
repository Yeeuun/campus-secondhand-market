import test from 'node:test'
import assert from 'node:assert/strict'
import { assessMessage, softRiskTerms } from '../src/utils/moderation.js'
import { canOpenOrder, peerProfileRoute, showRiskBanner, nearBottom } from '../src/utils/messages.js'

test('V1.1 normalization blocks phone links and each configured category', () => {
  for (const text of ['１ ３ ８ ０ ０ １ ３ ８ ０ ０ ０', 'h t t p s : / /example.com', 'www.example.cn', 'example.org', '傻 逼', '代 考', '裸 聊', '刷 信 誉', '微信 13800138000']) assert.equal(assessMessage(text).hard, true, text)
})
test('risk visibility, peer ID navigation and order eligibility are explicit', () => {
  assert.equal(showRiskBanner(assessMessage('微信'),false),true)
  assert.equal(showRiskBanner(assessMessage('微信'),true),false)
  assert.equal(showRiskBanner(assessMessage('微信'),false),true) // a newly selected conversation resets dismissal
  assert.equal(peerProfileRoute({id:7,peer:{id:1,nickname:'same'}}),'/profiles/1?fromConversation=7')
  assert.equal(peerProfileRoute({id:7,peer:{id:2,nickname:'same'}}),'/profiles/2?fromConversation=7')
  assert.equal(canOpenOrder({buyer:true,itemStatus:'on_sale',readOnly:false}),true)
  for (const thread of [{buyer:false,itemStatus:'on_sale'},{buyer:true,itemStatus:'sold'},{buyer:true,itemStatus:'off_shelf'},{buyer:true,itemStatus:'on_sale',readOnly:true}]) assert.equal(canOpenOrder(thread),false)
})
test('platform and payment warnings are soft; ordinary trade numbers pass', () => {
  for (const text of ['微信','ＱＱ','wx','加我','押金','先款']) assert.deepEqual(assessMessage(text), {hard:false,soft:true})
  for (const text of ['价格 120.50 元，明天 18:30','型号 123456，2 件','iPhone 15 256GB']) assert.deepEqual(assessMessage(text),{hard:false,soft:false})
})
test('scroll threshold distinguishes reading older messages', () => {
  assert.equal(nearBottom({scrollHeight:1000,clientHeight:400,scrollTop:553}),true)
  assert.equal(nearBottom({scrollHeight:1000,clientHeight:400,scrollTop:551}),false)
})
test('risk term changes distinguish new warnings from ordinary editing', () => {
  assert.deepEqual(softRiskTerms('微信 你好'),softRiskTerms('微信 你好呀'))
  assert.ok(softRiskTerms('微信 押金').includes('押金'))
  assert.deepEqual(softRiskTerms('普通内容'),[])
})
