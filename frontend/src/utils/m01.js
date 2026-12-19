export function canonicalEmail(value) {
  const email = value.trim()
  const at = email.indexOf('@')
  return at < 0 ? email : email.slice(0, at + 1) + email.slice(at + 1).toLowerCase()
}

export function emailError(value, domains = ['mail.szpu.edu.cn']) {
  const email = canonicalEmail(value)
  const parts = email.split('@')
  if (parts.length !== 2 || !parts[0] || email.length > 254) return '请输入完整的校园邮箱。'
  const [local, domain] = parts
  if (local.length > 64 || local.startsWith('.') || local.endsWith('.') || local.includes('..') || !/^[A-Za-z0-9!#$%&'*+/=?^_`{|}~.-]+$/.test(local)) {
    return '邮箱格式不正确，请检查后重试。'
  }
  if (!domains.includes(domain)) return `仅支持本校校园邮箱（@${domains.join('、@')}）。`
  return ''
}

export function nicknameError(value) {
  const nickname = value.trim()
  if (!nickname || [...nickname].length > 64 || /[\u0000-\u001f\u007f-\u009f]/.test(nickname)) return '昵称须为 1–64 个字符，且不能包含控制字符。'
  return ''
}

export function avatarError(file) {
  if (!file || !['image/jpeg', 'image/png'].includes(file.type) || !/\.(jpe?g|png)$/i.test(file.name)) return '请选择 JPEG 或 PNG 图片。'
  if (file.size === 0 || file.size > 2 * 1024 * 1024) return '头像不能为空，且不能超过 2 MiB。'
  return ''
}

export function remainingSeconds(deadline, now = Date.now()) {
  return Math.max(0, Math.ceil((deadline - now) / 1000))
}

export function safeRedirect(value) {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//') || value.includes('\\') || value.length > 2048) return '/me'
  try {
    const target = new URL(value, 'http://127.0.0.1')
    if (target.origin !== 'http://127.0.0.1' || target.hash) return '/me'
    const path = target.pathname
    if (!/^\/(?:me(?:\/blocks)?|messages|orders|items(?:\/(?:publish|[1-9]\d*))?|my\/(?:items|favorites)|profiles\/[1-9]\d*)$/.test(path)) return '/me'
    const pairs = [...target.searchParams]
    const positiveId = v => /^[1-9]\d*$/.test(v)
    if (path === '/messages' && !pairs.every(([k, v]) => ['itemId', 'conversation'].includes(k) && positiveId(v))) return '/me'
    if (path === '/orders' && !pairs.every(([k, v]) => k === 'itemId' && positiveId(v))) return '/me'
    if (path === '/items/publish' && !pairs.every(([k, v]) => k === 'id' && positiveId(v))) return '/me'
    if (/^\/profiles\//.test(path) && !pairs.every(([k, v]) => k === 'fromConversation' && positiveId(v))) return '/me'
    if (!['/messages', '/orders', '/items', '/items/publish'].includes(path) && !/^\/profiles\//.test(path) && pairs.length) return '/me'
    return path + target.search
  } catch { return '/me' }
}

export function formatDate(value) {
  if (!value || Number.isNaN(new Date(value).getTime())) return '暂未提供'
  return new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', timeZone: 'Asia/Shanghai' }).format(new Date(value))
}
