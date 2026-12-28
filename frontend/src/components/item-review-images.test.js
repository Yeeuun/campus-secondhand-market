import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { afterEach, test, expect, vi } from 'vitest'
import ItemDetail from '../views/items/ItemDetail.vue'
import { getItem } from '../api/m02/index.js'
vi.mock('vue-router', () => ({ useRoute: () => ({ params: { id: 10 } }), useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../api/m02/index.js', () => ({ getItem: vi.fn(), addFavorite: vi.fn(), removeFavorite: vi.fn(), changeItemStatus: vi.fn(), getConversationEligibility: vi.fn().mockResolvedValue({}), listRelatedItems: vi.fn().mockResolvedValue([]) }))
vi.mock('../api/m01/index.js', () => ({ getMe: vi.fn().mockResolvedValue({ userId: 1 }) }))
vi.mock('../composables/useAiAvailability.js', () => ({ useAiAvailability: () => ({ canShow: false, canUse: false }) }))
enableAutoUnmount(afterEach)
afterEach(() => vi.clearAllMocks())

test('item detail renders safe review images and links to the original, while hiding invalid paths', async () => {
  getItem.mockResolvedValue({ id: 10, sellerId: 2, status: 'on_sale', condition: 2, title: 'Book',
    images: [], reviewsAvailable: true, reviews: [{ reviewerNickname: 'Buyer', level: 'good', content: 'As described',
      images: ['/uploads/202612/review.png', 'https://example.com/private.png', '/uploads/../private.png'] }] })
  const wrapper = mount(ItemDetail, { global: { stubs: { RouterLink: true, CreditBadge: true, AiCustomerDialog: true } } })
  await flushPromises()
  const images = wrapper.findAll('.b-review img')
  expect(images).toHaveLength(1)
  expect(images[0].attributes('src')).toBe('/uploads/202612/review.png')
  expect(wrapper.get('.b-review a').attributes('href')).toBe('/uploads/202612/review.png')
  expect(wrapper.get('.b-review a').attributes('rel')).toContain('noopener')
})

test('text-only and default reviews do not render empty image containers', async () => {
  getItem.mockResolvedValue({ id: 10, sellerId: 2, status: 'on_sale', condition: 2, images: [],
    reviewsAvailable: true, reviews: [{ level: 'good', content: '', autoDefault: true, images: [] }] })
  const wrapper = mount(ItemDetail, { global: { stubs: { RouterLink: true, CreditBadge: true, AiCustomerDialog: true } } })
  await flushPromises()
  expect(wrapper.text()).toContain('系统默认好评')
  expect(wrapper.find('.b-review-images').exists()).toBe(false)
})
