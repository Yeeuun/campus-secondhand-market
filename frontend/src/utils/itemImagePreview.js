/**
 * 商品详情大图预览的纯逻辑：索引环绕、可预览判定、键位映射。
 * 抽出来是为了脱离组件单测（详情页本身依赖接口与路由，不便直接挂载）。
 */

/** 合法图片地址：站内相对路径或 http(s)，排除空值与非字符串，避免把 "javascript:" 之类塞进 <img>。 */
export function canPreviewImage(url) {
  if (typeof url !== 'string') return false
  const value = url.trim()
  if (!value) return false
  return /^https?:\/\//i.test(value) || /^\/(?!\/)/.test(value)
}

/** 在 0..length-1 之间环绕取值；长度非法时固定返回 0，保证不会出现越界下标。 */
export function stepImageIndex(index, delta, length) {
  if (!Number.isInteger(length) || length <= 0) return 0
  const current = Number.isInteger(index) ? index : 0
  const step = Number.isInteger(delta) ? delta : 0
  return ((current + step) % length + length) % length
}

/** 展示用页码：始终落在 1..length 之间（越界下标夹到边界，而不是首尾环绕）。 */
export function imagePosition(index, length) {
  const safeLength = Number.isInteger(length) && length > 0 ? length : 0
  if (!safeLength) return { current: 0, total: 0 }
  const raw = Number.isInteger(index) ? index + 1 : 1
  return { current: Math.min(Math.max(raw, 1), safeLength), total: safeLength }
}

/** 键位映射：返回 'close' / 'prev' / 'next'，其余按键返回 null（不拦截，交给页面本身）。 */
export function resolvePreviewKey(key) {
  if (key === 'Escape' || key === 'Esc') return 'close'
  if (key === 'ArrowLeft' || key === 'Left') return 'prev'
  if (key === 'ArrowRight' || key === 'Right') return 'next'
  return null
}

/** 多图时预览层底部提示；单图只提示关闭方式。 */
export function previewHint(index, length) {
  const { current, total } = imagePosition(index, length)
  if (!total) return '点击空白处或按 Esc 关闭'
  if (total === 1) return '点击空白处或按 Esc 关闭'
  return `${current}/${total} · 左右方向键切换 · 点击空白处或按 Esc 关闭`
}