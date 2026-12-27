import { chromium } from '../../../admin-frontend/node_modules/playwright/index.mjs'
import assert from 'node:assert/strict'
import { writeFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'

// Browser interaction tests with controlled API responses, not MySQL end-to-end acceptance.
const out = new URL('./', import.meta.url)
const browser = await chromium.launch({ channel: 'chrome', headless: true })
const results = []
const writes = []
let identity = 'admin'
let aiUnavailable = false
const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } })
page.setDefaultTimeout(7000)
const errors = []
page.on('pageerror', error => errors.push(error.message))
await page.route('**/api/v1/**', async route => {
  const req = route.request()
  const path = new URL(req.url()).pathname.replace('/api/v1', '')
  const method = req.method()
  let data = null, status = 200, code = 'OK', message = '操作成功'
  if (method !== 'GET') {
    writes.push({ path, method, body: req.postDataJSON(), csrf: req.headers()['x-csrf-token'] })
    data = { id: 1, score: 100 }
  } else if (path === '/users/me') {
    if (identity === 'anonymous') { status = 401; code = 'SESSION_EXPIRED' }
    else data = { id: 1, role: identity, status: 'active' }
  } else if (path === '/auth/csrf') data = { token: 'e27-ui-csrf' }
  else if (path === '/admin/summary') data = { pendingProducts: 1, pendingReports: 1, activeCategories: 1, restrictedUsers: 0 }
  else if (path === '/admin/items/audit') data = [{ id: 10, title: 'E27 测试教材', categoryId: 1, seller: '测试卖家', price: 10, status: 'on_sale', auditStatus: 'pending', createdAt: '2026-12-24', detail: '合成数据' }]
  else if (path === '/admin/reports') data = [{ id: 20, targetId: 10, targetType: 'item', target: '商品 #10', reporter: '测试买家', reason: 'false_information', description: '合成举报', status: 'pending', createdAt: '2026-12-24' }]
  else if (path === '/admin/categories') data = [{ id: 1, name: '教材', enabled: true, parentId: null, sortOrder: 1, level: 1 }]
  else if (path === '/admin/users') data = [{ id: 2, nickname: '测试卖家', email: 'fixture@example.invalid', status: 'active', role: 'user' }]
  else if (path === '/admin/audit-logs') data = { items: [], page: 1, size: 20, total: 0 }
  else if (path === '/admin/ai-audits') {
    if (aiUnavailable) { status = 503; code = 'AI_AUDIT_SCHEMA_MISSING'; message = '测试环境缺少 AI 审核表，请完成迁移' }
    else data = [{ id: 30, targetType: 'conversation', targetId: 40, riskLevel: 'high', riskPoints: '站外先付款', summary: '合成风险摘要', suggestion: 'review_conversation', status: 'success', createdAt: '2026-12-24' }]
  } else if (path === '/admin/reviews/90') data = { id: 90, orderId: 3, content: '合成恶意评价', isHidden: false }
  else { status = 404; code = 'FIXTURE_NOT_FOUND'; message = path }
  await route.fulfill({ status, contentType: 'application/json', body: JSON.stringify({ code, message, data }) })
})
async function check(name, fn) {
  try { await fn(); results.push({ name, status: 'PASS' }) }
  catch (error) { results.push({ name, status: 'FAIL', error: error.message }) }
}
async function nav(label) { await page.locator('nav').getByRole('button', { name: label, exact: false }).click() }
try {
  await page.goto('http://127.0.0.1:5174/')
  await check('UI-01 管理员工作台与八个导航入口', async () => {
    await page.getByRole('heading', { name: '你好，管理员' }).waitFor()
    assert.equal(await page.locator('nav button').count(), 8)
  })
  await check('UI-02 举报处置理由必填，提交动作与 CSRF 正确', async () => {
    await nav('举报处置'); await page.getByRole('button', { name: '成立并处置', exact: true }).click()
    const before = writes.length
    await page.getByRole('button', { name: '确认提交', exact: true }).click()
    assert.equal(writes.length, before)
    await page.getByRole('dialog').locator('textarea').fill('E27 人工核实')
    await page.getByRole('button', { name: '确认提交', exact: true }).click()
    await page.getByRole('dialog').waitFor({ state: 'hidden' })
    const request = writes.find(x => x.path === '/admin/reports/20/decision')
    assert.equal(request.body.action, 'force_off_shelf_item'); assert.equal(request.csrf, 'e27-ui-csrf')
  })
  await check('UI-03 风险队列显示摘要并提交人工复核', async () => {
    await nav('AI 审核队列'); await page.getByText('合成风险摘要', { exact: true }).waitFor()
    await page.getByRole('button', { name: '复核预警', exact: true }).click()
    await page.locator('.ai-review-form textarea').fill('E27 人工复核')
    await page.getByRole('button', { name: '提交复核', exact: true }).click()
    await page.waitForFunction(() => !document.querySelector('.ai-review-form'))
    assert.equal(writes.find(x => x.path === '/admin/ai-audits/30/review').body.decision, 'confirmed')
  })
  await check('UI-04 评价查询核对后才能隐藏重算', async () => {
    await nav('内容治理')
    await page.locator('input[inputmode="numeric"]').fill('90')
    await page.getByRole('button', { name: '查询记录', exact: true }).click()
    await page.getByText('合成恶意评价', { exact: true }).waitFor()
    const submit = page.getByRole('button', { name: '隐藏评价并重算信誉', exact: true })
    assert.equal(await submit.isDisabled(), true)
    await page.locator('.ai-review-form textarea').fill('E27 恶意评价已核实')
    await submit.click()
    await page.waitForFunction(() => document.querySelectorAll('.ai-review-form').length === 1)
    assert.equal(writes.find(x => x.path === '/admin/reviews/90/hide').method, 'PUT')
  })
  await check('UI-05 分类、用户治理和只读日志可导航', async () => {
    for (const name of ['分类管理', '用户治理', '审计日志']) {
      await nav(name); await page.getByRole('heading', { level: 1, name, exact: true }).waitFor()
    }
    assert.equal(await page.locator('textarea').count(), 0)
  })
  await check('UI-06 AI 队列缺表显示可理解的错误且页面可操作', async () => {
    aiUnavailable = true; await nav('AI 审核队列')
    await page.getByText('测试环境缺少 AI 审核表，请完成迁移', { exact: true }).waitFor()
    await page.screenshot({ path: fileURLToPath(new URL('ui-ai-degraded.png', out)), fullPage: true })
    await nav('商品审核'); await page.getByText('E27 测试教材', { exact: true }).waitFor()
  })
  await check('UI-07 普通用户无后台入口', async () => {
    identity = 'user'; await page.reload(); await page.waitForFunction(() => !document.querySelector('nav'))
    assert.match(await page.locator('body').innerText(), /管理员|权限/)
  })
  await check('UI-08 未登录提供登录入口', async () => {
    identity = 'anonymous'; await page.reload(); await page.waitForFunction(() => !document.querySelector('nav'))
    await page.getByRole('link', { name: /登录/ }).waitFor()
  })
  await check('UI-09 全流程无 JavaScript 未捕获异常', async () => assert.deepEqual(errors, []))
} finally {
  await browser.close()
  await writeFile(new URL('ui-results.json', out), JSON.stringify({ environment: 'Chrome headless; HTTP API intercepted with synthetic fixtures', results, writes, pageErrors: errors }, null, 2))
  console.log(JSON.stringify(results, null, 2))
  if (results.some(x => x.status === 'FAIL')) process.exitCode = 1
}
