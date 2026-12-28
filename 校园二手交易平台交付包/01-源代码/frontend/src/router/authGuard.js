/** Resolve authentication before a protected route can mount or request its data. */
export function createAuthGuard(restoreSession, session) {
  return async to => {
    await restoreSession()
    if (session.phase === 'error') return true
    if (to.meta.requiresAuth && !session.user) return { name: 'login', query: { redirect: to.fullPath } }
    if (to.name === 'login' && session.user) return { name: 'me' }
  }
}
