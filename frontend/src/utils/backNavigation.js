/**
 * 返回导航的共用判断。
 * 举报页（/reports/new）是“弹层式”子页面，历史里若压着它，
 * 目标页点「返回上一页」就会被送回举报页，形成举报页 ↔ 目标页的循环。
 */
const REPORT_ENTRY = /^\/reports(?:\/|\?|#|$)/

export function isReportEntry(path) {
  return REPORT_ENTRY.test(String(path || ''))
}

/** 只有当历史里上一页存在且不是举报页时，才允许 router.back()。 */
export function canGoBack(previousPath) {
  return typeof previousPath === 'string' && /^\/(?![\/\\])[^\\\u0000-\u001f]*$/.test(previousPath) && !isReportEntry(previousPath)
}
