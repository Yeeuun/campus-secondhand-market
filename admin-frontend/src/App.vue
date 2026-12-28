<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { adminApi, adminApiMode, adminUserHttpMode } from './api/adminApi.js'
import { httpAdminApi } from './api/httpAdminApi.js'
import AdminDetailDialog from './components/AdminDetailDialog.vue'
import ModerationDetailDialog from './components/ModerationDetailDialog.vue'

const navItems = [
  { id: 'overview', label: '工作台', icon: '◫' },
  { id: 'products', label: '商品审核', icon: '▧' },
  { id: 'reports', label: '举报处置', icon: '⚑' },
  ...(adminApi.listAiAudits ? [{ id: 'ai-audits', label: 'AI 审核队列', icon: '◇' }] : []),
  ...(adminApi.moderateContent ? [{ id: 'content-governance', label: '内容治理', icon: '⚐' }] : []),
  { id: 'categories', label: '分类管理', icon: '▦' },
  { id: 'users', label: '用户治理', icon: '♙' },
  { id: 'logs', label: '审计日志', icon: '≡' },
]
const page = ref('overview')
const busy = ref(false)
const toast = ref('')
const summary = ref({ pendingProducts: 0, pendingReports: 0, activeCategories: 0, restrictedUsers: 0 })
const products = ref([])
const reports = ref([])
const aiAudits = ref([])
const riskLabels = { high: '高风险', medium: '中风险', low: '低风险' }
const aiTargetLabels = { item: '商品', report: '举报', conversation: '对话' }
const aiSuggestions = { approve_item: '建议通过', manual_review: '待人工复核', review_report: '核查举报', review_conversation: '核查对话预警' }
const conversationReview = reactive({ id: null, decision: 'confirmed', reason: '' })
const aiAuditError = ref('')
const aiAuditErrorCode = ref('')
const aiAuditUpdatedAt = ref('')
const aiAuditLoading = ref(false)
let aiAuditRequest
const categories = ref([])
const users = ref([])
const usersError = ref('')
const usersLoading = ref(false)
const auditPage = ref({ items: [], page: 1, size: 20, total: 0 })
const recentLogs = ref([])
const loadingLogs = ref(false)
const access = ref(adminApiMode === 'mock' ? 'ready' : 'loading')
const loginUrl = import.meta.env.VITE_ADMIN_LOGIN_URL || (import.meta.env.DEV
  ? new URL('/login', `${window.location.protocol}//${window.location.hostname}:5173`).href
  : '/login')
const filters = reactive({ products: 'all', reports: 'all', users: '', logs: '' })
const moderation = reactive({ kind: 'review', id: '',
  status: 'all', keyword: '', page: 1, size: 20, total: 0, items: [], listLoading: false, listError: '' })
let moderationRequestId = 0
const dialog = reactive({ open: false, kind: '', row: null })
const detailDialog = ref(null)
const moderationDetail = ref(null)

function reviewFromDetail(kind, row, decision) {
  detailDialog.value = null
  openDialog(kind, row, decision)
}

function detailError(error) {
  detailDialog.value = null
  moderationDetail.value = null
  if (error.status === 403) access.value = 'forbidden'
  else handleError(error)
}
const form = reactive({ name: '', parentId: null, sort: 10, enabled: true, decision: '', action: '', reason: '' })

const pageTitle = computed(() => navItems.find((item) => item.id === page.value)?.label ?? '工作台')
const filteredProducts = computed(() => products.value.filter((x) => filters.products === 'all' || x.auditStatus === filters.products))
const filteredReports = computed(() => reports.value.filter((x) => filters.reports === 'all' || x.status === filters.reports))
// 用户搜索：支持昵称、邮箱、用户 ID（可写成 #1004），忽略大小写与首尾空格
const userQuery = computed(() => filters.users.trim().replace(/^#+/, '').toLowerCase())
const filteredUsers = computed(() => {
  const keyword = userQuery.value
  if (!keyword) return users.value
  return users.value.filter((x) => [x.name, x.nickname, x.email, x.id].some((field) => String(field ?? '').toLowerCase().includes(keyword)))
})
const auditPageCount = computed(() => Math.max(1, Math.ceil(auditPage.value.total / auditPage.value.size)))
const filteredLogs = computed(() => auditPage.value.items.filter((x) => `${x.actor} ${x.action} ${x.target} ${x.reason}`.toLowerCase().includes(filters.logs.toLowerCase())))
const destructiveConfirm = computed(() => (
  (dialog.kind === 'product' && form.decision === 'remove')
  || (dialog.kind === 'report' && form.decision === 'uphold')
  || (dialog.kind === 'user' && form.decision === 'ban')
))

function notify(message) {
  toast.value = message
  window.setTimeout(() => { if (toast.value === message) toast.value = '' }, 2800)
}
function statusLabel(status) {
  return ({ pending: '待处理', upheld: '已成立', rejected: '已驳回', active: '正常', banned: '已封禁', muted: '已禁言', on_sale: '在售', sold: '已售', off_shelf: '已下架', approved: '已通过', rejectedAudit: '已驳回', pendingAudit: '待审核' })[status] || status
}
function actionLabel(action) {
  return ({ REVIEW_HIDDEN: '隐藏违规评价', WANTED_POST_FORCE_CLOSED: '强制关闭求购', CATEGORY_CREATED: '新增分类', CATEGORY_UPDATED: '修改分类', CATEGORY_ENABLED: '启用分类', CATEGORY_DISABLED: '停用分类', ORDER_CANCELLED: '管理员取消订单', USER_BANNED: '封禁用户', USER_BAN_SUPPLEMENTED: '补充封禁处置', USER_UNBANNED: '解除封禁' })[action] || action
}
function openDialog(kind, row = null, decision = '') {
  dialog.open = true
  dialog.kind = kind
  dialog.row = row
  form.name = row?.name ?? ''
  form.parentId = row?.parentId ?? null
  form.sort = row?.sort ?? (categories.value.length + 1) * 10
  form.enabled = row?.enabled ?? true
  form.decision = decision
  form.action = row?.targetType === 'item' ? '违规下架商品' : row?.targetType === 'user' ? '封禁用户' : '取消违规订单'
  form.reason = ''
}
function closeDialog() { dialog.open = false }
// 用户列表单独加载：接口失败时只在用户治理页提示，不再让整页数据一起变空、也不吞掉错误
async function loadUsers() {
  usersLoading.value = true
  usersError.value = ''
  try {
    users.value = await adminApi.listUsers()
  } catch (error) {
    users.value = []
    usersError.value = error.message || '用户列表加载失败'
    if (error.status === 401 || error.status === 403) handleError(error)
  } finally {
    usersLoading.value = false
  }
}
async function loadAll() {
  if (adminApiMode !== 'mock') {
    const identity = await httpAdminApi.getCurrentIdentity()
    if (identity?.role !== 'admin' || identity?.status !== 'active') {
      access.value = 'forbidden'
      return
    }
  }
  access.value = 'ready'
  loadUsers()
  const [s, p, r, c] = await Promise.all([adminApi.getSummary(), adminApi.listProducts(), adminApi.listReports(), adminApi.listCategories(), loadAuditPage(1), page.value === 'ai-audits' && loadAiAudits()])
  summary.value = s; products.value = p; reports.value = r; categories.value = c
}
function loadAiAudits() {
  if (aiAuditRequest) return aiAuditRequest
  aiAuditLoading.value = true
  aiAuditRequest = fetchAiAudits().finally(() => {
    aiAuditLoading.value = false
    aiAuditRequest = null
  })
  return aiAuditRequest
}
async function fetchAiAudits() {
  try {
    aiAudits.value = await adminApi.listAiAudits()
    aiAuditError.value = ''
    aiAuditErrorCode.value = ''
    aiAuditUpdatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } catch (error) {
    if (error.status === 401 || error.status === 403) {
      closeDialog()
      access.value = error.status === 401 ? 'login' : 'forbidden'
      return
    }
    aiAuditErrorCode.value = error.code ?? ''
    aiAuditError.value = error.code === 'AI_AUDIT_SCHEMA_MISSING' ? error.message
      : '请确认后台已连接到运行 M10 的后端，再重试。'
  }
}
watch([page, access], ([currentPage, currentAccess], _, onCleanup) => {
  if (currentPage !== 'ai-audits' || currentAccess !== 'ready') return
  loadAiAudits()
  const timer = window.setInterval(() => {
    if (!document.hidden && !busy.value && aiAuditErrorCode.value !== 'AI_AUDIT_SCHEMA_MISSING') loadAiAudits()
  }, 3000)
  onCleanup(() => window.clearInterval(timer))
})
async function loadModerationPage(nextPage = 1) {
  const requestId = ++moderationRequestId
  moderation.listLoading = true
  moderation.listError = ''
  try {
    const result = await adminApi.listModeration(moderation.kind, {
      page: nextPage, size: moderation.size, status: moderation.status, keyword: moderation.keyword.trim(),
    })
    if (requestId !== moderationRequestId) return
    moderation.items = result.items
    moderation.total = result.total
    moderation.page = nextPage
  } catch (error) {
    if (requestId === moderationRequestId) moderation.listError = error.message || '列表加载失败'
  } finally {
    if (requestId === moderationRequestId) moderation.listLoading = false
  }
}
watch([page, () => moderation.kind, () => moderation.status], ([currentPage]) => {
  if (currentPage === 'content-governance' && access.value === 'ready') {
    moderationDetail.value = null
    moderation.items = []
    moderation.total = 0
    loadModerationPage()
  }
})
function lookupModerationTarget() {
  const id = moderation.id.trim()
  if (!/^[1-9][0-9]{0,18}$/.test(id)) return notify('请输入有效的 ID。')
  moderationDetail.value = { kind: moderation.kind, row: { id } }
}
function selectModerationRow(row) {
  moderation.id = String(row.id)
  moderationDetail.value = { kind: moderation.kind, row }
}
async function submitModeration(kind, id, reason) {
  if (!reason.trim()) return
  let result
  if (await run(async () => { result = await adminApi.moderateContent(kind, id, reason.trim()) })) {
    moderationDetail.value = null
    await loadModerationPage(moderation.page)
    notify(kind === 'review' ? `评价已隐藏，当前信誉分 ${result.score}。` : '求购帖已强制关闭。')
  }
}
async function submitConversationReview() {
  const reason = conversationReview.reason.trim()
  if (!reason) return notify('请填写对话复核理由。')
  if (await run(() => adminApi.reviewConversationAudit(conversationReview.id, conversationReview.decision, reason))) {
    conversationReview.id = null
    notify('对话复核完成，审计日志已记录。')
  }
}
async function loadAuditPage(page) {
  if (loadingLogs.value) return
  loadingLogs.value = true
  try {
    auditPage.value = await adminApi.listAuditLogs({ page, size: auditPage.value.size })
    if (page === 1) recentLogs.value = auditPage.value.items.slice(0, 3)
  } finally {
    loadingLogs.value = false
  }
}
function handleError(error) {
  if (error.status === 401) {
    closeDialog()
    access.value = 'login'
  } else if (error.status === 403 && access.value === 'loading') {
    access.value = 'forbidden'
  } else if (access.value === 'loading') {
    access.value = 'error'
  } else {
    notify(error.message || '操作失败，请稍后重试。')
  }
}
function refresh() {
  if (access.value === 'error') access.value = 'loading'
  return loadAll().catch(handleError)
}
async function run(action) {
  if (busy.value) return false
  busy.value = true
  try {
    await action()
    if (page.value === 'ai-audits' && aiAuditRequest) await aiAuditRequest
    await loadAll()
    closeDialog()
    return true
  }
  catch (error) { handleError(error); return false }
  finally { busy.value = false }
}
async function saveCategory() {
  if (!form.name.trim()) return notify('请填写分类名称。')
  if (!form.reason.trim()) return notify('请填写本次分类操作的理由。')
  const succeeded = await run(() => adminApi.saveCategory({
    id: dialog.row?.id,
    name: form.name.trim(),
    parentId: form.parentId,
    sort: Number(form.sort),
    enabled: form.enabled,
    reason: form.reason.trim(),
  }))
  if (succeeded) notify('分类已保存，审计日志已记录。')
}
async function submitProductReview() {
  if (form.decision === 'remove' && !form.reason.trim()) return notify('强制下架请填写处置理由。')
  const title = form.decision === 'approve' ? '审核通过' : '违规强制下架'
  const succeeded = await run(() => adminApi.reviewProduct(dialog.row.id, form.decision, form.reason.trim() || '审核通过'))
  if (succeeded) notify(`${title}完成，审计日志已记录。`)
}
async function submitReportDecision() {
  if (!form.reason.trim()) return notify('请填写处置理由。')
  if (form.decision === 'uphold' && !form.action) return notify('请选择处置动作。')
  const succeeded = await run(() => adminApi.resolveReport(dialog.row.id, form.decision, form.action, form.reason.trim()))
  if (succeeded) notify('举报处置完成，审计日志已记录。')
}
async function submitUserStatus() {
  if (!form.reason.trim()) return notify('请填写操作理由。')
  const status = form.decision === 'ban' ? 'banned' : 'active'
  const succeeded = await run(() => adminApi.setUserStatus(dialog.row.id, status, form.reason.trim()))
  if (succeeded) notify(status === 'banned' ? '已封禁该用户。' : '已解除用户封禁。')
}
async function quickCategoryEnabled(row) {
  openDialog('category', row)
  form.enabled = !row.enabled
}
onMounted(refresh)
</script>

<template>
  <main v-if="access !== 'ready'" class="empty-state">
    <p v-if="access === 'loading'" role="status">正在检查登录状态…</p>
    <template v-else-if="access === 'login'">
      <p>请使用管理员账号登录。</p>
      <a :href="loginUrl" class="button button-primary">前往登录</a>
    </template>
    <p v-else-if="access === 'forbidden'">当前账号没有管理员权限。</p>
    <template v-else>
      <p>无法检查登录状态，请稍后重试。</p>
      <button class="button button-quiet" @click="refresh">重试</button>
    </template>
  </main>
  <div v-else class="app-shell">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-mark">集</div>
        <div><strong>校园集市</strong><span>管理控制台</span></div>
      </div>
      <div class="side-caption">平台管理</div>
      <nav class="side-nav" aria-label="后台导航">
        <button v-for="item in navItems" :key="item.id" class="nav-item" :class="{ active: page === item.id }" @click="page = item.id">
          <span class="nav-icon">{{ item.icon }}</span><span>{{ item.label }}</span>
          <span v-if="item.id === 'reports' && summary.pendingReports" class="nav-count">{{ summary.pendingReports }}</span>
        </button>
      </nav>
      <div class="sidebar-bottom">
        <div class="admin-card"><div class="avatar">管</div><div><strong>平台管理员</strong><span>管理员账号</span></div><span class="online-dot"></span></div>
        <div class="sidebar-note">平台内容治理</div>
      </div>
    </aside>

    <main class="main-area">
      <header class="topbar">
        <div><div class="breadcrumb">管理后台 <span>/</span> {{ pageTitle }}</div><h1>{{ pageTitle }}</h1></div>
        <div class="top-actions"><button class="icon-button" title="刷新数据" aria-label="刷新数据" :disabled="loadingLogs" @click="refresh">↻</button><div class="top-avatar">管</div></div>
      </header>

      <div class="content-area">
        <section v-if="page === 'overview'" class="page-content">
          <div class="welcome-panel"><div><div class="eyebrow">CAMPUS MARKET · SPRINT 1</div><h2>你好，管理员</h2><p>从这里处理商品审核、用户举报与平台分类。</p></div><div class="welcome-graphic"><span>盾</span><i></i><b></b></div></div>
          <div class="stat-grid">
            <button class="stat-card" @click="page = 'products'"><span class="stat-icon purple">▧</span><span class="stat-label">待审核商品</span><strong>{{ summary.pendingProducts }}</strong><small>查看审核队列 <b>→</b></small></button>
            <button class="stat-card" @click="page = 'reports'"><span class="stat-icon coral">⚑</span><span class="stat-label">待处理举报</span><strong>{{ summary.pendingReports }}</strong><small>查看举报队列 <b>→</b></small></button>
            <button class="stat-card" @click="page = 'categories'"><span class="stat-icon teal">▦</span><span class="stat-label">启用中的分类</span><strong>{{ summary.activeCategories }}</strong><small>维护商品分类 <b>→</b></small></button>
            <button class="stat-card" @click="page = 'users'"><span class="stat-icon amber">♙</span><span class="stat-label">受限用户</span><strong>{{ summary.restrictedUsers }}</strong><small>查看用户治理 <b>→</b></small></button>
          </div>
          <div class="two-column">
            <section class="panel"><div class="panel-heading"><div><h3>待处理事项</h3><p>优先处理队列中的审核与举报</p></div><span class="soft-tag">需要关注</span></div>
              <button class="task-row" @click="page = 'products'"><span class="task-icon purple">▧</span><span><strong>商品审核</strong><small>{{ summary.pendingProducts }} 个商品等待审核</small></span><b>→</b></button>
              <button class="task-row" @click="page = 'reports'"><span class="task-icon coral">⚑</span><span><strong>举报处置</strong><small>{{ summary.pendingReports }} 条举报等待核实</small></span><b>→</b></button>
            </section>
            <section class="panel"><div class="panel-heading"><div><h3>最近操作</h3><p>最新的后台处置记录</p></div><button class="button button-quiet" @click="page = 'logs'">查看全部 →</button></div>
              <div v-for="log in recentLogs" :key="log.id" class="mini-log"><span class="log-dot"></span><div><strong>{{ actionLabel(log.action) }}</strong><small>{{ log.target }} · {{ log.time }}</small></div></div>
            </section>
          </div>
        </section>

        <section v-else-if="page === 'products'" class="page-content">
          <div class="page-intro"><div><h2>商品审核</h2><p>检查商品信息，审核通过或对违规商品执行强制下架。</p></div><span class="count-pill">{{ filteredProducts.length }} 条记录</span></div>
          <div class="panel table-panel"><div class="toolbar"><div class="segmented"><button v-for="f in [{id:'all',label:'全部'},{id:'pending',label:'待审核'},{id:'approved',label:'已通过'},{id:'rejected',label:'已驳回'}]" :key="f.id" :class="{ selected: filters.products === f.id }" @click="filters.products = f.id">{{ f.label }}</button></div><span class="toolbar-hint">更新当前最新审核状态</span></div>
            <div class="table-wrap"><table><thead><tr><th>商品信息</th><th>发布者</th><th>价格</th><th>商品状态</th><th>审核状态</th><th>发布时间</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in filteredProducts" :key="row.id"><td><div class="product-cell"><div class="product-thumb"><img v-if="row.coverUrl" :src="row.coverUrl" :alt="`${row.title}封面`" /><span v-else>物</span></div><div><button class="detail-link" @click="detailDialog = { kind: 'product', row }">{{ row.title }}</button><small>{{ categories.find((category) => category.id === row.categoryId)?.name || row.category }} · {{ row.detail }}</small></div></div></td><td>{{ row.seller }}</td><td class="price">¥{{ row.price.toFixed(2) }}</td><td><span class="status" :class="`status-${row.status}`">{{ statusLabel(row.status) }}</span></td><td><span class="status" :class="`status-${row.auditStatus}`">{{ row.auditStatus === 'pending' ? '待审核' : statusLabel(row.auditStatus) }}</span></td><td class="table-time">{{ row.createdAt }}</td><td class="align-right"><div v-if="row.auditStatus === 'pending' || (row.auditStatus === 'approved' && row.status === 'on_sale')" class="row-actions"><button v-if="row.auditStatus === 'pending'" class="button button-quiet" @click="openDialog('product', row, 'approve')">通过</button><button class="button button-danger-light" @click="openDialog('product', row, 'remove')">强制下架</button></div><span v-else class="muted">已处理</span></td></tr>
              <tr v-if="!filteredProducts.length"><td colspan="7"><div class="empty-state">没有符合条件的商品</div></td></tr>
            </tbody></table></div>
          </div>
        </section>

        <section v-else-if="page === 'reports'" class="page-content">
          <div class="page-intro"><div><h2>举报处置</h2><p>核实举报信息，查看关联对象，并记录处置结果。</p></div><span class="count-pill">{{ filteredReports.length }} 条记录</span></div>
          <div class="panel table-panel"><div class="toolbar"><div class="segmented"><button v-for="f in [{id:'all',label:'全部'},{id:'pending',label:'待处理'},{id:'upheld',label:'已成立'},{id:'rejected',label:'已驳回'}]" :key="f.id" :class="{ selected: filters.reports === f.id }" @click="filters.reports = f.id">{{ f.label }}</button></div><span class="toolbar-hint">处置后进入审核日志</span></div>
            <div class="table-wrap"><table><thead><tr><th>举报对象</th><th>举报人</th><th>原因与说明</th><th>关联订单</th><th>提交时间</th><th>状态</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in filteredReports" :key="row.id"><td><div class="target-cell"><button class="detail-link" @click="detailDialog = { kind: 'report', row }">{{ row.target }}</button><small>举报单 #{{ row.id }} · {{ row.targetType }}</small></div></td><td>{{ row.reporter }}</td><td><div class="reason-cell"><span class="reason-tag">{{ row.reason }}</span><small>{{ row.description }}</small></div></td><td>{{ row.linkedOrderId ? `#${row.linkedOrderId}` : '—' }}</td><td class="table-time">{{ row.createdAt }}</td><td><span class="status" :class="`status-${row.status}`">{{ statusLabel(row.status) }}</span></td><td class="align-right"><div v-if="row.status === 'pending'" class="row-actions"><button class="button button-quiet" @click="openDialog('report', row, 'reject')">驳回</button><button class="button button-danger-light" @click="openDialog('report', row, 'uphold')">成立并处置</button></div><button v-else class="button button-quiet" @click="detailDialog = { kind: 'report', row, focus: 'resolution' }">处理详情</button></td></tr>
              <tr v-if="!filteredReports.length"><td colspan="7"><div class="empty-state">没有符合条件的举报</div></td></tr>
            </tbody></table></div>
          </div>
        </section>

        <section v-else-if="page === 'ai-audits'" class="page-content ai-queue">
          <div class="page-intro">
            <div>
              <h2>审核记录 <span v-if="aiAuditUpdatedAt" class="count-pill">{{ aiAudits.length }} 条</span></h2>
              <p v-if="aiAuditError">{{ aiAuditUpdatedAt ? '当前显示上次加载的记录' : '等待队列连接' }}</p>
              <p v-else-if="aiAuditUpdatedAt"><i class="queue-live-dot" aria-hidden="true"></i>自动刷新 · 更新于 {{ aiAuditUpdatedAt }}</p>
              <p v-else>正在加载审核记录</p>
              <p class="form-hint">风险等级和处置建议仅供参考；查看详情后，由管理员按对象当前状态决定操作。</p>
            </div>
            <button v-if="!aiAuditError" type="button" class="button button-quiet" :disabled="aiAuditLoading || busy" @click="loadAiAudits">
              {{ aiAuditLoading ? '刷新中…' : '刷新队列' }}
            </button>
          </div>
          <div v-if="aiAuditError" class="ai-error" role="alert">
            <div>
              <strong>{{ aiAuditErrorCode === 'AI_AUDIT_SCHEMA_MISSING' ? '审核队列尚未初始化' : '无法加载审核队列' }}</strong>
              <p>{{ aiAuditError }}</p>
            </div>
            <button type="button" class="button button-quiet" :disabled="aiAuditLoading" @click="loadAiAudits">
              {{ aiAuditLoading ? '正在连接…' : '重新连接' }}
            </button>
          </div>
          <div v-if="aiAudits.length" class="panel table-panel"><div class="table-wrap">
            <table>
              <thead><tr><th>审核对象</th><th>风险等级</th><th>命中风险点</th><th>核查摘要</th><th>处置建议</th><th>提交时间</th><th class="align-right">操作</th></tr></thead>
              <tbody>
                <tr v-for="row in aiAudits" :key="row.id" :class="`ai-target-${row.targetType}`">
                  <td class="ai-target">{{ aiTargetLabels[row.targetType] }} #{{ row.targetId }}</td>
                  <td><span class="status" :class="'ai-status-' + (row.riskLevel || row.status)">{{ row.status === 'pending' ? '预审中' : row.status === 'degraded' ? '待人工复核' : riskLabels[row.riskLevel] }}</span></td>
                  <td>{{ row.riskPoints || '—' }}</td>
                  <td class="ai-summary">{{ row.summary || '—' }}</td>
                  <td>{{ aiSuggestions[row.suggestion] || '—' }}</td>
                  <td class="table-time">{{ row.createdAt.replace('T', ' ').slice(0, 19) }}</td>
                  <td class="ai-queue-action align-right">
                    <button v-if="row.targetType === 'item' || row.targetType === 'report'" class="button button-quiet" @click="detailDialog = { kind: row.targetType === 'item' ? 'product' : 'report', row: { id: row.targetId } }">查看详情</button>
                    <template v-else-if="row.targetType === 'conversation'">
                      <span v-if="row.reviewDecision"><span class="status" :class="row.reviewDecision === 'confirmed' ? 'status-rejected' : 'status-approved'">{{ row.reviewDecision === 'confirmed' ? '已确认风险' : '已排除风险' }}</span><template v-if="row.reviewedBy"> <span class="muted">管理员 #{{ row.reviewedBy }}</span></template></span>
                      <button v-else-if="row.status !== 'pending'" class="button button-quiet" @click="Object.assign(conversationReview, { id: row.id, decision: 'confirmed', reason: '' })">复核预警</button>
                    </template>
                    <span v-else class="muted">无待处理操作</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div></div>
          <div v-else-if="!aiAuditError" class="panel empty-state">
            <strong>{{ aiAuditUpdatedAt ? '暂无审核记录' : '正在读取审核队列…' }}</strong>
            <p v-if="aiAuditUpdatedAt">提交预审后，结果会自动显示在这里。</p>
          </div>
          <form v-if="conversationReview.id" class="panel ai-review-form" @submit.prevent="submitConversationReview">
            <h3>复核对话预警</h3>
            <label class="field-label">复核结论<select v-model="conversationReview.decision"><option value="confirmed">确认风险</option><option value="dismissed">排除风险</option></select></label>
            <label class="field-label">复核理由<textarea v-model="conversationReview.reason" required maxlength="200" rows="2"></textarea></label>
            <div class="ai-review-actions">
              <button type="button" class="button button-quiet" @click="conversationReview.id = null">取消</button>
              <button class="button button-quiet" :disabled="busy">提交复核</button>
            </div>
          </form>
        </section>

        <section v-else-if="page === 'content-governance'" class="page-content">
          <div class="page-intro"><div><h2>内容治理</h2><p>巡查评价与求购帖，核查后填写处置理由。</p></div></div>
          <div class="panel table-panel">
            <div class="toolbar moderation-toolbar">
              <div class="segmented" role="tablist" aria-label="内容类型">
                <button type="button" role="tab" :aria-selected="moderation.kind === 'review'" :class="{ selected: moderation.kind === 'review' }" @click="moderation.kind = 'review'; moderation.status = 'all'">评价治理</button>
                <button type="button" role="tab" :aria-selected="moderation.kind === 'wanted_post'" :class="{ selected: moderation.kind === 'wanted_post' }" @click="moderation.kind = 'wanted_post'; moderation.status = 'all'">求购帖治理</button>
              </div>
              <form class="id-lookup" @submit.prevent="lookupModerationTarget">
                <label for="moderation-id">搜索 ID</label>
                <input id="moderation-id" v-model="moderation.id" :disabled="busy" inputmode="numeric" placeholder="输入 ID" maxlength="19" />
                <button class="button button-quiet" :disabled="busy">按 ID 查询</button>
              </form>
            </div>
            <form class="toolbar moderation-filters" @submit.prevent="loadModerationPage()">
              <input v-model="moderation.keyword" maxlength="100" :placeholder="moderation.kind === 'review' ? '搜索评价正文' : '搜索标题或描述'" aria-label="搜索内容" />
              <select v-model="moderation.status" aria-label="筛选状态"><option value="all">全部状态</option><template v-if="moderation.kind === 'review'"><option value="visible">可见</option><option value="hidden">已隐藏</option></template><template v-else><option value="open">开放中</option><option value="closed">已关闭</option><option value="off_shelf">已强制关闭</option></template></select>
              <button class="button button-quiet" :disabled="moderation.listLoading">搜索</button>
            </form>
            <p v-if="moderation.listError" class="moderation-error" role="alert">{{ moderation.listError }} <button class="button button-quiet" @click="loadModerationPage(moderation.page)">重试</button></p>
            <div class="table-wrap"><table><thead><tr><th>ID</th><th>{{ moderation.kind === 'review' ? '评价 / 订单' : '求购帖' }}</th><th>内容</th><th>状态</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in moderation.items" :key="row.id"><td>#{{ row.id }}</td><td>{{ moderation.kind === 'review' ? `订单 #${row.orderId} · ${row.level}` : row.title }}</td><td>{{ row.content || row.description || '—' }}</td><td><span class="status" :class="moderation.kind === 'review' ? (row.hidden ? 'status-disabled' : 'status-active') : ({ open: 'status-active', closed: 'status-muted', off_shelf: 'status-rejected' })[row.status] || 'status-muted'">{{ moderation.kind === 'review' ? (row.hidden ? '已隐藏' : '可见') : ({ open: '开放中', closed: '已关闭', off_shelf: '已强制关闭' })[row.status] || row.status }}</span></td><td class="align-right"><button class="button button-quiet" @click="selectModerationRow(row)">查看详情</button></td></tr>
              <tr v-if="!moderation.items.length"><td colspan="5">{{ moderation.listLoading ? '加载中…' : '暂无记录' }}</td></tr>
            </tbody></table></div>
            <div class="toolbar moderation-pages"><span>共 {{ moderation.total }} 条 · 第 {{ moderation.page }} 页</span><button class="button button-quiet" :disabled="moderation.listLoading || moderation.page <= 1" @click="loadModerationPage(moderation.page - 1)">上一页</button><button class="button button-quiet" :disabled="moderation.listLoading || moderation.page * moderation.size >= moderation.total" @click="loadModerationPage(moderation.page + 1)">下一页</button></div>
          </div>
        </section>

        <section v-else-if="page === 'categories'" class="page-content">
          <div class="page-intro"><div><h2>分类管理</h2><p>维护商品和求购共用的两级分类；停用会保留历史关联，不物理删除。</p></div><button class="button button-primary" @click="openDialog('category')"><span>＋</span> 新增分类</button></div>
          <div class="panel table-panel"><div class="panel-heading inner-heading"><div><h3>商品与求购分类</h3><p>同级分类名称唯一；仅启用的叶子分类可用于新发布。</p></div><span class="count-pill count-with-number">共计 <b class="count-number">{{ categories.length }}</b> 个分类</span></div>
            <div class="table-wrap"><table><thead><tr><th>分类名称</th><th>父分类</th><th>层级</th><th>排序值</th><th>状态</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in categories.slice().sort((a,b) => (a.level ?? 1) - (b.level ?? 1) || a.sort-b.sort)" :key="row.id"><td><div class="category-name"><span class="category-icon">▦</span><strong>{{ row.name }}</strong></div></td><td>{{ categories.find((item) => item.id === row.parentId)?.name || '—' }}</td><td>{{ row.parentId == null ? '一级' : '二级' }}</td><td>{{ row.sort }}</td><td><span class="status" :class="row.enabled ? 'status-active' : 'status-disabled'">{{ row.enabled ? '启用中' : '已停用' }}</span></td><td class="align-right"><div class="row-actions"><button class="button button-quiet" @click="openDialog('category', row)">编辑</button><button class="button button-quiet" @click="quickCategoryEnabled(row)">{{ row.enabled ? '停用' : '启用' }}</button></div></td></tr>
              <tr v-if="!categories.length"><td colspan="6"><div class="empty-state">暂无分类，请先新增分类</div></td></tr>
            </tbody></table></div>
          </div>
        </section>

        <section v-else-if="page === 'users'" class="page-content">
          <div class="page-intro"><div><h2>用户治理</h2><p>查看用户并执行封禁或解封；可按昵称、邮箱或用户 ID（如 #1004）搜索。</p></div><span class="count-pill">{{ filteredUsers.length }} 位用户<span v-if="userQuery"> / 共 {{ users.length }} 位</span></span></div>
          <p v-if="usersError" class="inline-alert" role="alert">用户列表加载失败：{{ usersError }} <button class="button button-quiet" @click="loadUsers()">重试</button></p>
          <div class="panel table-panel"><div class="toolbar"><label class="search-box"><span>⌕</span><input v-model="filters.users" placeholder="搜索昵称、邮箱或用户 ID（#1004）" /><button v-if="filters.users" type="button" class="search-clear" aria-label="清空搜索" @click="filters.users = ''">×</button></label><span class="read-only-tag">{{ usersLoading ? '加载中…' : `共 ${users.length} 位` }}</span></div><div class="table-wrap"><table><thead><tr><th>用户</th><th>注册时间</th><th v-if="!adminUserHttpMode">举报记录</th><th>账号状态</th><th class="align-right">操作</th></tr></thead><tbody>
            <tr v-for="row in filteredUsers" :key="row.id"><td><div class="user-cell"><span class="user-avatar">{{ row.name.slice(0,1) }}</span><div><span class="user-name-line"><strong>{{ row.name }}</strong><span v-if="row.role === 'admin'" class="role-badge">管理员</span></span><small>{{ row.email }} · #{{ row.id }}</small></div></div></td><td class="table-time">{{ row.joinedAt }}</td><td v-if="!adminUserHttpMode">{{ row.reports }} 条</td><td><span class="status" :class="`status-${row.status}`">{{ statusLabel(row.status) }}</span></td><td class="align-right"><span v-if="row.role === 'admin'" class="muted action-placeholder" title="管理员账号不可封禁">不可封禁</span><button v-else-if="row.status === 'active'" class="button button-danger-light" @click="openDialog('user', row, 'ban')">封禁用户</button><button v-else-if="row.status === 'banned'" class="button button-quiet" @click="openDialog('user', row, 'unban')">解除封禁</button><span v-else class="muted action-placeholder">—</span></td></tr>
            <tr v-if="!filteredUsers.length"><td colspan="5"><div class="empty-state"><template v-if="usersError">用户列表没有加载成功，请按上面的提示重试。</template><template v-else-if="userQuery">没有匹配「{{ filters.users.trim() }}」的用户；当前共 {{ users.length }} 位，清空搜索可查看全部。</template><template v-else-if="usersLoading">正在加载用户…</template><template v-else>暂无用户</template></div></td></tr>
          </tbody></table></div></div>
        </section>

        <section v-else class="page-content">
          <div class="page-intro"><div><h2>审计日志</h2><p>查看后台处置记录。日志为只读列表，操作人、对象、理由和时间用于追溯。</p></div><span class="count-pill">共 {{ auditPage.total }} 条记录</span></div>
          <div class="panel table-panel"><div class="toolbar"><label class="search-box"><span>⌕</span><input v-model="filters.logs" placeholder="搜索本页的操作人、动作、对象或理由" /></label><span class="read-only-tag">只读</span></div><div class="table-wrap"><table><thead><tr><th>操作时间</th><th>操作人</th><th>操作动作</th><th>操作对象</th><th>处置理由</th></tr></thead><tbody>
            <tr v-for="row in filteredLogs" :key="row.id"><td class="table-time">{{ row.time?.replace('T', ' ') }}</td><td>{{ row.actor }}</td><td><span class="action-label">{{ actionLabel(row.action) }}</span></td><td>{{ row.target }}</td><td class="reason-text">{{ row.reason }}</td></tr>
            <tr v-if="!filteredLogs.length"><td colspan="5"><div class="empty-state">暂无审计记录</div></td></tr>
          </tbody></table></div>
            <nav class="toolbar" aria-label="审计日志分页">
              <button class="button button-quiet" :disabled="loadingLogs || auditPage.page <= 1" @click="loadAuditPage(auditPage.page - 1).catch(handleError)">上一页</button>
              <span role="status">第 {{ auditPage.page }} / {{ auditPageCount }} 页</span>
              <button class="button button-quiet" :disabled="loadingLogs || auditPage.page >= auditPageCount" @click="loadAuditPage(auditPage.page + 1).catch(handleError)">下一页</button>
            </nav>
          </div>
        </section>
      </div>
    </main>

    <div v-if="toast" class="toast-message" role="status">{{ toast }}</div>

    <AdminDetailDialog v-if="detailDialog" :kind="detailDialog.kind" :row="detailDialog.row" :focus="detailDialog.focus" @close="detailDialog = null" @review="reviewFromDetail" @error="detailError" />

    <ModerationDetailDialog v-if="moderationDetail" :kind="moderationDetail.kind" :row="moderationDetail.row" @close="moderationDetail = null" @moderate="submitModeration" @error="detailError" />

    <div v-if="dialog.open" class="modal-backdrop" @click.self="closeDialog">
      <section class="modal-card" role="dialog" aria-modal="true">
        <div class="modal-heading"><div><span class="modal-eyebrow">{{ dialog.kind === 'category' ? '分类管理' : dialog.kind === 'product' ? '商品审核' : dialog.kind === 'report' ? '举报处置' : '用户治理' }}</span><h3>{{ dialog.kind === 'category' ? (dialog.row ? '编辑分类' : '新增分类') : dialog.kind === 'product' ? (form.decision === 'approve' ? '确认审核通过' : '强制下架商品') : dialog.kind === 'report' ? (form.decision === 'reject' ? '驳回举报' : '举报成立并处置') : (form.decision === 'ban' ? '封禁用户' : '解除用户封禁') }}</h3></div><button class="modal-close" @click="closeDialog">×</button></div>
        <template v-if="dialog.kind === 'category'"><label class="field-label">分类名称<input v-model="form.name" maxlength="40" placeholder="例如：教材书籍" /></label><div class="form-grid"><label class="field-label">父分类<select v-model="form.parentId"><option :value="null">一级分类</option><option v-for="parent in categories.filter((item) => item.parentId == null && item.id !== dialog.row?.id)" :key="parent.id" :value="parent.id">{{ parent.name }}</option></select></label><label class="field-label">排序值<input v-model.number="form.sort" type="number" min="0" /></label><label class="field-label">分类状态<select v-model="form.enabled"><option :value="true">启用</option><option :value="false">停用</option></select></label></div><label class="field-label">操作理由 <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="说明新增、修改或启停分类的理由，记录会进入审计日志"></textarea></label><p class="form-hint">最多两级；禁止创建交友、约会类目。停用只影响后续选择，不删除已关联数据。</p></template>
        <template v-else-if="dialog.kind === 'product'"><div class="decision-context"><strong>{{ dialog.row?.title }}</strong><span>商品 #{{ dialog.row?.id }} · {{ dialog.row?.seller }}</span></div><label v-if="form.decision === 'remove'" class="field-label">处置理由 <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="说明违规原因，便于发布者查看与后续追溯"></textarea></label><p v-else class="form-hint">更新当前最新审核状态；不会改变商品当前的在售、已售或下架状态。</p></template>
        <template v-else-if="dialog.kind === 'report'"><div class="decision-context"><strong>{{ dialog.row?.target }}</strong><span>举报人：{{ dialog.row?.reporter }} · 原因：{{ dialog.row?.reason }}</span><p>{{ dialog.row?.description }}</p></div><label v-if="form.decision === 'uphold'" class="field-label">处置动作<select v-model="form.action"><option v-if="dialog.row?.targetType === 'item'" value="违规下架商品">违规下架商品</option><option v-if="dialog.row?.targetType === 'user'" value="封禁用户">封禁用户</option><option v-if="dialog.row?.targetType === 'order' || dialog.row?.linkedOrderId" value="取消违规订单">取消违规订单</option></select></label><label class="field-label">{{ form.decision === 'reject' ? '驳回理由' : '处置理由' }} <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="填写处理依据"></textarea></label><p class="form-hint">处置与举报状态、审计会在同一事务内提交。</p></template>
        <template v-else><div class="decision-context"><strong>{{ dialog.row?.name }}</strong><span>{{ dialog.row?.email }} · 用户 #{{ dialog.row?.id }}</span></div><label class="field-label">操作理由 <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="填写操作依据"></textarea></label><p class="form-hint">{{ form.decision === 'ban' ? '封禁会取消关联的未完成订单，并按规则处置商品和通知。' : '解封只恢复账号状态，不恢复已取消的订单或已下架商品。' }}</p></template>
        <div class="modal-actions"><button class="button button-quiet" :disabled="busy" @click="closeDialog">取消</button><button :class="destructiveConfirm ? 'button button-danger-light' : 'button button-primary'" :disabled="busy" @click="dialog.kind === 'category' ? saveCategory() : dialog.kind === 'product' ? submitProductReview() : dialog.kind === 'report' ? submitReportDecision() : submitUserStatus()">{{ busy ? '处理中…' : '确认提交' }}</button></div>
      </section>
    </div>
  </div>
</template>
