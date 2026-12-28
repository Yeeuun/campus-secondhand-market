import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { test, expect, vi, afterEach } from 'vitest'
import ReviewForm from './ReviewForm.vue'

enableAutoUnmount(afterEach)
function client(overrides = {}) {
  return { eligibility: vi.fn().mockResolvedValue({ canReview: true, deadline: '2026-12-30T18:30:00' }),
    uploadReviewImage: vi.fn().mockResolvedValue({ url: '/uploads/202612/review.png' }),
    submitReview: vi.fn().mockResolvedValue({ id: 8 }), ...overrides }
}
async function render(api = client()) {
  const wrapper = mount(ReviewForm, { props: { client: api, orderId: 123 }, global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } } })
  await flushPromises()
  return { wrapper, api }
}
async function selectFiles(wrapper, files) {
  const input = wrapper.get('input[type=file]')
  Object.defineProperty(input.element, 'files', { configurable: true, value: files })
  await input.trigger('change'); await flushPromises()
}

test('rating cards submit the selected native radio and actual text without changing the API contract', async () => {
  const { wrapper, api } = await render()
  await wrapper.get('form').trigger('submit')
  expect(api.submitReview).not.toHaveBeenCalled()
  expect(wrapper.get('[role=alert]').text()).toContain('请选择评价等级')
  await wrapper.get('input[value=good]').setValue()
  expect(wrapper.get('[data-level=good]').classes()).toContain('selected')
  await wrapper.get('textarea').setValue('商品和描述一致，面交很顺利。')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(api.submitReview).toHaveBeenCalledWith({ orderId: 123, level: 'good', content: '商品和描述一致，面交很顺利。', images: [] })
  expect(wrapper.text()).toContain('评价已提交')
  expect(wrapper.emitted('submitted')[0]).toEqual([{ id: 8 }])
})

test('character count uses Unicode code points and blocks a review over 200 characters', async () => {
  const { wrapper, api } = await render()
  await wrapper.get('input[value=medium]').setValue()
  await wrapper.get('textarea').setValue('😀'.repeat(201))
  expect(wrapper.get('.d-count').text()).toContain('201')
  expect(wrapper.get('textarea').attributes('aria-invalid')).toBe('true')
  await wrapper.get('form').trigger('submit')
  expect(api.submitReview).not.toHaveBeenCalled()
  expect(wrapper.get('[role=alert]').text()).toContain('不能超过200字')
})

test('image upload failures can retry and uploaded pictures can be removed before submission', async () => {
  const api = client({ uploadReviewImage: vi.fn().mockRejectedValueOnce(new Error('图片上传失败')).mockResolvedValue({ url: '/uploads/202612/review.png' }) })
  const { wrapper } = await render(api)
  await selectFiles(wrapper, [new File(['photo'], '面交返图.png', { type: 'image/png' })])
  expect(wrapper.text()).toContain('图片上传失败')
  await wrapper.get('[data-action=retry]').trigger('click'); await flushPromises()
  expect(wrapper.get('img').attributes('src')).toBe('/uploads/202612/review.png')
  await wrapper.get('button[aria-label="移除返图 1"]').trigger('click')
  expect(wrapper.find('img').exists()).toBe(false)
  expect(wrapper.get('.review-image-count').text()).toBe('0 / 3 张')
})

test('more than three images are rejected without starting uploads', async () => {
  const { wrapper, api } = await render()
  await selectFiles(wrapper, Array.from({ length: 4 }, (_, i) => new File(['photo'], `photo-${i}.png`, { type: 'image/png' })))
  expect(api.uploadReviewImage).not.toHaveBeenCalled()
  expect(wrapper.get('[role=alert]').text()).toContain('最多上传3张')
})

test('expired review state offers navigation and prevents the editable form from rendering', async () => {
  const { wrapper } = await render(client({ eligibility: vi.fn().mockResolvedValue({ canReview: false, reason: 'REVIEW_EXPIRED' }) }))
  expect(wrapper.text()).toContain('7天评价期限已结束')
  expect(wrapper.find('form').exists()).toBe(false)
  expect(wrapper.text()).toContain('返回我的订单')
})

test('checking eligibility can recover after a failed request', async () => {
  const api = client({ eligibility: vi.fn().mockRejectedValueOnce(new Error('网络连接失败')).mockResolvedValue({ canReview: true }) })
  const { wrapper } = await render(api)
  expect(wrapper.text()).toContain('网络连接失败')
  await wrapper.get('button').trigger('click'); await flushPromises()
  expect(wrapper.find('form').exists()).toBe(true)
})
