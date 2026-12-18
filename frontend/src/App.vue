<script setup>
import { ref } from 'vue'
import { createDClient, ReviewForm, ReviewList, ReportForm, CreditBadge, CreditPanel, AdminReviewHide } from './d-module.js'
const userId = ref(null), chosenUser = ref(1), csrf = ref(''), tab = ref('review'), orderId = ref(null), error = ref(''), loading = ref(false), refresh = ref(0)
const orders = ref([]), creating = ref(false)
const moderationReviewId = ref(null)
const client = createDClient({ getCsrfToken: () => csrf.value, onAuthExpired: () => { userId.value = null; error.value = '登录已失效，请重新进入。' } })
async function demoRequest(method = 'GET') {
  const response = await fetch('/demo/orders', { method, credentials: 'same-origin', headers: method === 'POST' ? { 'X-CSRF-TOKEN': csrf.value } : {} })
  const result = await response.json()
  if (!response.ok) throw new Error(result.message || '演示订单加载失败')
  return result.data
}
async function loadOrders(preferred) {
  orders.value = await demoRequest()
  orderId.value = orders.value.find(order => order.orderId === preferred)?.orderId ?? orders.value.find(order => order.canReview)?.orderId ?? orders.value[0]?.orderId ?? null
}
async function newDemoOrder() {
  if (creating.value) return
  creating.value = true; error.value = ''
  try { const result = await demoRequest('POST'); await loadOrders(result.orderId) }
  catch (e) { error.value = e.message }
  finally { creating.value = false }
}
async function reviewed() {
  refresh.value++
  try { await loadOrders(orderId.value) } catch (e) { error.value = e.message }
}
async function login() {
  loading.value = true; error.value = ''
  try {
    const response = await fetch('/demo/session', { method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ userId: Number(chosenUser.value) }) })
    const result = await response.json()
    if (!response.ok) throw new Error(result.message || '登录失败')
    orders.value = []; orderId.value = null
    userId.value = result.data.userId; csrf.value = result.data.csrfToken; refresh.value++
    await loadOrders()
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
</script>

<template>
  <header class="site-header"><div class="brand"><span class="brand-mark">校</span><div><strong>校园集市</strong><small>评价与举报</small></div></div><span class="demo-label">D 模块联调演示</span></header>
  <main>
    <section v-if="!userId" class="login-panel"><p class="eyebrow">CAMPUS MARKET</p><h1>让每一次交易都有反馈</h1><p class="intro">评价真实的交易体验，向管理员反馈违规问题。</p><form @submit.prevent="login"><label class="d-field">本地演示身份<select v-model="chosenUser"><option :value="1">买家小林 · #1</option><option :value="2">卖家小陈 · #2</option><option :value="3">其他同学 · #3（测试越权）</option><option :value="4">信誉治理演示管理员 · #4</option></select></label><p v-if="error" role="alert" class="d-error">{{ error }}</p><button class="d-primary" :disabled="loading">{{ loading?'正在进入…':'进入演示' }}</button></form><p class="d-help">此入口仅用于本地演示。正式联调使用 A 模块的校园邮箱登录。</p></section>
    <template v-else>
      <div class="workspace-title"><div><p class="eyebrow">交易反馈</p><h1>评价与举报</h1></div><div class="account"><span>当前同学 #{{ userId }}</span><button @click="userId=null">切换演示身份</button></div></div>
      <nav class="tabs credit-enabled-tabs" aria-label="功能切换"><button v-for="entry in [{id:'review',name:'提交评价'},{id:'item',name:'商品评价'},{id:'user',name:'收到的评价'},{id:'report',name:'举报问题'},{id:'credit',name:'我的信誉分'}]" :key="entry.id" :class="{active:tab===entry.id}" :aria-current="tab===entry.id?'page':undefined" @click="tab=entry.id">{{ entry.name }}</button></nav>
      <button v-if="userId===4" type="button" @click="tab='credit-admin'">恶意评价隐藏与重算</button>
      <div :key="userId" class="content-panel">
        <template v-if="tab==='review'">
          <h2>这次交易，还满意吗？</h2>
          <p v-if="error" role="alert" class="d-error">{{ error }}</p>
          <button data-action="new-demo-order" type="button" :disabled="creating || ![1,2].includes(userId)" @click="newDemoOrder">{{ creating ? '正在创建…' : '新建可评价演示订单' }}</button>
          <p class="d-help">仅用于本地演示：新建一笔刚完成的订单，买家和卖家各可评价一次，保留已有记录。</p>
          <p v-if="![1,2].includes(userId)" class="d-notice">当前为非交易参与人，请切换买家或卖家体验提交评价。</p>
          <label v-if="orders.length" class="d-field order-picker">演示订单<select v-model="orderId"><option v-for="order in orders" :key="order.orderId" :value="order.orderId">{{ order.label }}</option></select></label>
          <ReviewForm v-if="orderId" :client="client" :order-id="orderId" @submitted="reviewed" />
          <p v-else-if="[1,2].includes(userId)" class="d-notice">暂无演示订单，请点击上方按钮新建。</p>
        </template>
        <template v-else-if="tab==='item'"><h2>商品 #10 的已买评价</h2><CreditBadge :client="client" :user-id="2" :refresh-key="refresh" /><ReviewList :client="client" :item-id="10" :refresh-key="refresh" /></template>
        <template v-else-if="tab==='user'"><h2>我收到的评价</h2><CreditBadge :client="client" :user-id="userId" :refresh-key="refresh" /><ReviewList :client="client" :user-id="userId" :refresh-key="refresh" /></template>
        <template v-else-if="tab==='credit'"><CreditPanel :client="client" :user-id="userId" :refresh-key="refresh" /></template>
        <template v-else-if="tab==='credit-admin' && userId===4"><h2>隐藏恶意评价</h2><label class="d-field">评价编号<input v-model.number="moderationReviewId" type="number" min="1" step="1" /></label><AdminReviewHide v-if="Number.isInteger(moderationReviewId) && moderationReviewId>0" :client="client" :review-id="moderationReviewId" @hidden="refresh++" /></template>
        <template v-else><h2>举报商品 #10</h2><ReportForm :client="client" target-type="item" :target-id="10" /></template>
      </div>
      <p class="footer-note">商品与订单为本地演示数据；评价、举报和图片由后端真实保存。举报处置由 E 模块接入。</p>
    </template>
  </main>
</template>
