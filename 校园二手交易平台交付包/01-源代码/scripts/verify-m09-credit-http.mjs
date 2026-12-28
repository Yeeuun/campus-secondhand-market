import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { createHash, randomUUID } from 'node:crypto'
import { readFileSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

// Append synthetic fixtures only to the existing, dedicated local acceptance database.
const root = fileURLToPath(new URL('../', import.meta.url))
const database = 'campus_market_m07_http'
const base = 'http://127.0.0.1:8080/api/v1'
const mysql = process.env.M09_MYSQL_CLIENT || 'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe'
function sql(statement) {
  return execFileSync(mysql, ['--protocol=TCP', '--host=127.0.0.1', '--port=33080', '--user=root',
    `--database=${database}`, '--default-character-set=utf8mb4', '--batch', '--skip-column-names',
    '--execute', statement], { cwd: root, encoding: 'utf8' }).trim()
}
assert.equal(sql('SELECT DATABASE()'), database)
assert.match(sql("SELECT CHECK_CLAUSE FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE() AND CONSTRAINT_NAME='ck_credit_reason'"), /no_show_penalty/)

class Session {
  cookie = ''
  csrf = ''
  header = 'X-CSRF-TOKEN'
  async request(method, route, body, expected = 200) {
    const headers = {}
    if (this.cookie) headers.Cookie = this.cookie
    if (this.csrf) headers[this.header] = this.csrf
    if (body !== undefined) headers['Content-Type'] = 'application/json'
    const response = await fetch(base + route, { method, headers,
      body: body === undefined ? undefined : JSON.stringify(body), signal: AbortSignal.timeout(15000) })
    for (const value of response.headers.getSetCookie()) {
      if (value.startsWith('JSESSIONID=')) this.cookie = value.split(';')[0]
    }
    const result = await response.json()
    assert.equal(response.status, expected, `${method} ${route}: ${JSON.stringify(result)}`)
    return result.data
  }
  async refreshCsrf() {
    const token = await this.request('GET', '/auth/csrf')
    this.csrf = token.token
    this.header = token.headerName
  }
  async login(email) {
    await this.refreshCsrf()
    await this.request('POST', '/auth/code', { email })
    const name = createHash('sha256').update(email).digest('hex')
    const mail = readFileSync(path.join(root, 'backend/target/m01-mailbox', `${name}.txt`), 'utf8')
    const code = /^Code: (\d{6})$/m.exec(mail)?.[1]
    assert.ok(code, 'Development mailbox code missing')
    const profile = await this.request('POST', '/auth/login', { email, code })
    this.csrf = ''
    await this.refreshCsrf()
    return profile.userId ?? profile.id
  }
}

const tag = randomUUID().replaceAll('-', '').slice(0, 12)
const reporter = new Session(), seller = new Session(), admin = new Session()
const reporterId = await reporter.login(`m09-${tag}-buyer@mail.szpu.edu.cn`)
const sellerId = await seller.login(`m09-${tag}-seller@mail.szpu.edu.cn`)
const adminId = await admin.login(`m09-${tag}-admin@mail.szpu.edu.cn`)
assert.ok([reporterId, sellerId, adminId].every(id => Number.isSafeInteger(id) && id > 0))
// Grant only the freshly created acceptance identity administrator status.
sql(`UPDATE user SET role='admin' WHERE id=${adminId}`)
const category = Number(sql('SELECT id FROM category ORDER BY id LIMIT 1'))
assert.ok(category > 0)
const cases = []
let expectedScore = 100
for (const [categoryCode, deduction] of [['false_information', 10], ['offsite_fraud', 20], ['no_show', 10], ['other', 0]]) {
  const itemId = Number(sql(`INSERT INTO item(seller_id,category_id,title,price,\`condition\`,status,audit_status)
    VALUES(${sellerId},${category},'M09 ${tag} ${categoryCode}',25,2,'on_sale','approved'); SELECT LAST_INSERT_ID();`))
  let orderId
  if (categoryCode === 'no_show') {
    orderId = Number(sql(`INSERT INTO trade_order(item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,
      buyer_id,seller_id,status,appoint_time,appoint_place,completed_at)
      VALUES(${itemId},'M09 acceptance',25,'',${reporterId},${sellerId},'completed',NOW(),'campus',NOW()); SELECT LAST_INSERT_ID();`))
  }
  const body = { targetType: 'item', targetId: itemId, reason: categoryCode,
    description: 'M09 V2.7 本地真实接口验收合成记录', ...(orderId ? { orderId } : {}) }
  const report = await reporter.request('POST', '/reports', body, 201)
  const duplicate = await reporter.request('POST', '/reports', body, 201)
  assert.equal(duplicate.id, report.id)
  assert.equal(duplicate.duplicate, true)
  const decisionBody = { decision: deduction ? 'uphold' : 'reject',
    action: deduction ? 'force_off_shelf_item' : 'none', reason: 'M09 V2.7 本地合成数据裁决验收' }
  await admin.request('POST', `/admin/reports/${report.id}/decision`, decisionBody)
  expectedScore -= deduction
  const summary = await seller.request('GET', `/users/${sellerId}/credit`)
  assert.equal(summary.score, expectedScore)
  const raw = sql(`SELECT delta,balance,requested_delta,reason_type FROM credit_score_log WHERE source_type='report' AND ref_id=${report.id}`)
  if (deduction) {
    const reason = categoryCode === 'no_show' ? 'no_show_penalty' : 'violation_penalty'
    assert.equal(raw, `${-deduction}\t${expectedScore}\t${-deduction}\t${reason}`)
    assert.equal(sql(`SELECT status FROM item WHERE id=${itemId}`), 'off_shelf')
  } else {
    assert.equal(raw, '')
    assert.equal(sql(`SELECT status FROM item WHERE id=${itemId}`), 'on_sale')
  }
  await admin.request('POST', `/admin/reports/${report.id}/decision`, decisionBody, 409)
  assert.equal((await seller.request('GET', `/users/${sellerId}/credit`)).score, expectedScore)
  assert.equal(sql(`SELECT COUNT(*) FROM audit_log WHERE target_type='report' AND target_id=${report.id}`), '1')
  cases.push({ category: categoryCode, itemId, reportId: report.id, orderId,
    decision: decisionBody.decision, deduction, score: summary.score,
    duplicateMerged: true, repeatDecisionStatus: 409,
    ledger: raw ? raw.split('\t') : [], status: sql(`SELECT status FROM report WHERE id=${report.id}`) })
}
const logs = await seller.request('GET', '/users/me/credit-logs?page=1&pageSize=100')
assert.equal(logs.total, 3)
assert.deepEqual(logs.items.map(entry => entry.delta), [-10, -20, -10])
assert.equal(Number(sql(`SELECT 100+SUM(delta) FROM credit_score_log WHERE user_id=${sellerId}`)), expectedScore)
const finalSummary = await seller.request('GET', `/users/${sellerId}/credit`)
assert.equal(finalSummary.label, '信用良好')
assert.equal(finalSummary.lowCredit, false)
const evidence = { verifiedAt: new Date().toISOString(), database, mysqlPort: 33080, backend: base,
  reporterId, sellerId, adminId, cases, finalSummary, creditLogs: logs,
  assertions: { realHttp: true, sessionAndCsrf: true, duplicateMerged: true, fixedPenalties: true,
    rejectionHasNoLedger: true, repeatDecisionDoesNotRescore: true, ledgerSumMatchesBalance: true } }
const output = path.join(root, 'backend/docs/M09-credit-v27-mysql-result.json')
writeFileSync(output, JSON.stringify(evidence, null, 2) + '\n', 'utf8')
console.log(JSON.stringify({ output, sellerId, finalScore: expectedScore, ledgerCount: logs.total, cases }, null, 2))
