<script setup>
defineProps({ message: { type: Object, required: true }, mine: Boolean })
</script>

<template>
  <article class="message" :class="{ mine, system: message.msgType === 'system_notice' }">
    <small>{{ message.msgType === 'system_notice' ? '系统通知' : (mine ? '我' : '对方') }} · {{ new Date(message.createdAt).toLocaleString('zh-CN') }}</small>
    <p>{{ message.content }}</p>
  </article>
</template>

<style scoped>
.message { display: flex; flex-direction: column; align-items: flex-start; margin: 16px 0; }
.message.system { align-items:center; text-align:center; }
.message.system p { background:#fef3c7; color:#78350f; font-size:12px; }
.message.mine { align-items: flex-end; }
small { font-size: 11px; color: #64748b; }
p { margin: 7px 0 0; padding: 12px 16px; border-radius: 15px; background: #f1f5f9; color: #26344a; max-width: 85%; white-space: pre-wrap; overflow-wrap: anywhere; font-size: 14px; line-height: 1.7; }
.mine p { background: #4f46e5; color: white; }
</style>
