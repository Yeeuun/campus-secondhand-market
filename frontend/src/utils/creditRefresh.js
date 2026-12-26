const listeners = new Set()

/** Notify after a successful write has committed. No account data is cached here. */
export function notifyCreditChanged(userId) {
  for (const listener of [...listeners]) listener(userId)
}

export function subscribeCreditChanged(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
