const delay = (value) => new Promise((resolve) => setTimeout(() => resolve(structuredClone(value)), 100))

let products = [
  { id: 3, title: '宿舍折叠小书桌 + 护眼台灯', seller: '陈同学', categoryId: 3, category: '生活用品', price: 32, status: 'on_sale', auditStatus: 'pending', createdAt: '2026-12-05 08:15', detail: '毕业清宿舍，一起打包带走更划算。' },
  { id: 5, title: '高等数学上册（同济第七版）', seller: '林同学', categoryId: 1, category: '教材书籍', price: 20, status: 'on_sale', auditStatus: 'pending', createdAt: '2026-12-06 11:20', detail: '有少量笔记，页码完整，支持图书馆面交。' },
  { id: 6, title: '蓝牙耳机，功能正常', seller: '周同学', categoryId: 2, category: '数码电子', price: 55, status: 'on_sale', auditStatus: 'approved', createdAt: '2026-12-06 09:05', detail: '配件齐全，支持现场试用。' },
  { id: 7, title: '疑似违规商品示例', seller: '王同学', categoryId: 3, category: '生活用品', price: 99, status: 'off_shelf', auditStatus: 'rejected', createdAt: '2026-12-04 16:42', detail: '示例数据：用于演示审核状态。' },
]

let reports = [
  { id: 1001, targetType: '商品', target: '商品 #3 · 宿舍折叠小书桌', targetId: 3, reporter: '龙同学', reason: '虚假信息', description: '图片与实物尺寸描述不一致。', linkedOrderId: null, status: 'pending', createdAt: '2026-12-06 13:05' },
  { id: 1002, targetType: '用户', target: '用户 #18 · 王同学', targetId: 18, reporter: '陈同学', reason: '站外引流', description: '聊天中反复要求添加站外联系方式。', linkedOrderId: 204, status: 'pending', createdAt: '2026-12-06 10:32' },
  { id: 1003, targetType: '订单', target: '订单 #198', targetId: 198, reporter: '周同学', reason: '恶意爽约', description: '约定交易后多次未到场。', linkedOrderId: 198, status: 'pending', createdAt: '2026-12-05 18:10' },
  { id: 1004, targetType: '商品', target: '商品 #7 · 疑似违规商品示例', targetId: 7, reporter: '林同学', reason: '违禁物品', description: '请管理员核实商品内容。', linkedOrderId: null, status: 'upheld', createdAt: '2026-12-04 17:20', resolution: '违规下架' },
]

let categories = [
  { id: 1, name: '教材书籍', sort: 10, enabled: true },
  { id: 2, name: '数码电子', sort: 20, enabled: true },
  { id: 3, name: '生活用品', sort: 30, enabled: true },
  { id: 4, name: '运动户外', sort: 40, enabled: true },
]

let users = [
  { id: 18, name: '王同学', email: 'demo-user-18@mail.szpu.edu.cn', status: 'active', reports: 3, joinedAt: '2026-11-30' },
  { id: 21, name: '陈同学', email: 'demo-user-21@mail.szpu.edu.cn', status: 'active', reports: 0, joinedAt: '2026-12-01' },
  { id: 28, name: '周同学', email: 'demo-user-28@mail.szpu.edu.cn', status: 'banned', reports: 2, joinedAt: '2026-12-02' },
]

let auditLogs = [
  { id: 1, time: '2026-12-06 13:10', actor: '管理员', action: '举报处置', target: '商品 #7', reason: '核实为违规内容，执行下架。' },
  { id: 2, time: '2026-12-06 11:42', actor: '管理员', action: '商品审核通过', target: '商品 #6', reason: '商品信息符合发布要求。' },
  { id: 3, time: '2026-12-05 16:08', actor: '管理员', action: '用户封禁', target: '用户 #28', reason: '多次发布违规内容。' },
]

const nextId = (rows) => Math.max(0, ...rows.map((row) => row.id)) + 1
const aiAudits = [
  { id: 1, targetType: 'item', targetId: 3, riskLevel: 'low', status: 'success', riskPoints: '', summary: '图文未发现明显风险。', suggestion: 'approve_item', createdAt: '2026-12-17 09:00' },
  { id: 2, targetType: 'report', targetId: 1002, riskLevel: null, status: 'degraded', riskPoints: '', summary: '模型调用超时。', suggestion: 'manual_review', createdAt: '2026-12-17 10:00' },
  { id: 3, targetType: 'conversation', targetId: 21, riskLevel: 'high', status: 'success', riskPoints: '先款、站外引流', summary: '多轮对话中出现先付款再面交的要求。', suggestion: 'review_conversation', createdAt: '2026-12-17 09:30' },
  { id: 4, targetType: 'item', targetId: 5, riskLevel: 'medium', status: 'success', riskPoints: '图片含疑似二维码', summary: '图片可能含站外引流信息。', suggestion: 'manual_review', createdAt: '2026-12-17 09:45' },
]
const riskPriority = { high: 3, medium: 2, low: 1 }

function log(action, target, reason) {
  auditLogs.unshift({ id: nextId(auditLogs), time: new Date().toLocaleString('zh-CN', { hour12: false }), actor: '当前管理员', action, target, reason })
}

export const mockAdminApi = {
  async listAiAudits() {
    return delay([...aiAudits].sort((a, b) =>
      Number(Boolean(a.reviewDecision)) - Number(Boolean(b.reviewDecision))
      || (riskPriority[b.riskLevel] ?? 0) - (riskPriority[a.riskLevel] ?? 0)
      || b.createdAt.localeCompare(a.createdAt) || b.id - a.id))
  },
  async getAiAuditHistory(targetType, targetId) {
    return delay(aiAudits.filter((row) => row.targetType === targetType && row.targetId === Number(targetId))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt) || b.id - a.id))
  },
  async reviewConversationAudit(id, decision, reason) {
    const row = aiAudits.find((item) => item.id === id && item.targetType === 'conversation')
    if (!row || row.reviewDecision) throw new Error('对话预警已复核或不存在')
    row.reviewDecision = decision
    log(decision === 'confirmed' ? '确认对话风险' : '排除对话风险', `对话 #${row.targetId}`, reason)
    return delay(null)
  },
  async getSummary() {
    return delay({ pendingProducts: products.filter((x) => x.auditStatus === 'pending').length, pendingReports: reports.filter((x) => x.status === 'pending').length, activeCategories: categories.filter((x) => x.enabled).length, restrictedUsers: users.filter((x) => x.status !== 'active').length })
  },
  async listProducts() { return delay(products) },
  async getProductDetail(id) {
    const row = products.find((item) => item.id === id)
    if (!row) throw new Error('商品不存在')
    return delay({ ...row, description: row.detail, categoryName: row.category, images: [] })
  },
  async getReportDetail(id) {
    const row = reports.find((item) => item.id === id)
    if (!row) throw new Error('举报不存在')
    const targetType = ({ 商品: 'item', 用户: 'user', 订单: 'order' })[row.targetType] || row.targetType
    return delay({ report: { ...row, targetType }, targetUser: targetType === 'user'
      ? users.find((user) => user.id === row.targetId) ?? null : null, linkedOrder: null })
  },
  async reviewProduct(id, decision, reason) {
    const row = products.find((x) => x.id === id)
    if (!row) throw new Error('商品不存在或已更新，请刷新后重试。')
    row.auditStatus = decision === 'approve' ? 'approved' : 'rejected'
    if (decision === 'remove') row.status = 'off_shelf'
    log(decision === 'approve' ? '商品审核通过' : '违规强制下架', `商品 #${id} · ${row.title}`, reason)
    return delay(row)
  },
  async listReports() { return delay(reports) },
  async resolveReport(id, decision, action, reason) {
    const row = reports.find((x) => x.id === id)
    if (!row || row.status !== 'pending') throw new Error('举报已处理或不存在，请刷新后重试。')
    row.status = decision === 'reject' ? 'rejected' : 'upheld'
    row.resolution = decision === 'reject' ? '举报不成立' : action
    if (decision === 'uphold' && action === '违规下架商品' && row.targetType === '商品') {
      const product = products.find((x) => x.id === row.targetId)
      if (product) { product.status = 'off_shelf'; product.auditStatus = 'rejected' }
    }
    if (decision === 'uphold' && action === '封禁用户' && row.targetType === '用户') {
      const user = users.find((x) => x.id === row.targetId)
      if (user) user.status = 'banned'
    }
    log(decision === 'reject' ? '举报驳回' : '举报成立并处置', row.target, `${action}；${reason}`)
    return delay(row)
  },
  async listCategories() { return delay(categories) },
  async saveCategory(category) {
    const name = category.name.trim()
    const forbiddenTerms = ['交友', '约会', '相亲', '恋爱']
    if (forbiddenTerms.some((term) => name.includes(term))) throw new Error('分类名称不能用于交友或约会用途。')
    const parentId = category.parentId ?? null
    if (parentId !== null) {
      const parent = categories.find((item) => item.id === parentId)
      if (!parent || (parent.level ?? (parent.parentId == null ? 1 : 2)) !== 1) throw new Error('请选择有效的一级分类作为父分类。')
      if (category.enabled && !parent.enabled) throw new Error('父分类已停用，不能启用其二级分类。')
    }
    if (categories.some((x) => x.name.trim().toLowerCase() === name.toLowerCase() && (x.parentId ?? null) === parentId && x.id !== category.id)) throw new Error('同级分类名称已存在。')
    let row
    if (category.id) {
      row = categories.find((x) => x.id === category.id)
      if (!row) throw new Error('分类不存在，请刷新后重试。')
      if (categories.some((item) => item.parentId === row.id) && parentId !== null) throw new Error('含有子分类的一级分类不能移动到其他分类下。')
      if (categories.some((item) => item.parentId === row.id && item.enabled) && !category.enabled) throw new Error('请先停用该分类下的二级分类，再停用一级分类。')
      Object.assign(row, category, { name, parentId, level: parentId === null ? 1 : 2 })
      log('分类修改', `分类 #${row.id} · ${row.name}`, category.reason)
    } else {
      row = { ...category, id: nextId(categories), name, parentId, level: parentId === null ? 1 : 2 }
      categories.push(row)
      log('分类新增', `分类 #${row.id} · ${row.name}`, category.reason)
    }
    return delay(row)
  },
  async setCategoryStatus(id, enabled, reason) {
    const row = categories.find((x) => x.id === id)
    if (!row) throw new Error('分类不存在，请刷新后重试。')
    if (row.parentId == null && categories.some((item) => item.parentId === row.id && item.enabled) && !enabled) throw new Error('请先停用该分类下的二级分类，再停用一级分类。')
    row.enabled = Boolean(enabled)
    log(row.enabled ? '分类启用' : '分类停用', `分类 #${id} · ${row.name}`, reason)
    return delay(row)
  },
  async listUsers() { return delay(users) },
  async setUserStatus(id, status, reason) {
    const row = users.find((x) => x.id === id)
    if (!row) throw new Error('用户不存在，请刷新后重试。')
    row.status = status
    log(status === 'banned' ? '用户封禁' : '用户解封', `用户 #${id} · ${row.name}`, reason)
    return delay(row)
  },
  async listAuditLogs({ page = 1, size = 20 } = {}) {
    const offset = (page - 1) * size
    return delay({ items: auditLogs.slice(offset, offset + size), page, size, total: auditLogs.length })
  },
}
