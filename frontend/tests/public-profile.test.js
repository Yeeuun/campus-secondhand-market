import test from 'node:test'
import assert from 'node:assert/strict'
import { profileMenu, isOwnProfile, userReportLocation, reviewLevelLabel, reviewImages, reviewTime } from '../src/utils/publicProfile.js'

test('profile sidebar connects each shortcut to its real route with an icon', () => {
  const menu = profileMenu(42)
  assert.deepEqual(menu.map(entry => entry.to), ['/me', '/profiles/42', '/me/credit', '/orders', '/my/items', '/my/wanted', '/my/favorites', '/me/subscriptions', '/me/blocks'])
  assert.deepEqual(menu.map(entry => entry.icon), ['user', 'globe', 'award', 'order', 'package', 'book', 'heart', 'mail', 'shield'])
})

test('own profile is identified by ID and other-user reports target the profile ID', () => {
  assert.equal(isOwnProfile(42, '42'), true)
  assert.equal(isOwnProfile(42, 43), false)
  assert.equal(isOwnProfile(null, null), false)
  assert.deepEqual(userReportLocation(43), { path: '/reports/new', query: { targetType: 'user', targetId: '43' } })
})

test('review levels, empty data and safe uploaded images are handled', () => {
  assert.deepEqual(['good', 'medium', 'bad'].map(reviewLevelLabel), ['好评', '中评', '差评'])
  assert.equal(reviewLevelLabel(null), '评价等级未知')
  assert.deepEqual(reviewImages(null), [])
  assert.deepEqual(reviewImages(['/uploads/202612/a.png', 'https://example.org/a.png', '/uploads/../a.png']), ['/uploads/202612/a.png'])
  assert.match(reviewTime('2026-12-13T19:35:40'), /19:35/)
  assert.equal(reviewTime(null), '评价时间暂未提供')
})
