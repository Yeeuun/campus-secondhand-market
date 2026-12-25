<script setup>
import { ref, watch, onUnmounted } from 'vue'
import { session } from '../state/session.js'
import { conversations } from '../api/m05/index.js'
import { startPolling } from '../utils/messages.js'
import { onConversationRead } from '../utils/messageUnread.js'
const unread = ref(0)
let stop = () => {}, generation = 0, request = 0
let unsubscribe = () => {}
watch(() => session.user?.userId, id => {
  stop(); unsubscribe(); unread.value = 0
  const current = ++generation
  if (!id) return
  async function update() {
    const selected = ++request
    try { const data = await conversations({ limit: 1 }); if (current === generation && selected === request) unread.value = data.totalUnread }
    catch { /* Login expiration is handled by the shared M01 request layer. */ }
  }
  unsubscribe = onConversationRead(window, update)
  update(); stop = startPolling(update, () => !document.hidden, 15000)
}, { immediate: true })
onUnmounted(() => { generation++; stop(); unsubscribe() })
</script>
<template><span v-if="unread" class="badge" :aria-label="`${unread} 条未读消息`">{{ unread > 99 ? '99+' : unread }}</span></template>
<style scoped>.badge { background: #e11d48; color: white; border-radius: 12px; padding: 2px 6px; font-size: 10px; margin-left: 4px; }</style>
