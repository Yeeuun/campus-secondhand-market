import { mount, flushPromises } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import ReviewForm from './ReviewForm.vue'
import ReportForm from './ReportForm.vue'
import ReviewList from './ReviewList.vue'

test('review failure preserves text and successful images; retry uploads only failed file', async () => {
  const client = {
    eligibility: vi.fn().mockResolvedValue({ canReview: true, deadline: '2026-12-13T10:00:00' }),
    submitReview: vi.fn().mockRejectedValue(new Error('暂时不可用')),
    uploadReviewImage: vi.fn().mockResolvedValueOnce({ url: '/uploads/a.png' }).mockRejectedValueOnce(new Error('图片损坏')).mockResolvedValueOnce({ url: '/uploads/b.png' })
  }
  const wrapper = mount(ReviewForm, { props: { client, orderId: 100 } })
  await flushPromises()
  await wrapper.get('input[value="good"]').setValue()
  await wrapper.get('textarea').setValue('保留我的评价')
  const input = wrapper.get('input[type=file]')
  Object.defineProperty(input.element, 'files', { value: [new File(['a'], 'a.png'), new File(['b'], 'b.png')] })
  await input.trigger('change'); await flushPromises()
  expect(wrapper.text()).toContain('图片损坏')
  await wrapper.get('[data-action=retry]').trigger('click'); await flushPromises()
  expect(client.uploadReviewImage).toHaveBeenCalledTimes(3)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(client.submitReview).toHaveBeenCalledWith({ orderId: 100, level: 'good', content: '保留我的评价', images: ['/uploads/a.png', '/uploads/b.png'] })
  expect(wrapper.get('textarea').element.value).toBe('保留我的评价')
})
test('report carries entry target and linked order, and emits saved record', async () => {
  const client = { submitReport: vi.fn().mockResolvedValue({ id: 12, status: 'pending' }) }
  const wrapper = mount(ReportForm, { props: { client, targetType: 'order', targetId: 100 } })
  await wrapper.get('select').setValue('trade_dispute')
  await wrapper.get('textarea').setValue('未按约定交付')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(client.submitReport).toHaveBeenCalledWith({ targetType: 'order', targetId: 100, orderId: 100, reason: 'trade_dispute', description: '未按约定交付' })
  expect(wrapper.emitted('submitted')[0][0]).toEqual({ id: 12, status: 'pending' })
})
test('late list response from old target cannot replace current user reviews', async () => {
  let firstResolve
  const client = { reviews: vi.fn().mockImplementationOnce(() => new Promise(resolve => { firstResolve = resolve })).mockResolvedValueOnce({ items: [{ id: 2, level: 'good', content: '新用户的评价', images: [], createdAt: '2026-12-06T10:00:00' }], total: 1 }) }
  const wrapper = mount(ReviewList, { props: { client, itemId: 10 } })
  await wrapper.setProps({ itemId: undefined, userId: 2 }); await flushPromises()
  firstResolve({ items: [{ id: 1, level: 'bad', content: '旧商品的评价', images: [], createdAt: '2026-12-06T10:00:00' }], total: 1 }); await flushPromises()
  expect(wrapper.text()).toContain('新用户的评价')
  expect(wrapper.text()).not.toContain('旧商品的评价')
})
