import test from 'node:test'
import assert from 'node:assert/strict'
import { isReportEntry, canGoBack } from '../src/utils/backNavigation.js'
import { userReportLocation } from '../src/utils/publicProfile.js'
import { reportReturnTarget } from '../src/utils/dPresentation.js'

test('report entries are never used as a back target', () => {
  assert.equal(isReportEntry('/reports/new'), true)
  assert.equal(isReportEntry('/reports/new?targetType=user&targetId=43'), true)
  assert.equal(isReportEntry('/reports'), true)
  assert.equal(isReportEntry('/profiles/43'), false)
  assert.equal(isReportEntry('/items/1001'), false)
  assert.equal(isReportEntry('/reporters'), false)
  assert.equal(isReportEntry(''), false)
  assert.equal(isReportEntry(undefined), false)
})

test('history back is only allowed when the previous entry is a real page', () => {
  assert.equal(canGoBack('/profiles/43'), true)
  assert.equal(canGoBack('/items/1001'), true)
  assert.equal(canGoBack('/reports/new?returnTo=%2Fprofiles%2F43'), false)
  assert.equal(canGoBack(''), false)
  assert.equal(canGoBack(null), false)
  assert.equal(canGoBack('//example.com'), false)
  assert.equal(canGoBack('/\\example.com'), false)
  assert.equal(canGoBack('/reports#new'), false)
})

test('profile report link carries the source profile path back to the report page', () => {
  assert.deepEqual(userReportLocation(43, '/profiles/43?fromConversation=7'), {
    path: '/reports/new',
    query: { targetType: 'user', targetId: '43', returnTo: '/profiles/43?fromConversation=7' },
  })
  assert.deepEqual(userReportLocation(43), { path: '/reports/new', query: { targetType: 'user', targetId: '43' } })
  assert.deepEqual(userReportLocation(43, 'https://evil.example/x'), {
    path: '/reports/new',
    query: { targetType: 'user', targetId: '43' },
  })
  assert.deepEqual(userReportLocation(43, '//evil.example/x'), {
    path: '/reports/new',
    query: { targetType: 'user', targetId: '43' },
  })
})

test('report page return target keeps the profile query string', () => {
  assert.deepEqual(reportReturnTarget({ targetType: 'user', targetId: '43', returnTo: '/profiles/43?fromConversation=7' }), {
    path: '/profiles/43?fromConversation=7',
    label: '返回用户主页',
  })
  assert.deepEqual(reportReturnTarget({ targetType: 'user', targetId: '43' }), {
    path: '/profiles/43',
    label: '返回用户主页',
  })
})
