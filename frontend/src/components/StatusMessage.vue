<script setup>
import AppIcon from './AppIcon.vue'
defineProps({ kind: { type: String, default: 'info' } })
</script>

<template>
  <div class="message" :class="kind" :role="kind === 'error' ? 'alert' : 'status'">
    <AppIcon :name="kind === 'success' ? 'check' : 'info'" :size="18" />
    <span><slot /></span>
  </div>
</template>

<style scoped>
.message { padding: 12px 14px; border-radius: 12px; display: flex; align-items: flex-start; gap: 8px; color: #425a84; background: #f0f5fd; font-size: 13px; line-height: 1.65; overflow-wrap: anywhere; }
.message svg { flex-shrink: 0; margin-top: 2px; }
.error { color: #b42335; background: #fff1f2; border: 1px solid #fecdd3; }
.success { color: #047857; background: #ecfdf5; border: 1px solid #bcebd9; }
</style>
