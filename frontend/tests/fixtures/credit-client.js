export class ApiError extends Error {
  constructor(message, code, status) { super(message); this.code = code; this.status = status }
}

/** Host supplies A's CSRF token; authentication is always the shared Session cookie. */
export function createDClient({ baseUrl = '/api/v1', getCsrfToken = () => '', fetcher = (...args) => fetch(...args), onAuthExpired = () => {} } = {}) {
  async function request(path, { method = 'GET', body, signal } = {}) {
    const headers = {}
    const multipart = body instanceof FormData
    if (body && !multipart) headers['Content-Type'] = 'application/json'
    if (method !== 'GET') headers['X-CSRF-TOKEN'] = getCsrfToken()
    const response = await fetcher(`${baseUrl}${path}`, { method, headers, credentials: 'same-origin', body: body ? multipart ? body : JSON.stringify(body) : undefined, signal })
    let result
    try { result = await response.json() } catch { throw new ApiError('服务响应异常，请稍后重试', 'INVALID_RESPONSE', response.status) }
    if (!response.ok || result.code !== 'OK') {
      const error = new ApiError(result.message || '操作未完成，请重试', result.code, response.status)
      if (response.status === 401) onAuthExpired(error)
      throw error
    }
    return result.data
  }
  return {
    credit: (userId, signal) => request(`/users/${encodeURIComponent(userId)}/credit`, { signal }),
    creditLogs: (query = {}, signal) => request(`/users/me/credit-logs?${new URLSearchParams(query)}`, { signal }),
    hideReview: (reviewId, reason) => request(`/admin/reviews/${encodeURIComponent(reviewId)}/hide`, { method: 'PUT', body: { reason } }),
    submitReview: input => request('/reviews', { method: 'POST', body: input }),
    reviews: (query, signal) => request(`/reviews?${new URLSearchParams(Object.entries(query).filter(([, value]) => value !== undefined && value !== null))}`, { signal }),
    eligibility: orderId => request(`/reviews/eligibility?orderId=${encodeURIComponent(orderId)}`),
    submitReport: input => request('/reports', { method: 'POST', body: input }),
    uploadReviewImage: file => {
      const body = new FormData(); body.append('file', file); body.append('usage', 'review')
      return request('/uploads', { method: 'POST', body })
    }
  }
}
