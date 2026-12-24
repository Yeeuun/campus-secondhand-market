import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { test, expect, vi, afterEach } from 'vitest'
import { notifyCreditChanged, subscribeCreditChanged } from '../utils/creditRefresh.js'
import { dClient } from '../api/d.js'
import { creditClient } from '../api/credit.js'
import { http } from '../api/m01/http.js'
vi.mock('../api/m01/http.js', () => ({ http: { post: vi.fn(), put: vi.fn() } }))
enableAutoUnmount(afterEach)
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); vi.clearAllMocks() })
import CreditBadge from './CreditBadge.vue'
import CreditPanel from './CreditPanel.vue'
import AdminReviewHide from './AdminReviewHide.vue'
import ReportForm from './ReportForm.vue'
import { createDClient } from '../../tests/fixtures/credit-client.js'

test('V2.7 credit rules and canonical ledger reasons are readable', async () => {
  const client = { credit: vi.fn().mockResolvedValue({ score: 60, label: '信用良好' }),
    creditLogs: vi.fn().mockResolvedValue({ total: 4, items: [
      { id: 1, reasonType: 'review', requestedDelta: 1, delta: 1, balance: 101 },
      { id: 2, reasonType: 'no_show_penalty', delta: -10, balance: 91 },
      { id: 3, reasonType: 'violation_penalty', delta: -20, balance: 71 },
      { id: 4, reasonType: 'review_hidden_recalc', delta: 5, balance: 76 },
    ] }) }
  const wrapper = mount(CreditPanel, { props: { client, userId: 2 } }); await flushPromises()
  expect(wrapper.text()).toContain('60～99'); expect(wrapper.text()).toContain('扣 20 分')
  expect(wrapper.text()).toContain('超时默认好评'); expect(wrapper.text()).toContain('恶意爽约处罚')
  expect(wrapper.text()).toContain('违规举报处罚'); expect(wrapper.text()).toContain('隐藏恶意评价后重算')
})

test('no-show report requires an associated order and fraud is a distinct category', async () => {
  const client = { submitReport: vi.fn().mockResolvedValue({}) }
  const wrapper = mount(ReportForm, { props: { client, targetType: 'user', targetId: 2 } })
  await wrapper.get('select').setValue('no_show'); await wrapper.get('form').trigger('submit')
  expect(client.submitReport).not.toHaveBeenCalled()
  await wrapper.get('input').setValue('123'); await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(client.submitReport).toHaveBeenCalledWith(expect.objectContaining({ reason: 'no_show', orderId: 123 }))
  const fraud = mount(ReportForm, { props: { client, targetType: 'item', targetId: 3 } })
  await fraud.get('select').setValue('offsite_fraud'); await fraud.get('form').trigger('submit'); await flushPromises()
  expect(client.submitReport).toHaveBeenLastCalledWith(expect.objectContaining({ reason: 'offsite_fraud' }))
})

test('public badge displays warning and clears prior user data while loading', async () => {
  let resolve
  const client = { credit: vi.fn().mockResolvedValueOnce({ score: 59, label: '信用待观察', lowCredit: true, warning: '该用户近期信用偏低，请核实后再面交' }).mockImplementationOnce(() => new Promise(r => { resolve = r })) }
  const wrapper = mount(CreditBadge, { props: { client, userId: 2 } })
  await flushPromises()
  expect(wrapper.text()).toContain('59'); expect(wrapper.text()).toContain('请核实后再面交')
  await wrapper.setProps({ userId: 3 })
  expect(wrapper.text()).not.toContain('59')
  resolve({ score: 100, label: '信用极好', lowCredit: false, warning: '' }); await flushPromises()
  expect(wrapper.text()).toContain('100'); expect(wrapper.find('.d-credit-warning').exists()).toBe(false)
})

test('stale public summary cannot replace a newer user or survive a failed request', async () => {
  let resolveOld
  const client = { credit: vi.fn().mockImplementationOnce(() => new Promise(r => { resolveOld = r })).mockRejectedValueOnce(new Error('网络异常')).mockResolvedValueOnce({ score: 100, label: '信用极好' }) }
  const wrapper = mount(CreditBadge, { props: { client, userId: 1 } })
  await wrapper.setProps({ userId: 2 }); await flushPromises()
  resolveOld({ score: 5, lowCredit: true }); await flushPromises()
  expect(wrapper.text()).toContain('网络异常'); expect(wrapper.text()).not.toContain('5')
  await wrapper.get('button').trigger('click'); await flushPromises(); expect(wrapper.text()).toContain('100')
})

test('own credit panel shows historical log and paginates without sending another user id', async () => {
  const client = { credit: vi.fn().mockResolvedValue({ score: 100, label: '信用极好' }), creditLogs: vi.fn().mockResolvedValueOnce({ total: 11, items: [{ id: 1, delta: -5, balance: 95, reasonType: 'review', refId: 8, voided: true, createdAt: '2026-12-17T12:00:00' }] }).mockResolvedValueOnce({ total: 11, items: [{ id: 2, delta: 5, balance: 100, reasonType: 'hidden_recalculation', refId: 8 }] }) }
  const wrapper = mount(CreditPanel, { props: { client, userId: 2 } }); await flushPromises()
  expect(wrapper.text()).toContain('-5 分'); expect(wrapper.text()).toContain('计分权重已剔除')
  await wrapper.findAll('nav button')[1].trigger('click'); await flushPromises()
  expect(client.creditLogs).toHaveBeenLastCalledWith({ page: 2, pageSize: 10 })
  expect(wrapper.text()).toContain('+5 分'); expect(wrapper.text()).toContain('隐藏恶意评价后重算')
})

test('credit logs handle empty and failed responses and clear private data on account change', async () => {
  const client = { credit: vi.fn().mockResolvedValue({ score: 100 }), creditLogs: vi.fn().mockRejectedValueOnce(new Error('登录已失效')).mockResolvedValue({ items: [], total: 0 }) }
  const wrapper = mount(CreditPanel, { props: { client, userId: 1 } }); await flushPromises()
  expect(wrapper.text()).toContain('登录已失效')
  await wrapper.get('.d-credit-panel > div button').trigger('click'); await flushPromises()
  expect(wrapper.text()).toContain('暂无信用变动记录')
  await wrapper.setProps({ userId: 2 }); await flushPromises()
  expect(client.creditLogs).toHaveBeenLastCalledWith({ page: 1, pageSize: 10 })
})

test('hide form requires reason, prevents duplicate writes and emits recalculated summary', async () => {
  let resolve
  const client = { hideReview: vi.fn(() => new Promise(r => { resolve = r })) }
  const wrapper = mount(AdminReviewHide, { props: { client, reviewId: 8 } })
  await wrapper.get('form').trigger('submit'); expect(client.hideReview).not.toHaveBeenCalled()
  await wrapper.get('textarea').setValue(' 核实为广告 ')
  await wrapper.get('form').trigger('submit'); await wrapper.get('form').trigger('submit')
  expect(client.hideReview).toHaveBeenCalledExactlyOnceWith(8, '核实为广告')
  resolve({ score: 100 }); await flushPromises()
  expect(wrapper.emitted('hidden')[0]).toEqual([{ score: 100 }]); expect(wrapper.text()).toContain('信誉分已重算')
})

test('hide form shows authorization error and can retry', async () => {
  const client = { hideReview: vi.fn().mockRejectedValueOnce(new Error('没有操作权限')).mockResolvedValue({ score: 100 }) }
  const wrapper = mount(AdminReviewHide, { props: { client, reviewId: 8 } })
  await wrapper.get('textarea').setValue('核实恶意评价'); await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.text()).toContain('没有操作权限'); expect(wrapper.get('button').element.disabled).toBe(false)
  await wrapper.get('form').trigger('submit'); await flushPromises(); expect(wrapper.emitted('hidden')).toHaveLength(1)
})

test('credit client uses session and CSRF for hide, with no client-supplied penalty', async () => {
  const fetcher = vi.fn().mockResolvedValue({ ok: true, json: async () => ({ code: 'OK', data: {} }) })
  const client = createDClient({ fetcher, getCsrfToken: () => 'token' })
  await client.hideReview(8, '广告')
  expect(fetcher).toHaveBeenLastCalledWith('/api/v1/admin/reviews/8/hide', expect.objectContaining({ method: 'PUT', credentials: 'same-origin', headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'token' }), body: JSON.stringify({ reason: '广告' }) }))
  await client.creditLogs({ page: 1, pageSize: 10 })
  expect(fetcher.mock.calls.at(-1)[0]).toBe('/api/v1/users/me/credit-logs?page=1&pageSize=10')
})

test('successful review and hide writes refresh the affected mounted badge; failed writes do not notify', async () => {
  const client = { credit: vi.fn().mockResolvedValueOnce({ score: 100 }).mockResolvedValueOnce({ score: 95 }).mockResolvedValue({ score: 100 }) }
  const wrapper = mount(CreditBadge, { props: { client, userId: 2 } }); await flushPromises()
  http.post.mockResolvedValueOnce({ data: { data: { toUserId: 2 } } })
  await dClient.submitReview({ orderId: 10, level: 'bad' }); await flushPromises()
  expect(wrapper.text()).toContain('95')
  http.put.mockResolvedValueOnce({ data: { data: { userId: 2, score: 100 } } })
  await creditClient.hideReview(1, '广告'); await flushPromises()
  expect(wrapper.text()).toContain('100')
  const listener = vi.fn(), unsubscribe = subscribeCreditChanged(listener)
  http.post.mockRejectedValueOnce(new Error('提交失败'))
  await expect(dClient.submitReview({})).rejects.toThrow('提交失败')
  expect(listener).not.toHaveBeenCalled(); unsubscribe()
})

test('targeted credit changes refresh both summary and own logs, and ignore other users', async () => {
  const client = { credit: vi.fn().mockResolvedValue({ score: 100 }), creditLogs: vi.fn().mockResolvedValue({ items: [], total: 0 }) }
  mount(CreditPanel, { props: { client, userId: 2 } }); await flushPromises()
  notifyCreditChanged(3); await flushPromises()
  expect(client.credit).toHaveBeenCalledTimes(1); expect(client.creditLogs).toHaveBeenCalledTimes(1)
  notifyCreditChanged(2); await flushPromises()
  expect(client.credit).toHaveBeenCalledTimes(2); expect(client.creditLogs).toHaveBeenCalledTimes(2)
})

test('visible polling and returning to page refresh; unmount clears timer and listeners', async () => {
  vi.useFakeTimers()
  const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible')
  const client = { credit: vi.fn().mockResolvedValue({ score: 100 }) }
  const wrapper = mount(CreditBadge, { props: { client, userId: 2 } }); await flushPromises()
  await vi.advanceTimersByTimeAsync(30000)
  expect(client.credit).toHaveBeenCalledTimes(2)
  visibility.mockReturnValue('hidden'); await vi.advanceTimersByTimeAsync(30000)
  expect(client.credit).toHaveBeenCalledTimes(2)
  visibility.mockReturnValue('visible'); window.dispatchEvent(new Event('focus')); await flushPromises()
  expect(client.credit).toHaveBeenCalledTimes(3)
  wrapper.unmount(); notifyCreditChanged(2); window.dispatchEvent(new Event('focus'))
  await vi.advanceTimersByTimeAsync(30000)
  expect(client.credit).toHaveBeenCalledTimes(3); expect(vi.getTimerCount()).toBe(0)
})
