const apiBase = (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\/+$/, '')
let csrfToken = null
let csrfPromise = null
const reportActionMap = {
  '违规下架商品': 'force_off_shelf_item',
  '封禁用户': 'suspend_user',
  '取消违规订单': 'cancel_order',
}

function responseError(response, message) {
  return Object.assign(new Error(message), { status: response.status })
}

async function getCsrfToken() {
  if (csrfToken) return csrfToken
  if (!csrfPromise) {
    const pending = fetch(apiBase + '/auth/csrf', {
      method: 'GET',
      credentials: 'include',
      headers: { Accept: 'application/json' },
    }).then(async (response) => {
      const payload = await response.json().catch(() => null)
      const token = payload?.data?.token
      if (!response.ok || typeof token !== 'string' || token.length === 0) {
        throw responseError(response, payload?.message || '无法获取 CSRF 令牌，请刷新页面后重试。')
      }
      csrfToken = token
      return token
    }).finally(() => {
      if (csrfPromise === pending) csrfPromise = null
    })
    csrfPromise = pending
  }
  return csrfPromise
}

async function request(path, options = {}) {
  const method = options.method || 'GET'
  const body = options.body
  const headers = body === undefined
    ? { Accept: 'application/json' }
    : { Accept: 'application/json', 'Content-Type': 'application/json' }
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase())) {
    headers['X-CSRF-TOKEN'] = await getCsrfToken()
  }
  const response = await fetch(apiBase + path, {
    method,
    credentials: 'include',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: options.signal,
  })

  const text = await response.text()
  let payload
  try {
    payload = text ? JSON.parse(text) : null
  } catch {
    throw responseError(response, '服务器返回的内容不是有效 JSON。')
  }

  if (!response.ok || (payload && payload.code && payload.code !== 'OK')) {
    if (payload?.code === 'CSRF_INVALID' || payload?.code === 'SESSION_EXPIRED') csrfToken = null
    throw Object.assign(responseError(response, payload?.message || ('请求失败（HTTP ' + response.status + '）')), { code: payload?.code })
  }
  return payload && Object.prototype.hasOwnProperty.call(payload, 'data')
    ? payload.data
    : payload
}

function asRows(data, label) {
  if (Array.isArray(data)) return data
  if (data && Array.isArray(data.items)) return data.items
  if (data && Array.isArray(data.records)) return data.records
  throw new Error(label + '接口返回格式不正确。')
}

function categoryFromApi(row) {
  return {
    ...row,
    sort: row.sort === undefined ? row.sortOrder : row.sort,
    level: row.level ?? (row.parentId == null ? 1 : 2),
  }
}

export const httpAdminApi = {
  async listModeration(kind, { page = 1, size = 20, status = 'all', keyword = '' } = {}) {
    const resource = kind === 'review' ? 'reviews' : 'wanted-posts'
    const params = new URLSearchParams({ page, size, status, keyword })
    const result = await request('/admin/' + resource + '?' + params)
    if (!result || !Array.isArray(result.items)) throw new Error('内容治理列表格式不正确。')
    return result
  },

  async lookupModerationTarget(kind, id) {
    const resource = kind === 'review' ? 'reviews' : 'wanted-posts'
    return request('/admin/' + resource + '/' + encodeURIComponent(id))
  },

  async moderateContent(kind, id, reason) {
    const path = kind === 'review' ? 'reviews/' + encodeURIComponent(id) + '/hide'
      : 'wanted-posts/' + encodeURIComponent(id) + '/force-close'
    return request('/admin/' + path, { method: 'PUT', body: { reason } })
  },

  async listAiAudits() {
    return asRows(await request('/admin/ai-audits', { signal: AbortSignal.timeout(10_000) }), 'AI 审核')
  },

  async getAiAuditHistory(targetType, targetId) {
    return asRows(await request('/admin/ai-audits/' + encodeURIComponent(targetType) + '/' + encodeURIComponent(targetId)), 'AI 审核历史')
  },

  async reviewConversationAudit(id, decision, reason) {
    return request('/admin/ai-audits/' + encodeURIComponent(id) + '/review', {
      method: 'POST',
      body: { decision, reason },
    })
  },

  async getCurrentIdentity() {
    return request('/users/me')
  },

  async cancelOrder(id, reason) {
    return request('/admin/orders/' + encodeURIComponent(id) + '/cancel', {
      method: 'POST',
      body: { reason },
    })
  },

  async getSummary() {
    return request('/admin/summary')
  },

  async listProducts() {
    return asRows(await request('/admin/items/audit'), '商品审核')
  },

  async getProductDetail(id) {
    return request('/items/' + encodeURIComponent(id))
  },

  async getReportDetail(id) {
    return request('/admin/reports/' + encodeURIComponent(id))
  },

  async reviewProduct(id, decision, reason) {
    return request('/admin/items/' + encodeURIComponent(id) + '/audit', {
      method: 'POST',
      body: {
        decision: decision === 'remove' ? 'force_off_shelf' : 'approve',
        reason,
      },
    })
  },

  async listReports() {
    const reasons = {
      false_information: '虚假信息', prohibited_item: '违禁物品', harassment: '骚扰',
      trade_dispute: '交易纠纷', other: '其他', no_show: '恶意爽约', offsite_fraud: '站外引流 / 诈骗风险',
    }
    return asRows(await request('/admin/reports'), '举报').map((row) => ({
      ...row,
      reason: reasons[row.reason] || row.reason,
    }))
  },

  async resolveReport(id, decision, action, reason) {
    return request('/admin/reports/' + encodeURIComponent(id) + '/decision', {
      method: 'POST',
      body: {
        decision,
        action: decision === 'reject' ? 'none' : (reportActionMap[action] || action),
        reason,
      },
    })
  },

  async listCategories() {
    return asRows(await request('/admin/categories'), '分类').map(categoryFromApi)
  },

  async saveCategory(category) {
    const isUpdate = Boolean(category.id)
    const path = isUpdate
      ? '/admin/categories/' + encodeURIComponent(category.id)
      : '/admin/categories'
    const saved = await request(path, {
      method: isUpdate ? 'PUT' : 'POST',
      body: {
        name: category.name,
        parentId: category.parentId ?? null,
        sortOrder: Number(category.sort),
        enabled: Boolean(category.enabled),
        reason: category.reason,
      },
    })
    return saved ? categoryFromApi(saved) : saved
  },

  async setCategoryStatus(id, enabled, reason) {
    const saved = await request('/admin/categories/' + encodeURIComponent(id) + '/status', {
      method: 'PATCH',
      body: { enabled: Boolean(enabled), reason },
    })
    return saved ? categoryFromApi(saved) : saved
  },

  async listUsers() {
    return asRows(await request('/admin/users'), '用户').map((row) => ({
      ...row,
      name: row.nickname,
      joinedAt: row.registeredAt?.slice(0, 10) || '',
    }))
  },

  async setUserStatus(id, status, reason) {
    return request('/admin/users/' + encodeURIComponent(id) + (status === 'banned' ? '/ban' : '/unban'), {
      method: 'PUT',
      body: { reason },
    })
  },

  async listAuditLogs({ page = 1, size = 20 } = {}) {
    const query = new URLSearchParams({ page: String(page), size: String(size) })
    const result = await request('/admin/audit-logs?' + query.toString())
    return { ...result, items: asRows(result, '审计日志') }
  },
}
