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

test('sexual suggestions warn while explicit solicitation is blocked', () => {
  for (const text of ['搞黄吗', '搞 黄 吗', '搞黄色', '开房吗', '今晚开 房 吗', '一起开房', '想跟你睡', '求性感照', '要不要约Ｐ']) {
    assert.deepEqual(assessMessage(text), { hard: false, soft: true })
    assert.equal(showRiskBanner(assessMessage(text), false), true)
  }
  for (const text of ['一起约炮', '约 炮 吗', '约炮', '要不要一起做爱', '想跟你做爱', '给我裸照', '求一张裸体照', '想看你的私密裸照']) {
    assert.equal(assessMessage(text).hard, true, text)
    assert.equal(showRiskBanner(assessMessage(text), false), true)
  }
  for (const text of ['黄色连衣裙，成人均可穿', '性教育教材，九成新', '约个时间当面交易', '黄色裸眼 3D 海报', '睡觉用的枕头', '开房间放书', '酒店可以开房吗', '出差一起开房报销', '民宿开房需预约']) {
    assert.deepEqual(assessMessage(text), { hard: false, soft: false }, text)
  }
  assert.equal(assessMessage('搞黄吗 裸聊').hard, true)
  assert.deepEqual(assessMessage('交易搞黄了'), { hard: false, soft: false })
})
