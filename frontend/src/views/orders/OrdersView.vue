<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import OrderCard from '../../components/orders/OrderCard.vue'
import { listOrders } from '../../api/orders.js'
import { demoPage } from '../../utils/demoOrders.js'

const mode = ref('demo')
const role = ref('buyer')
const page = ref(1)
const pageSize = 3
const items = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref(null)
let sequence = 0

const title = computed(() => role.value === 'buyer' ? '我的购买' : '我的出售')
const subtitle = computed(() => role.value === 'buyer' ? '你发起的每一次交易，都在这里有迹可循。' : '查看收到的申请，和下一位同学约好见面。')

async function loadOrders() {
  const current = ++sequence
  loading.value = true
  error.value = null
  items.value = []
  total.value = 0
  try {
    const data = mode.value === 'demo'
      ? demoPage(role.value, page.value, pageSize)
      : await listOrders({ role: role.value, page: page.value, pageSize })
    if (current !== sequence) return
    items.value = data.items || []
    total.value = data.total || 0
  } catch (failure) {
    if (current !== sequence) return
    error.value = failure
    const message = failure.status === 401 ? '登录状态已失效，请先登录'
      : failure.status === 503 ? '订单服务尚未接入，请稍后再试'
      : failure.status === 403 ? '当前账号无权查看订单'
      : failure.status === 409 ? '订单状态已变化，请刷新'
      : failure.message || '订单加载失败'
    ElMessage.error(message)
  } finally {
    if (current === sequence) loading.value = false
  }
}

function changeRole(next) { role.value = next; page.value = 1 }
function changeMode(next) { mode.value = next; page.value = 1 }
watch([mode, role, page], loadOrders)
onMounted(loadOrders)
</script>

<template>
  <div class="orders-page">
    <section class="page-intro">
      <div class="intro-copy"><div class="eyebrow"><span class="eyebrow-line"></span> MY ORDERS / 订单中心</div><h1>我的订单<span class="heading-period">.</span></h1><p>从下单到见面，把每一段闲置旅程安排得明明白白。</p></div>
      <div class="intro-ornament" aria-hidden="true"><span class="ornament-circle"></span><span class="ornament-square"></span><span class="ornament-word">GOOD THINGS<br/>GO AROUND</span></div>
    </section>

    <div class="mode-bar"><div class="mode-copy"><strong>{{ mode === 'demo' ? '开发演示数据' : '真实接口模式' }}</strong><span>{{ mode === 'demo' ? '当前内容仅供页面预览，非真实订单。' : '直接请求后端；失败时不会使用演示数据。' }}</span></div><div class="mode-switch" role="group" aria-label="数据来源"><button type="button" :class="{ selected: mode === 'demo' }" @click="changeMode('demo')">演示数据</button><button type="button" :class="{ selected: mode === 'live' }" @click="changeMode('live')">真实接口</button></div></div>

    <section class="orders-panel" aria-label="订单列表">
      <div class="panel-heading"><div><div class="section-kicker">YOUR TRANSACTIONS</div><h2>{{ title }}</h2><p>{{ subtitle }}</p></div><div class="count-badge">{{ total }} <span>笔订单</span></div></div>
      <div class="role-tabs" role="tablist" aria-label="订单角色"><button id="buyer-tab" type="button" role="tab" :aria-selected="role === 'buyer'" :class="{ active: role === 'buyer' }" @click="changeRole('buyer')">我的购买</button><button id="seller-tab" type="button" role="tab" :aria-selected="role === 'seller'" :class="{ active: role === 'seller' }" @click="changeRole('seller')">我的出售</button></div>
      <div class="list-area" aria-live="polite">
        <div v-if="loading" class="loading-stack" aria-label="订单加载中"><el-skeleton v-for="n in 3" :key="n" :rows="4" animated /></div>
        <div v-else-if="error" class="state-box error-box"><div class="state-icon">!</div><h3>订单暂时无法加载</h3><p>{{ error.message || '请检查网络或稍后再试。' }}</p><el-button @click="loadOrders">重新加载</el-button></div>
        <div v-else-if="items.length === 0" class="state-box"><div class="state-icon empty-icon">○</div><h3>这里还没有订单</h3><p>新的交易，从一件心仪的闲置开始。</p></div>
        <div v-else class="cards-stack"><OrderCard v-for="order in items" :key="order.orderId" :order="order" :role="role" /></div>
      </div>
      <div v-if="!loading && !error && total > pageSize" class="pagination-row"><span>共 {{ total }} 笔，当前第 {{ page }} 页</span><el-pagination background layout="prev, pager, next" :total="total" :page-size="pageSize" :current-page="page" @current-change="page = $event" /></div>
    </section>
    <p class="page-footnote">订单操作按钮将在下一阶段接入真实接口。当前订单列表未提供商品名称、价格或图片。</p>
  </div>
</template>
