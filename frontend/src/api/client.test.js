import { expect, test, vi } from 'vitest'
import { createDClient } from './client.js'

test('POST sends Session cookie and host CSRF, without accepting author identity', async () => {
  const fetcher = vi.fn().mockResolvedValue({ ok: true, json: async () => ({ code: 'OK', data: { id: 7 } }) })
  const client = createDClient({ getCsrfToken: () => 'host-token', fetcher })
  expect(await client.submitReview({ orderId: 100, level: 'good', images: [] })).toEqual({ id: 7 })
  const [url, request] = fetcher.mock.calls[0]
  expect(url).toBe('/api/v1/reviews')
  expect(request.credentials).toBe('same-origin')
  expect(request.headers['X-CSRF-TOKEN']).toBe('host-token')
  expect(JSON.parse(request.body)).toEqual({ orderId: 100, level: 'good', images: [] })
})
test('API failures retain business code for host login handling', async () => {
  const client = createDClient({ fetcher: async () => ({ ok: false, status: 401, json: async () => ({ code: 'SESSION_EXPIRED', message: '请登录' }) }) })
  await expect(client.reviews({ itemId: 10 })).rejects.toMatchObject({ code: 'SESSION_EXPIRED', status: 401 })
})
test('upload uses multipart file and review usage without JSON content type', async () => {
  const fetcher = vi.fn().mockResolvedValue({ ok: true, json: async () => ({ code: 'OK', data: { url: '/uploads/a.png' } }) })
  const client = createDClient({ getCsrfToken: () => 'token', fetcher })
  expect(await client.uploadReviewImage(new File(['image'], 'a.png'))).toEqual({ url: '/uploads/a.png' })
  const request = fetcher.mock.calls[0][1]
  expect(request.body.get('usage')).toBe('review')
  expect(request.headers['Content-Type']).toBeUndefined()
})
