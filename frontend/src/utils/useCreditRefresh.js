import { onMounted, onUnmounted } from 'vue'
import { subscribeCreditChanged } from './creditRefresh.js'

/** Local writes refresh immediately; server-side/other-session changes are checked on return
 * and every 30 seconds while visible. Unmounting removes all listeners and the timer.
 */
export function useCreditRefresh(userId, reload) {
  let unsubscribe, timer
  const refreshVisible = () => { if (document.visibilityState === 'visible') reload() }
  onMounted(() => {
    unsubscribe = subscribeCreditChanged(id => {
      if (id == null || Number(id) === Number(userId())) reload()
    })
    window.addEventListener('focus', refreshVisible)
    document.addEventListener('visibilitychange', refreshVisible)
    timer = window.setInterval(refreshVisible, 30000)
  })
  onUnmounted(() => {
    unsubscribe?.()
    window.clearInterval(timer)
    window.removeEventListener('focus', refreshVisible)
    document.removeEventListener('visibilitychange', refreshVisible)
  })
}
