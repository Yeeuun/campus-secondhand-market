import { canonicalEmail } from '../utils/m01.js'

// Navigation survives; a full reload intentionally rechecks the server's cooldown.
const deadlines = new Map()
export function getCodeDeadline(email) { return deadlines.get(canonicalEmail(email)) || 0 }
export function startCodeCooldown(email, seconds = 60) {
  const now = Date.now()
  for (const [key, deadline] of deadlines) if (deadline <= now) deadlines.delete(key)
  deadlines.set(canonicalEmail(email), now + seconds * 1000)
}
