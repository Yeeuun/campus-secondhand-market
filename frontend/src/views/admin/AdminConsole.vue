<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { adminApi, adminApiMode } from '../../api/adminApi.js'
import { httpAdminApi } from '../../api/httpAdminApi.js'

const navItems = [
  { id: 'overview', label: '工作台', icon: '◫' },
  { id: 'products', label: '商品审核', icon: '▧' },
  { id: 'reports', label: '举报处置', icon: '⚑' },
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
const categories = ref([])
const users = ref([])
const logs = ref([])
const filters = reactive({ products: 'all', reports: 'all', users: '', logs: '' })
const dialog = reactive({ open: false, kind: '', row: null })
const form = reactive({ name: '', parentId: null, sort: 10, enabled: true, decision: '', action: '', reason: '' })

const pageTitle = computed(() => navItems.find((item) => item.id === page.value)?.label ?? '工作台')
const filteredProducts = computed(() => products.value.filter((x) => filters.products === 'all' || x.auditStatus === filters.products))
const filteredReports = computed(() => reports.value.filter((x) => filters.reports === 'all' || x.status === filters.reports))
const filteredUsers = computed(() => users.value.filter((x) => `${x.name} ${x.email} ${x.id}`.toLowerCase().includes(filters.users.toLowerCase())))
const filteredLogs = computed(() => logs.value.filter((x) => `${x.actor} ${x.action} ${x.target} ${x.reason}`.toLowerCase().includes(filters.logs.toLowerCase())))

function notify(message) {
  toast.value = message
  window.setTimeout(() => { if (toast.value === message) toast.value = '' }, 2800)
}
function statusLabel(status) {
  return ({ pending: '待处理', upheld: '已成立', rejected: '已驳回', active: '正常', banned: '已封禁', muted: '已禁言', on_sale: '在售', sold: '已售', off_shelf: '已下架', approved: '已通过', rejectedAudit: '已驳回', pendingAudit: '待审核' })[status] || status
}
function actionLabel(action) {
  return ({ CATEGORY_CREATED: '新增分类', CATEGORY_UPDATED: '修改分类', CATEGORY_ENABLED: '启用分类', CATEGORY_DISABLED: '停用分类', ORDER_CANCELLED: '管理员取消订单' })[action] || action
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
  form.action = row?.targetType === '商品' ? '违规下架商品' : row?.targetType === '用户' ? '封禁用户' : '取消违规订单'
  form.reason = ''
}
function closeDialog() { dialog.open = false }
async function loadAll() {
  if (adminApiMode !== 'mock') {
    const identity = await httpAdminApi.getCurrentIdentity()
    if (identity?.role !== 'admin' || identity?.status !== 'active') {
      throw new Error('当前账号没有管理员权限。')
    }
  }
  const [s, p, r, c, u, l] = await Promise.all([adminApi.getSummary(), adminApi.listProducts(), adminApi.listReports(), adminApi.listCategories(), adminApi.listUsers(), adminApi.listAuditLogs()])
  summary.value = s; products.value = p; reports.value = r; categories.value = c; users.value = u; logs.value = l
}
async function run(action) {
  if (busy.value) return false
  busy.value = true
  try { await action(); await loadAll(); closeDialog(); return true }
  catch (error) { notify(error?.message || '操作失败，请稍后重试。'); return false }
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
onMounted(() => loadAll().catch(() => notify('管理数据加载失败，请检查接口和登录状态。')))
</script>

<template>
  <div class="app-shell">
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
        <div class="sidebar-note">Sprint 1 · 人工治理</div>
      </div>
    </aside>

    <main class="main-area">
      <header class="topbar">
        <div><div class="breadcrumb">管理后台 <span>/</span> {{ pageTitle }}</div><h1>{{ pageTitle }}</h1></div>
        <div class="top-actions"><span class="mock-indicator"><i></i>{{ adminApiMode === 'mock' ? '模拟数据' : adminApiMode === 'category-http' ? '分类接口联调 · 其他模块演示数据' : '真实接口' }}</span><button class="icon-button" title="刷新数据" @click="loadAll">↻</button><div class="top-avatar">管</div></div>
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
            <section class="panel"><div class="panel-heading"><div><h3>最近操作</h3><p>最新的后台处置记录</p></div><button class="text-button" @click="page = 'logs'">查看全部 →</button></div>
              <div v-for="log in logs.slice(0, 3)" :key="log.id" class="mini-log"><span class="log-dot"></span><div><strong>{{ actionLabel(log.action) }}</strong><small>{{ log.target }} · {{ log.time }}</small></div></div>
            </section>
          </div>
          <div class="notice-strip"><span>i</span><p>所有后台处置均应填写理由并留下审计记录。{{ adminApiMode === 'mock' ? '当前页面使用模拟数据。' : adminApiMode === 'category-http' ? '分类与分类审计使用真实接口，其他模块仍使用演示数据。' : '当前页面使用真实接口。' }}</p></div>
        </section>

        <section v-else-if="page === 'products'" class="page-content">
          <div class="page-intro"><div><h2>商品审核</h2><p>检查商品信息，审核通过或对违规商品执行强制下架。</p></div><span class="count-pill">{{ filteredProducts.length }} 条记录</span></div>
          <div class="panel table-panel"><div class="toolbar"><div class="segmented"><button v-for="f in [{id:'all',label:'全部'},{id:'pending',label:'待审核'},{id:'approved',label:'已通过'},{id:'rejected',label:'已驳回'}]" :key="f.id" :class="{ selected: filters.products === f.id }" @click="filters.products = f.id">{{ f.label }}</button></div><span class="toolbar-hint">审核通过只更新审核状态</span></div>
            <div class="table-wrap"><table><thead><tr><th>商品信息</th><th>发布者</th><th>价格</th><th>商品状态</th><th>审核状态</th><th>发布时间</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in filteredProducts" :key="row.id"><td><div class="product-cell"><div class="product-thumb">物</div><div><strong>{{ row.title }}</strong><small>{{ categories.find((category) => category.id === row.categoryId)?.name || row.category }} · {{ row.detail }}</small></div></div></td><td>{{ row.seller }}</td><td class="price">¥{{ row.price.toFixed(2) }}</td><td><span class="status" :class="`status-${row.status}`">{{ statusLabel(row.status) }}</span></td><td><span class="status" :class="`status-${row.auditStatus}`">{{ row.auditStatus === 'pending' ? '待审核' : statusLabel(row.auditStatus) }}</span></td><td class="muted">{{ row.createdAt }}</td><td class="align-right"><div v-if="row.auditStatus === 'pending'" class="row-actions"><button class="button button-quiet" @click="openDialog('product', row, 'approve')">通过</button><button class="button button-danger-light" @click="openDialog('product', row, 'remove')">强制下架</button></div><span v-else class="muted">已处理</span></td></tr>
              <tr v-if="!filteredProducts.length"><td colspan="7"><div class="empty-state">没有符合条件的商品</div></td></tr>
            </tbody></table></div>
          </div>
        </section>

        <section v-else-if="page === 'reports'" class="page-content">
          <div class="page-intro"><div><h2>举报处置</h2><p>核实举报信息，查看关联对象，并记录处置结果。</p></div><span class="count-pill">{{ filteredReports.length }} 条记录</span></div>
          <div class="panel table-panel"><div class="toolbar"><div class="segmented"><button v-for="f in [{id:'all',label:'全部'},{id:'pending',label:'待处理'},{id:'upheld',label:'已成立'},{id:'rejected',label:'已驳回'}]" :key="f.id" :class="{ selected: filters.reports === f.id }" @click="filters.reports = f.id">{{ f.label }}</button></div><span class="toolbar-hint">处置会写入审计日志</span></div>
            <div class="table-wrap"><table><thead><tr><th>举报对象</th><th>举报人</th><th>原因与说明</th><th>关联订单</th><th>提交时间</th><th>状态</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in filteredReports" :key="row.id"><td><div class="target-cell"><strong>{{ row.target }}</strong><small>举报单 #{{ row.id }} · {{ row.targetType }}</small></div></td><td>{{ row.reporter }}</td><td><div class="reason-cell"><span class="reason-tag">{{ row.reason }}</span><small>{{ row.description }}</small></div></td><td>{{ row.linkedOrderId ? `#${row.linkedOrderId}` : '—' }}</td><td class="muted">{{ row.createdAt }}</td><td><span class="status" :class="`status-${row.status}`">{{ statusLabel(row.status) }}</span></td><td class="align-right"><div v-if="row.status === 'pending'" class="row-actions"><button class="button button-quiet" @click="openDialog('report', row, 'reject')">驳回</button><button class="button button-primary" @click="openDialog('report', row, 'uphold')">成立并处置</button></div><span v-else class="muted">{{ row.resolution }}</span></td></tr>
              <tr v-if="!filteredReports.length"><td colspan="7"><div class="empty-state">没有符合条件的举报</div></td></tr>
            </tbody></table></div>
          </div>
        </section>

        <section v-else-if="page === 'categories'" class="page-content">
          <div class="page-intro"><div><h2>分类管理</h2><p>维护商品和求购共用的两级分类；停用会保留历史关联，不物理删除。</p></div><button class="button button-primary" @click="openDialog('category')"><span>＋</span> 新增分类</button></div>
          <div class="panel table-panel"><div class="panel-heading inner-heading"><div><h3>商品与求购分类</h3><p>同级分类名称唯一；仅启用的叶子分类可用于新发布。</p></div><span class="count-pill">{{ categories.length }} 个分类</span></div>
            <div class="table-wrap"><table><thead><tr><th>分类名称</th><th>父分类</th><th>层级</th><th>排序值</th><th>状态</th><th class="align-right">操作</th></tr></thead><tbody>
              <tr v-for="row in categories.slice().sort((a,b) => (a.level ?? 1) - (b.level ?? 1) || a.sort-b.sort)" :key="row.id"><td><div class="category-name"><span class="category-icon">▦</span><strong>{{ row.name }}</strong></div></td><td>{{ categories.find((item) => item.id === row.parentId)?.name || '—' }}</td><td>{{ row.parentId == null ? '一级' : '二级' }}</td><td>{{ row.sort }}</td><td><span class="status" :class="row.enabled ? 'status-active' : 'status-disabled'">{{ row.enabled ? '启用中' : '已停用' }}</span></td><td class="align-right"><div class="row-actions"><button class="text-button" @click="openDialog('category', row)">编辑</button><button class="text-button" @click="quickCategoryEnabled(row)">{{ row.enabled ? '停用' : '启用' }}</button></div></td></tr>
              <tr v-if="!categories.length"><td colspan="6"><div class="empty-state">暂无分类，请先新增分类</div></td></tr>
            </tbody></table></div>
          </div>
        </section>

        <section v-else-if="page === 'users'" class="page-content">
          <div class="page-intro"><div><h2>用户治理</h2><p>查看违规用户并执行封禁或解封；实际账号联动将在接入 A 模块时完成。</p></div><span class="count-pill">{{ filteredUsers.length }} 位用户</span></div>
          <div class="panel table-panel"><div class="toolbar"><label class="search-box"><span>⌕</span><input v-model="filters.users" placeholder="搜索昵称、邮箱或用户 ID" /></label></div><div class="table-wrap"><table><thead><tr><th>用户</th><th>注册时间</th><th>举报记录</th><th>账号状态</th><th class="align-right">操作</th></tr></thead><tbody>
            <tr v-for="row in filteredUsers" :key="row.id"><td><div class="user-cell"><span class="user-avatar">{{ row.name.slice(0,1) }}</span><div><strong>{{ row.name }}</strong><small>{{ row.email }} · #{{ row.id }}</small></div></div></td><td class="muted">{{ row.joinedAt }}</td><td>{{ row.reports }} 条</td><td><span class="status" :class="`status-${row.status}`">{{ statusLabel(row.status) }}</span></td><td class="align-right"><button v-if="row.status === 'active'" class="button button-danger-light" @click="openDialog('user', row, 'ban')">封禁用户</button><button v-else class="button button-quiet" @click="openDialog('user', row, 'unban')">解除封禁</button></td></tr>
            <tr v-if="!filteredUsers.length"><td colspan="5"><div class="empty-state">没有找到用户</div></td></tr>
          </tbody></table></div></div>
        </section>

        <section v-else class="page-content">
          <div class="page-intro"><div><h2>审计日志</h2><p>查看后台处置记录。日志为只读列表，操作人、对象、理由和时间用于追溯。</p></div><span class="count-pill">{{ filteredLogs.length }} 条记录</span></div>
          <div class="panel table-panel"><div class="toolbar"><label class="search-box"><span>⌕</span><input v-model="filters.logs" placeholder="搜索操作人、动作、对象或理由" /></label><span class="read-only-tag">只读</span></div><div class="table-wrap"><table><thead><tr><th>操作时间</th><th>操作人</th><th>操作动作</th><th>操作对象</th><th>处置理由</th></tr></thead><tbody>
            <tr v-for="row in filteredLogs" :key="row.id"><td class="muted nowrap">{{ row.time }}</td><td>{{ row.actor }}</td><td><span class="action-label">{{ actionLabel(row.action) }}</span></td><td>{{ row.target }}</td><td class="reason-text">{{ row.reason }}</td></tr>
            <tr v-if="!filteredLogs.length"><td colspan="5"><div class="empty-state">暂无审计记录</div></td></tr>
          </tbody></table></div></div>
        </section>
      </div>
      <footer class="footer"><span>校园集市管理后台</span><span>{{ adminApiMode === 'mock' ? '前端演示版本 · 使用模拟数据' : adminApiMode === 'category-http' ? '分类接口联调版本 · 其他模块仍为演示数据' : '管理后台接口模式' }}</span></footer>
    </main>

    <div v-if="toast" class="toast-message" role="status">{{ toast }}</div>

    <div v-if="dialog.open" class="modal-backdrop" @click.self="closeDialog">
      <section class="modal-card" role="dialog" aria-modal="true">
        <div class="modal-heading"><div><span class="modal-eyebrow">{{ dialog.kind === 'category' ? '分类管理' : dialog.kind === 'product' ? '商品审核' : dialog.kind === 'report' ? '举报处置' : '用户治理' }}</span><h3>{{ dialog.kind === 'category' ? (dialog.row ? '编辑分类' : '新增分类') : dialog.kind === 'product' ? (form.decision === 'approve' ? '确认审核通过' : '强制下架商品') : dialog.kind === 'report' ? (form.decision === 'reject' ? '驳回举报' : '举报成立并处置') : (form.decision === 'ban' ? '封禁用户' : '解除用户封禁') }}</h3></div><button class="modal-close" @click="closeDialog">×</button></div>
        <template v-if="dialog.kind === 'category'"><label class="field-label">分类名称<input v-model="form.name" maxlength="40" placeholder="例如：教材书籍" /></label><div class="form-grid"><label class="field-label">父分类<select v-model="form.parentId"><option :value="null">一级分类</option><option v-for="parent in categories.filter((item) => item.parentId == null && item.id !== dialog.row?.id)" :key="parent.id" :value="parent.id">{{ parent.name }}</option></select></label><label class="field-label">排序值<input v-model.number="form.sort" type="number" min="0" /></label><label class="field-label">分类状态<select v-model="form.enabled"><option :value="true">启用</option><option :value="false">停用</option></select></label></div><label class="field-label">操作理由 <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="说明新增、修改或启停分类的理由，记录会进入审计日志"></textarea></label><p class="form-hint">最多两级；禁止创建交友、约会类目。停用只影响后续选择，不删除已关联数据。</p></template>
        <template v-else-if="dialog.kind === 'product'"><div class="decision-context"><strong>{{ dialog.row?.title }}</strong><span>商品 #{{ dialog.row?.id }} · {{ dialog.row?.seller }}</span></div><label v-if="form.decision === 'remove'" class="field-label">处置理由 <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="说明违规原因，便于发布者查看与后续追溯"></textarea></label><p v-else class="form-hint">审核通过只更新审核状态；不会改变商品当前的在售、已售或下架状态。</p></template>
        <template v-else-if="dialog.kind === 'report'"><div class="decision-context"><strong>{{ dialog.row?.target }}</strong><span>举报人：{{ dialog.row?.reporter }} · 原因：{{ dialog.row?.reason }}</span><p>{{ dialog.row?.description }}</p></div><label v-if="form.decision === 'uphold'" class="field-label">处置动作<select v-model="form.action"><option value="违规下架商品">违规下架商品</option><option value="封禁用户">封禁用户</option><option value="取消违规订单">取消违规订单</option></select></label><label class="field-label">{{ form.decision === 'reject' ? '驳回理由' : '处置理由' }} <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="填写处理依据"></textarea></label><p class="form-hint">实际执行下架、封禁或取消订单，需要等待对应业务模块接口接入。</p></template>
        <template v-else><div class="decision-context"><strong>{{ dialog.row?.name }}</strong><span>{{ dialog.row?.email }} · 用户 #{{ dialog.row?.id }}</span></div><label class="field-label">操作理由 <em>必填</em><textarea v-model="form.reason" rows="3" maxlength="200" placeholder="填写操作依据"></textarea></label><p class="form-hint">接入后端后，封禁还需使已有会话失效，并下架该用户在售商品。</p></template>
        <div class="modal-actions"><button class="button button-quiet" :disabled="busy" @click="closeDialog">取消</button><button class="button button-primary" :disabled="busy" @click="dialog.kind === 'category' ? saveCategory() : dialog.kind === 'product' ? submitProductReview() : dialog.kind === 'report' ? submitReportDecision() : submitUserStatus()">{{ busy ? '处理中…' : '确认提交' }}</button></div>
      </section>
    </div>
  </div>
</template>

<style scoped>
* { box-sizing: border-box; }

button, input, textarea, select { font: inherit; }
button { cursor: pointer; }
.app-shell { min-height: 100vh; }

/* Navigation and shell */
.sidebar { position: fixed; inset: 0 auto 0 0; width: 238px; background: #111a2e; color: #c0cadc; display: flex; flex-direction: column; padding: 25px 15px 17px; z-index: 5; }
.brand { display: flex; gap: 11px; align-items: center; padding: 0 10px 32px; color: white; }
.brand-mark { width: 39px; height: 39px; border-radius: 13px; background: linear-gradient(140deg, #6c70ed, #42b6c7); display: grid; place-items: center; font-size: 18px; font-weight: 800; box-shadow: 0 8px 22px #434acf55; }
.brand strong, .brand span, .admin-card strong, .admin-card span { display: block; }
.brand strong { font-size: 15px; letter-spacing: .3px; }
.brand span { font-size: 10px; color: #8291aa; margin-top: 3px; letter-spacing: 1px; }
.side-caption { font-size: 10px; color: #697994; text-transform: uppercase; letter-spacing: 1.4px; padding: 0 13px 10px; }
.side-nav { display: grid; gap: 5px; }
.nav-item { height: 43px; border: 0; border-radius: 10px; background: transparent; color: #a9b5ca; display: flex; align-items: center; gap: 12px; padding: 0 13px; font-size: 12px; text-align: left; transition: .18s; }
.nav-item:hover { background: #1b2740; color: #fff; }
.nav-item.active { background: linear-gradient(90deg, #4f57c7, #5c63d3); color: #fff; box-shadow: 0 7px 16px #343ba244; }
.nav-icon { width: 18px; text-align: center; font-size: 16px; }
.nav-count { margin-left: auto; background: #e76e73; color: white; font-size: 10px; border-radius: 20px; padding: 2px 7px; }
.sidebar-bottom { margin-top: auto; }
.admin-card { display: flex; align-items: center; gap: 10px; padding: 13px 9px; border-top: 1px solid #26334b; position: relative; }
.avatar, .top-avatar { width: 33px; height: 33px; border-radius: 11px; background: #e9ebff; color: #5159c8; display: grid; place-items: center; font-size: 12px; font-weight: 700; }
.admin-card strong { font-size: 11px; color: #e8edf7; }
.admin-card span { font-size: 10px; color: #8190a8; margin-top: 3px; }
.online-dot { position: absolute !important; left: 33px; top: 37px; width: 7px; height: 7px; border-radius: 50%; background: #3fc598; border: 1px solid #111a2e; }
.sidebar-note { padding: 0 10px; color: #64728a; font-size: 10px; }
.main-area { margin-left: 238px; min-height: 100vh; display: flex; flex-direction: column; }
.topbar { height: 91px; background: #fff; border-bottom: 1px solid #e8ebf2; display: flex; align-items: center; justify-content: space-between; padding: 0 36px; }
.breadcrumb { font-size: 10px; color: #9aa4b6; margin-bottom: 6px; }
.breadcrumb span { padding: 0 7px; color: #c5cad4; }
.topbar h1 { font-size: 19px; margin: 0; font-weight: 700; letter-spacing: -.3px; }
.top-actions { display: flex; align-items: center; gap: 14px; }
.mock-indicator { border: 1px solid #f2d7a3; background: #fff9e9; color: #9d7124; border-radius: 20px; padding: 6px 10px; font-size: 10px; display: flex; align-items: center; gap: 6px; }
.mock-indicator i { width: 6px; height: 6px; border-radius: 50%; background: #e5ad42; }
.icon-button { border: 1px solid #e6e9f0; background: white; border-radius: 9px; width: 34px; height: 34px; color: #66728a; font-size: 19px; }
.top-avatar { width: 32px; height: 32px; border-radius: 50%; background: #eef0ff; }
.content-area { padding: 29px 36px 24px; flex: 1; }
.page-content { max-width: 1420px; margin: auto; }

/* Overview */
.welcome-panel { height: 164px; border-radius: 17px; background: linear-gradient(112deg, #e9edff 0%, #eef6ff 52%, #e7f9f5 100%); padding: 27px 32px; position: relative; overflow: hidden; display: flex; align-items: center; justify-content: space-between; }
.eyebrow { font-size: 9px; font-weight: 700; letter-spacing: 1.6px; color: #727bd1; }
.welcome-panel h2 { font-size: 22px; margin: 10px 0 5px; letter-spacing: -.5px; }
.welcome-panel p { font-size: 11px; color: #768197; margin: 0; }
.welcome-graphic { position: absolute; right: 8%; width: 120px; height: 120px; border-radius: 45% 55% 63% 37%; background: #ffffff99; display: grid; place-items: center; color: #6973d5; font-size: 45px; transform: rotate(-12deg); }
.welcome-graphic i, .welcome-graphic b { position: absolute; border-radius: 50%; border: 1px solid #7282d933; width: 156px; height: 156px; }
.welcome-graphic b { width: 190px; height: 190px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; margin: 19px 0; }
.stat-card { border: 1px solid #e9ecf3; background: white; border-radius: 14px; padding: 16px 17px; text-align: left; position: relative; min-height: 139px; transition: .18s; }
.stat-card:hover { transform: translateY(-2px); box-shadow: 0 10px 25px #2636530d; }
.stat-icon, .task-icon { display: grid; place-items: center; width: 31px; height: 31px; border-radius: 10px; font-size: 15px; }
.purple { background: #f0efff; color: #6965d7; }
.coral { background: #fff0ee; color: #e27369; }
.teal { background: #e9f8f5; color: #35a48f; }
.amber { background: #fff5e3; color: #c08b30; }
.stat-label { position: absolute; left: 58px; top: 22px; font-size: 10px; color: #8390a4; }
.stat-card strong { display: block; font-size: 25px; line-height: 1; margin-top: 14px; letter-spacing: -1px; }
.stat-card small { display: block; color: #7e8a9e; font-size: 9px; margin-top: 12px; }
.stat-card small b { color: #6973d5; margin-left: 3px; }
.two-column { display: grid; grid-template-columns: 1fr 1fr; gap: 15px; }
.panel { border: 1px solid #e9ecf3; background: #fff; border-radius: 14px; }
.two-column .panel { padding: 18px 20px; }
.panel-heading { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 14px; }
.panel-heading h3 { font-size: 13px; margin: 0; }
.panel-heading p { font-size: 10px; color: #97a1b0; margin: 5px 0 0; }
.soft-tag, .count-pill, .read-only-tag { font-size: 9px; padding: 5px 9px; border-radius: 20px; background: #f3f4ff; color: #676ed0; }
.task-row { border: 0; border-top: 1px solid #f0f2f6; background: white; width: 100%; display: flex; align-items: center; gap: 11px; text-align: left; padding: 13px 2px; color: #29344a; }
.task-row > span:nth-child(2) { display: grid; gap: 4px; }
.task-row strong { font-size: 11px; }
.task-row small { font-size: 9px; color: #98a1b0; }
.task-row > b { margin-left: auto; color: #9ba5b5; }
.mini-log { display: flex; align-items: flex-start; gap: 10px; padding: 9px 1px; }
.log-dot { width: 7px; height: 7px; border-radius: 50%; background: #7474df; margin-top: 4px; box-shadow: 0 0 0 4px #f0f0ff; }
.mini-log div { display: grid; gap: 4px; }
.mini-log strong { font-size: 10px; }
.mini-log small { font-size: 9px; color: #9aa3b2; }
.text-button { background: none; border: 0; padding: 5px 6px; color: #6872cb; font-size: 10px; }
.notice-strip { margin-top: 15px; display: flex; align-items: center; gap: 9px; color: #858f9e; font-size: 10px; background: #fff; border: 1px solid #eaedf3; border-radius: 11px; padding: 10px 13px; }
.notice-strip > span { display: grid; place-items: center; width: 17px; height: 17px; border-radius: 50%; background: #eef0ff; color: #7077d2; font-weight: 700; }
.notice-strip p { margin: 0; }

/* Tables and page headers */
.page-intro { display: flex; align-items: center; justify-content: space-between; margin: 2px 0 18px; }
.page-intro h2 { margin: 0; font-size: 17px; }
.page-intro p { font-size: 10px; color: #909aab; margin: 6px 0 0; }
.table-panel { overflow: hidden; }
.toolbar { min-height: 60px; padding: 13px 18px; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid #edf0f5; }
.segmented { display: flex; gap: 3px; padding: 3px; border-radius: 9px; background: #f5f6fa; }
.segmented button { border: 0; background: transparent; color: #818c9f; font-size: 9px; padding: 7px 11px; border-radius: 7px; }
.segmented button.selected { background: white; color: #4855bc; box-shadow: 0 1px 4px #1e293b14; }
.toolbar-hint { font-size: 9px; color: #a0a8b6; }
.table-wrap { overflow: auto; }
table { width: 100%; border-collapse: collapse; text-align: left; font-size: 10px; min-width: 780px; }
thead { background: #fafbfc; }
th { font-size: 9px; color: #8f9aab; font-weight: 600; padding: 12px 14px; white-space: nowrap; border-bottom: 1px solid #edf0f4; }
td { padding: 13px 14px; border-bottom: 1px solid #f0f2f6; color: #4d596c; vertical-align: middle; }
tbody tr:last-child td { border-bottom: 0; }
tbody tr:hover { background: #fcfcfe; }
.product-cell, .user-cell, .category-name { display: flex; align-items: center; gap: 10px; min-width: 190px; }
.product-thumb { width: 35px; height: 35px; border-radius: 9px; background: linear-gradient(140deg, #e7eaff, #d9f3f0); display: grid; place-items: center; color: #747bd1; font-size: 12px; }
.product-cell div:last-child, .user-cell div { display: grid; gap: 4px; }
.product-cell strong, .target-cell strong, .user-cell strong, .category-name strong { font-size: 10px; color: #29354a; }
.product-cell small, .target-cell small, .user-cell small, .reason-cell small { font-size: 9px; color: #98a2b1; max-width: 240px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.price { font-weight: 700; color: #e37768; }
.status { display: inline-flex; align-items: center; padding: 4px 7px; border-radius: 20px; font-size: 8px; white-space: nowrap; background: #f1f3f6; color: #778194; }
.status-pending { background: #fff5e4; color: #bc8325; }
.status-approved, .status-active, .status-upheld { background: #e9f8f2; color: #299675; }
.status-rejected, .status-banned, .status-off_shelf { background: #fff0ef; color: #d56e66; }
.status-on_sale { background: #e9f8f2; color: #299675; }
.status-sold { background: #edf3ff; color: #5b76c3; }
.status-muted, .status-disabled { background: #f1f2f5; color: #8c96a5; }
.align-right { text-align: right; }
.muted { color: #99a3b2; font-size: 9px; }
.row-actions { display: inline-flex; align-items: center; gap: 5px; white-space: nowrap; }
.button { border-radius: 8px; border: 1px solid transparent; padding: 8px 11px; font-size: 9px; font-weight: 600; transition: .15s; white-space: nowrap; }
.button-primary { background: #575fc8; color: white; box-shadow: 0 3px 8px #555fc822; }
.button-primary:hover { background: #474fb4; }
.button-primary:disabled, .button-quiet:disabled { opacity: .55; cursor: wait; }
.button-quiet { background: white; border-color: #e5e8ef; color: #667187; }
.button-quiet:hover { background: #f7f8fb; }
.button-danger-light { background: #fff4f2; border-color: #ffe2dd; color: #d36b61; }
.button-danger-light:hover { background: #ffeae7; }
.danger-text { color: #d46f66; }
.reason-cell { display: grid; gap: 5px; max-width: 210px; }
.reason-tag { font-size: 8px; color: #c07044; background: #fff5ec; border-radius: 5px; padding: 3px 6px; width: max-content; }
.target-cell { display: grid; gap: 4px; }
.empty-state { text-align: center; color: #9aa3b1; padding: 35px 0; font-size: 10px; }
.inner-heading { padding: 17px 19px 14px; margin: 0; border-bottom: 1px solid #edf0f5; }
.category-icon { width: 28px; height: 28px; background: #eff0ff; color: #6c72d0; border-radius: 8px; display: grid; place-items: center; }
.user-avatar { width: 31px; height: 31px; border-radius: 50%; background: #eef1ff; color: #6670c8; display: grid; place-items: center; font-size: 11px; }
.search-box { height: 32px; border: 1px solid #e6e9f0; border-radius: 8px; display: flex; align-items: center; gap: 7px; padding: 0 10px; color: #9aa4b2; min-width: 245px; }
.search-box input { border: 0; outline: 0; background: transparent; font-size: 9px; width: 100%; color: #334155; }
.search-box input::placeholder { color: #a7afbc; }
.read-only-tag { background: #f2f4f7; color: #8792a3; }
.nowrap { white-space: nowrap; }
.action-label { font-size: 9px; color: #5864c3; }
.reason-text { max-width: 390px; color: #778296; }
.footer { border-top: 1px solid #e8ebf1; padding: 14px 36px; color: #a0a8b6; font-size: 9px; display: flex; justify-content: space-between; }

/* Dialogs and feedback */
.toast-message { position: fixed; right: 28px; top: 24px; z-index: 30; background: #17233a; color: white; border-radius: 10px; padding: 12px 16px; font-size: 11px; box-shadow: 0 10px 30px #15213c2a; max-width: 360px; }
.modal-backdrop { position: fixed; inset: 0; background: #16203970; z-index: 20; display: grid; place-items: center; padding: 20px; backdrop-filter: blur(3px); }
.modal-card { width: min(480px, 100%); background: #fff; border-radius: 16px; padding: 23px; box-shadow: 0 25px 80px #111a2e45; }
.modal-heading { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 20px; }
.modal-eyebrow { font-size: 9px; color: #7b80cf; font-weight: 700; letter-spacing: 1px; }
.modal-heading h3 { font-size: 17px; margin: 6px 0 0; }
.modal-close { width: 28px; height: 28px; border: 0; background: #f3f4f7; border-radius: 8px; color: #788397; font-size: 19px; line-height: 1; }
.field-label { display: grid; gap: 7px; font-size: 10px; color: #59667a; font-weight: 600; margin: 13px 0; }
.field-label input, .field-label textarea, .field-label select { width: 100%; border: 1px solid #e2e6ee; border-radius: 8px; padding: 10px 11px; outline: none; font-size: 10px; color: #29354a; background: #fff; }
.field-label input:focus, .field-label textarea:focus, .field-label select:focus { border-color: #767cdb; box-shadow: 0 0 0 3px #7078d51b; }
.field-label textarea { resize: vertical; }
.field-label em { font-style: normal; color: #d36b61; font-size: 9px; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.form-hint { font-size: 9px; line-height: 1.7; color: #8d97a8; background: #f7f8fb; border-radius: 8px; padding: 10px 11px; margin: 14px 0; }
.decision-context { display: grid; gap: 5px; padding: 12px; background: #f7f8fc; border-radius: 9px; margin-bottom: 14px; }
.decision-context strong { font-size: 11px; }
.decision-context span, .decision-context p { font-size: 9px; color: #8792a4; margin: 0; }
.modal-actions { display: flex; justify-content: flex-end; gap: 8px; padding-top: 8px; }
.page-intro > .button { padding: 10px 14px; font-size: 10px; }

@media (max-width: 1100px) {
  .sidebar { width: 205px; }
  .main-area { margin-left: 205px; }
  .topbar { padding: 0 24px; }
  .content-area { padding: 24px; }
  .stat-grid { grid-template-columns: repeat(2, 1fr); }
  .welcome-graphic { right: 6%; }
}
</style>
