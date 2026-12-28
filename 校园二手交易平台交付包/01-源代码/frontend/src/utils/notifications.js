export const notificationItemRoute = entry =>
  entry?.refType === 'item' && Number.isSafeInteger(Number(entry.refId)) && Number(entry.refId) > 0
    ? `/items/${entry.refId}` : null

export const mergeNotificationPages = (previous, incoming) => {
  const known = new Set(previous.map(entry => entry.id))
  return [...previous, ...incoming.filter(entry => !known.has(entry.id))]
}
