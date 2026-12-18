/** targetId wins when present; reject duplicate/array query parameters instead of coercing them. */
export function reportTarget(query) {
  const type = query.targetType ?? (query.itemId != null ? 'item' : undefined)
  const raw = query.targetId ?? query.itemId
  const id = typeof raw === 'string' && /^[1-9]\d*$/.test(raw) ? Number(raw) : NaN
  return { type, id, valid: ['item', 'user', 'order'].includes(type) && Number.isSafeInteger(id) && id > 0 }
}
