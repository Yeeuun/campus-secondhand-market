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
import { canGoBack } from '../../utils/backNavigation.js'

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

function goBack() {
  if (canGoBack(window.history.state?.back)) router.back()
  else router.push('/items')
}

const actionDescriptions = {
  accept: '确认后订单将进入待交易，请按申请中的预约时间和地点进行校内交易。',
  reject: '拒绝后该购买申请将结束，请确认是否继续。',
  cancel: '取消后订单将结束，请确认是否继续。',
  complete: '请确认双方已完成交易。提交后将记录你的完成确认。',
}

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
    await ElMessageBox.confirm(actionDescriptions[action], ACTION_LABEL[action], {
      customClass: 'm04-operation-confirm',
      confirmButtonClass: action === 'cancel' || action === 'reject' ? 'm04-danger-confirm' : 'm04-theme-confirm',
      showClose: true,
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
      <button type="button" class="back-link" @click="goBack">← 返回上一页</button>
      <div class="intro-copy"><h1>我的订单</h1><p>查看购买申请和出售订单，跟进每一笔交易。</p></div>
    </section>

    <div v-if="demoAllowed" class="mode-bar"><div class="mode-copy"><strong>{{ mode === 'demo' ? '开发演示数据' : '真实接口模式' }}</strong><span>{{ mode === 'demo' ? '当前内容仅供页面预览，非真实订单。' : '直接请求后端；失败时不会使用演示数据。' }}</span></div><div class="mode-switch" role="group" aria-label="数据来源"><button type="button" :class="{ selected: mode === 'demo' }" @click="changeMode('demo')">演示数据</button><button type="button" :class="{ selected: mode === 'live' }" @click="changeMode('live')">真实接口</button></div></div>

    <section class="orders-panel" aria-label="订单列表">
      <div class="panel-heading"><div><h2>{{ title }}</h2><p>{{ subtitle }}</p></div><div class="heading-end"><button v-if="createItemId" type="button" class="create-trigger" @click="createOpen = true">发起购买申请</button><div class="count-badge">{{ total }} <span>笔订单</span></div></div></div>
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

<style scoped>
.orders-page {
  --forest: #4f46e5;
  --forest-deep: #3730a3;
  --cream: #f6f7fb;
  --ink: #0f172a;
  --text: #334155;
  --muted: #64748b;
  --line: #e3e8f1;
  --shadow: 0 3px 10px #253b6404;
  width: 100%;
  max-width: 1180px;
  margin: 0 auto;
  padding: 30px 28px 38px;
  flex: 1;
  min-width: 0;
}
.page-intro { display: block; height: auto; padding: 0; border-radius: 0; background: transparent; color: #0f172a; }
.back-link { display: inline-flex; align-items: center; justify-content: center; min-height: 46px; margin: 0 0 18px; padding: 0 16px; border: 1px solid #d5dfeb; border-radius: 16px; background: #fff; color: #24466e; font-size: 16px; font-weight: 600; cursor: pointer; box-shadow: 0 2px 5px #253b6408; }
.back-link:hover { color: #3730a3; background: #f5f7ff; border-color: #b8c5df; }
.back-link:focus-visible { outline: 2px solid #6366f1; outline-offset: 3px; }
.page-intro h1 { margin: 0 0 6px; font-size: 20px; font-weight: 600; line-height: 1.4; letter-spacing: .025em; color: #1e293b; }
.page-intro p { margin: 0; color: #64748b; font-size: 12px; line-height: 1.6; letter-spacing: 0; }
.orders-panel { margin-top: 24px; border-radius: 23px; }
.panel-heading { padding: 26px 30px 20px; }
.panel-heading h2 { margin: 0 0 6px; font-size: 18px; letter-spacing: 0; }
.panel-heading p, .count-badge span { color: #64748b; }
.count-badge { color: #4f46e5; font-size: 22px; }
.role-tabs { gap: 28px; padding: 0 30px; }
.role-tabs button { color: #64748b; }
.role-tabs button.active { color: #4f46e5; }
.role-tabs button.active:after { background: #4f46e5; }
.list-area { min-height: 260px; padding: 20px 24px 24px; }
.create-trigger { border-radius: 12px; background: linear-gradient(100deg, #4f46e5, #2563eb); }
.create-trigger:hover { background: #4338ca; }
:deep(.order-card) { border-color: #e3e8f1; border-radius: 15px; }
:deep(.order-card:hover) { border-color: #c7d2fe; box-shadow: 0 6px 18px #253b640a; }
:deep(.order-card-top) { padding: 12px 18px; border-color: #edf0f5; }
:deep(.order-card-body) { gap: 14px; padding: 14px 18px; }
:deep(.order-card-bottom) { min-height: 54px; padding: 10px 18px; border-color: #edf0f5; }
:deep(.order-id), :deep(.counterparty), :deep(.counterparty span), :deep(.item-caption), :deep(.order-meta), :deep(.meta-icon) { color: #64748b; }
:deep(.counterparty a) { color: #4338ca; font-weight: 600; overflow-wrap: anywhere; }
:deep(.counterparty a:hover) { text-decoration: underline; }
:deep(.order-id-dot) { background: #a5b4fc; }
:deep(.item-title-row h3), :deep(.order-meta strong) { color: #334155; }
:deep(.order-cover) { background: #f1f5f9; color: #94a3b8; }
:deep(.action-btn) { border-color: #dce2ec; border-radius: 10px; color: #475569; font-size: 12px; cursor: pointer; }
:deep(.action-btn:hover:not(:disabled)) { background: #f1f5ff; border-color: #bec9ef; }
:deep(.action-btn.primary) { background: #eef2ff; border-color: #e0e7ff; color: #4338ca; }
:deep(.closed-note) { color: #94a3b8; }
:deep(.confirm-chip) { color: #64748b; }
:deep(.confirm-chip i) { background: #f1f5f9; color: #94a3b8; }
:deep(.confirm-chip.checked), :deep(.own-confirmed) { color: #047857; }
:deep(.confirm-chip.checked i) { background: #dcfce7; color: #047857; }
:deep(.confirm-line) { background: #e2e8f0; }
.pagination-row { padding: 16px 30px; color: #64748b; }
.state-box { min-height: 250px; }
.state-icon.empty-icon { background: #eef2ff; color: #818cf8; }
.page-footnote { color: #64748b; }
@media (max-width: 760px) {
  .orders-page { padding: 24px 18px; }
  .panel-heading { padding: 22px 20px 18px; }
  .role-tabs { padding: 0 20px; }
  .list-area { padding: 16px; }
}
@media (max-width: 560px) {
  .orders-page { padding: 20px 18px 38px; }
  .page-intro { height: auto; padding: 0; border-radius: 0; }
  .page-intro h1 { margin: 0 0 6px; font-size: 20px; }
  .page-intro p { max-width: none; font-size: 12px; }
  .panel-heading { align-items: flex-start; padding: 20px 16px 16px; }
  .panel-heading h2 { font-size: 18px; }
  .role-tabs { padding: 0 16px; }
  .list-area { padding: 14px 12px; min-height: 250px; }
  :deep(.order-card-top), :deep(.order-card-bottom) { padding: 10px 12px; }
  :deep(.order-card-body) { padding: 12px; }
  :deep(.order-cover) { width: 66px; height: 66px; flex-basis: 66px; }
  :deep(.item-caption) { display: inline; }
  :deep(.order-id) { min-width: 0; flex-wrap: wrap; overflow-wrap: anywhere; }
  :deep(.order-actions) { max-width: 100%; }
  .pagination-row { padding: 14px 16px; }
}
</style>

<style scoped>
:global(.m04-operation-confirm.el-message-box) { width: min(420px, calc(100vw - 32px)); padding: 24px; border: 1px solid #e3e8f1; border-radius: 20px; box-shadow: 0 16px 48px #253b6426; }
:global(.m04-operation-confirm .el-message-box__header) { padding: 0 28px 14px 0; }
:global(.m04-operation-confirm .el-message-box__title) { font-size: 18px; font-weight: 600; color: #1e293b; }
:global(.m04-operation-confirm .el-message-box__headerbtn) { top: 0; right: 0; }
:global(.m04-operation-confirm .el-message-box__content) { padding: 0; color: #475569; font-size: 14px; line-height: 1.7; }
:global(.m04-operation-confirm .el-message-box__btns) { display: flex; justify-content: flex-end; gap: 10px; padding: 22px 0 0; }
:global(.m04-operation-confirm .el-button) { min-height: 38px; margin: 0; padding: 0 16px; border-radius: 10px; font-size: 13px; }
:global(.m04-operation-confirm .el-button:not(.m04-danger-confirm):not(.m04-theme-confirm)) { color: #475569; background: #fff; border-color: #dce2ec; }
:global(.m04-operation-confirm .el-button:not(.m04-danger-confirm):not(.m04-theme-confirm):hover) { color: #4338ca; background: #f1f5ff; border-color: #bec9ef; }
:global(.m04-operation-confirm .m04-theme-confirm) { background: #4f46e5; border-color: #4f46e5; color: #fff; }
:global(.m04-operation-confirm .m04-theme-confirm:hover) { background: #4338ca; border-color: #4338ca; }
:global(.m04-operation-confirm .m04-danger-confirm) { background: #b42336; border-color: #b42336; color: #fff; }
:global(.m04-operation-confirm .m04-danger-confirm:hover) { background: #951c2e; border-color: #951c2e; }
</style>
