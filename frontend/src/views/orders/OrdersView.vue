<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import OrderCard from '../../components/orders/OrderCard.vue'
import CreateOrderDialog from '../../components/orders/CreateOrderDialog.vue'
import OrderDetailDialog from '../../components/orders/OrderDetailDialog.vue'
import { listOrders, getOrder, acceptOrder, rejectOrder, cancelOrder, completeOrder } from '../../api/orders.js'
import { ACTION_LABEL, appointmentExpired } from '../../utils/orderPresentation.js'
import { orderErrorMessage } from '../../utils/orderErrors.js'

const route = useRoute()
const router = useRouter()
const demoAllowed = false
const mode = ref(demoAllowed ? 'demo' : 'live')
async function demoStore() {
  if (!demoAllowed) throw new Error('演示模式仅限开发环境')
  return import('../../utils/demoOrders.js')
}
const role = ref('buyer')
const page = ref(1)
const pageSize = 3
const items = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref(null)
const pendingOrderId = ref(null)
const createOpen = ref(false)
const detailOpen = ref(false)
const detailId = ref(null)
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref(null)
let detailSequence = 0
let sequence = 0

const title = computed(() => role.value === 'buyer' ? '我的购买' : '我的出售')
const subtitle = computed(() => role.value === 'buyer' ? '你发起的每一次交易，都在这里有迹可循。' : '查看收到的申请，和下一位同学约好见面。')
const requestedItemId = computed(() => {
  const raw = route.query.itemId
  if (typeof raw !== 'string' || !/^[1-9]\d*$/.test(raw)) return null
  const id = Number(raw)
  return Number.isSafeInteger(id) && id > 0 ? id : null
})
const createItemId = computed(() => mode.value === 'demo' ? requestedItemId.value || 218 : requestedItemId.value)

watch(requestedItemId, id => { createOpen.value = id !== null }, { immediate: true })
function onCreateOpenChange(open) {
  createOpen.value = open
  if (!open && requestedItemId.value !== null) {
    const { itemId, ...query } = route.query
    router.replace({ path: route.path, query, hash: route.hash })
  }
}

async function loadOrders() {
  const current = ++sequence
  loading.value = true
  error.value = null
  items.value = []
  total.value = 0
  try {
    const data = mode.value === 'demo'
      ? (await demoStore()).demoPage(role.value, page.value, pageSize)
      : await listOrders({ role: role.value, page: page.value, pageSize })
    if (current !== sequence) return
    const nextTotal = Number(data.total) || 0
    if (page.value > 1 && page.value > Math.max(1, Math.ceil(nextTotal / pageSize))) {
      page.value = Math.max(1, Math.ceil(nextTotal / pageSize))
      return
    }
    items.value = data.items || []
    total.value = nextTotal
  } catch (failure) {
    if (current !== sequence) return
    error.value = failure
    ElMessage.error(orderErrorMessage(failure))
  } finally {
    if (current === sequence) loading.value = false
  }
}

function changeRole(next) { role.value = next; page.value = 1 }
function changeMode(next) {
  if (!demoAllowed) return
  mode.value = next
  page.value = 1
}
async function loadDetail() {
  if (!detailOpen.value || !detailId.value) return
  const current = ++detailSequence
  detailLoading.value = true
  detailError.value = null
  try {
    const data = mode.value === 'demo' ? (await demoStore()).demoDetail(detailId.value) : await getOrder(detailId.value)
    if (current === detailSequence) detail.value = data
  } catch (failure) {
    if (current === detailSequence) { detail.value = null; detailError.value = failure }
  } finally { if (current === detailSequence) detailLoading.value = false }
}
function openDetail(id) { detailId.value = id; detail.value = null; detailOpen.value = true; loadDetail() }
async function refreshOrdersAndDetail() { await Promise.all([loadOrders(), loadDetail()]) }
async function onCreated() {
  const needsRoleChange = role.value !== 'buyer' || page.value !== 1
  role.value = 'buyer'
  page.value = 1
  if (!needsRoleChange) await loadOrders()
}

async function handleAction({ order, action }) {
  if (pendingOrderId.value !== null) return
  if (action === 'accept' && appointmentExpired(order)) {
    ElMessage.warning('预约时间已过，不能接单；可拒绝或取消申请')
    await refreshOrdersAndDetail()
    return
  }
  pendingOrderId.value = order.orderId
  try {
    await ElMessageBox.confirm(`确定要${ACTION_LABEL[action]}吗？`, '请确认订单操作', {
      type: action === 'cancel' || action === 'reject' ? 'warning' : 'info',
      confirmButtonText: ACTION_LABEL[action], cancelButtonText: '返回',
    })
    if (mode.value === 'demo') {
      const { demoOperate } = await demoStore()
      demoOperate(order.orderId, action, role.value)
    } else {
      const calls = { accept: acceptOrder, reject: rejectOrder, cancel: cancelOrder, complete: completeOrder }
      await calls[action](order.orderId)
    }
    ElMessage.success(mode.value === 'demo' ? '演示订单已更新' : '订单已更新')
    await refreshOrdersAndDetail()
  } catch (failure) {
    if (failure === 'cancel' || failure === 'close') return
    ElMessage.error(orderErrorMessage(failure))
    if (failure?.status === 409) await refreshOrdersAndDetail()
  } finally { pendingOrderId.value = null }
}
watch([mode, role, page], loadOrders)
watch([mode, role], () => { detailOpen.value = false; detailSequence++ })
watch(detailOpen, open => { if (!open) detailSequence++ })
onMounted(loadOrders)
</script>

<template>
  <div class="orders-page m04-scope">
    <section class="page-intro">
      <div class="intro-copy"><div class="eyebrow"><span class="eyebrow-line"></span> MY ORDERS / 订单中心</div><h1>我的订单<span class="heading-period">.</span></h1><p>从下单到见面，把每一段闲置旅程安排得明明白白。</p></div>
      <div class="intro-ornament" aria-hidden="true"><span class="ornament-circle"></span><span class="ornament-square"></span><span class="ornament-word">GOOD THINGS<br/>GO AROUND</span></div>
    </section>

    <div v-if="demoAllowed" class="mode-bar"><div class="mode-copy"><strong>{{ mode === 'demo' ? '开发演示数据' : '真实接口模式' }}</strong><span>{{ mode === 'demo' ? '当前内容仅供页面预览，非真实订单。' : '直接请求后端；失败时不会使用演示数据。' }}</span></div><div class="mode-switch" role="group" aria-label="数据来源"><button type="button" :class="{ selected: mode === 'demo' }" @click="changeMode('demo')">演示数据</button><button type="button" :class="{ selected: mode === 'live' }" @click="changeMode('live')">真实接口</button></div></div>

    <section class="orders-panel" aria-label="订单列表">
      <div class="panel-heading"><div><div class="section-kicker">YOUR TRANSACTIONS</div><h2>{{ title }}</h2><p>{{ subtitle }}</p></div><div class="heading-end"><button v-if="createItemId" type="button" class="create-trigger" @click="createOpen = true">发起购买申请</button><div class="count-badge">{{ total }} <span>笔订单</span></div></div></div>
      <div class="role-tabs" role="tablist" aria-label="订单角色"><button id="buyer-tab" type="button" role="tab" :aria-selected="role === 'buyer'" :class="{ active: role === 'buyer' }" @click="changeRole('buyer')">我的购买</button><button id="seller-tab" type="button" role="tab" :aria-selected="role === 'seller'" :class="{ active: role === 'seller' }" @click="changeRole('seller')">我的出售</button></div>
      <div class="list-area" aria-live="polite">
        <div v-if="loading" class="loading-stack" aria-label="订单加载中"><el-skeleton v-for="n in 3" :key="n" :rows="4" animated /></div>
        <div v-else-if="error" class="state-box error-box"><div class="state-icon">!</div><h3>订单暂时无法加载</h3><p>{{ orderErrorMessage(error) }}</p><el-button @click="loadOrders">重新加载</el-button></div>
        <div v-else-if="items.length === 0" class="state-box"><div class="state-icon empty-icon">○</div><h3>这里还没有订单</h3><p>新的交易，从一件心仪的闲置开始。</p></div>
        <div v-else class="cards-stack"><OrderCard v-for="order in items" :key="order.orderId" :order="order" :role="role" :busy="pendingOrderId !== null" @operate="handleAction" @detail="openDetail" /></div>
      </div>
      <div v-if="!loading && !error && total > pageSize" class="pagination-row"><span>共 {{ total }} 笔，当前第 {{ page }} 页</span><el-pagination background layout="prev, pager, next" :total="total" :page-size="pageSize" :current-page="page" @current-change="page = $event" /></div>
    </section>
    <p class="page-footnote">商品信息为下单时的快照；请以服务端最新订单状态为准。</p>
    <CreateOrderDialog v-if="createItemId" :key="createItemId" :model-value="createOpen" :item-id="createItemId" :demo-mode="mode === 'demo'" @update:model-value="onCreateOpenChange" @created="onCreated" @conflict="loadOrders" />
    <OrderDetailDialog v-model="detailOpen" :order="detail" :role="role" :loading="detailLoading" :error="detailError" :busy="pendingOrderId !== null" @operate="handleAction" @retry="loadDetail" />
  </div>
</template>
