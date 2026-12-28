<script setup>
defineProps({ message: { type: Object, required: true }, mine: Boolean, showTime: { type: Boolean, default: true } })
</script>

<template>
  <article class="message" :class="{ mine, system: message.msgType === 'system_notice', 'risk-notice': message.riskNotice, 'time-hidden': !showTime }">
    <small v-if="showTime">{{ message.msgType === 'system_notice' ? new Date(message.createdAt).toLocaleString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' }) : `${mine ? '我' : '对方'} · ${new Date(message.createdAt).toLocaleString('zh-CN')}` }}</small>
    <p>{{ message.content }}</p>
  </article>
</template>

<style scoped>
.message { display: flex; flex-direction: column; align-items: flex-start; margin: 16px 0; }
.message.system { align-items:center; text-align:center; margin: 5px 0; gap: 0; line-height:18px; }
.message.system small { color:#a8b1bf; font-size:10px; font-weight:400; line-height:14px; }
.message.system p { margin:0; padding:0; border:0; border-radius:0; box-shadow:none; background:transparent; color:#64748b; font-size:12px; font-weight:400; line-height:18px; max-width:90%; }
.message.system.risk-notice p { background:#fffbeb; color:#92400e; border:1px solid #fde68a; border-radius:8px; padding:6px 10px; }
.message.mine { align-items: flex-end; }
small { font-size: 11px; color: #64748b; }
p { margin: 7px 0 0; padding: 12px 16px; border-radius: 15px; background: #f1f5f9; color: #26344a; max-width: 85%; white-space: pre-wrap; overflow-wrap: anywhere; font-size: 14px; line-height: 1.7; }
.mine p { background: #4f46e5; color: white; }
</style>
