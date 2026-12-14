import { mount, flushPromises } from '@vue/test-utils'
import { test, expect, vi, afterEach } from 'vitest'
import App from './DemoApp.vue'
afterEach(() => vi.unstubAllGlobals())
test('demo shows real unavailable state and can create a fresh reviewable order', async () => {
  let created = false
  vi.stubGlobal('fetch', vi.fn(async (url, options) => {
    let data
    if (url === '/demo/session') data = { userId: 1, csrfToken: 'token' }
    else if (url === '/demo/orders' && options?.method === 'POST') {
      expect(options.headers['X-CSRF-TOKEN']).toBe('token'); created = true; data = { orderId: 1000 }
    } else if (url === '/demo/orders') data = created ? [{ orderId: 1000, label: '#1000 · 已完成，可以评价', canReview: true }, { orderId: 100, label: '#100 · 已评价，不可重复提交', canReview: false }] : [{ orderId: 100, label: '#100 · 已评价，不可重复提交', canReview: false }]
    else data = { canReview: String(url).includes('1000'), reason: 'REVIEW_EXISTS' }
    return { ok: true, json: async () => ({ code: 'OK', data }) }
  }))
  const wrapper = mount(App)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.text()).toContain('#100 · 已评价，不可重复提交')
  expect(wrapper.find('input[type=radio]').exists()).toBe(false)
  await wrapper.get('[data-action=new-demo-order]').trigger('click'); await flushPromises()
  expect(wrapper.get('.order-picker select').element.value).toBe('1000')
  expect(wrapper.find('input[value=good]').exists()).toBe(true)
})
