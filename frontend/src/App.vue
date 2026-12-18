<script setup>
import { useRoute, useRouter } from 'vue-router'
import { session, restoreSession } from './state/session.js'
import AppHeader from './components/AppHeader.vue'
import AppIcon from './components/AppIcon.vue'
const router = useRouter()
const route = useRoute()
async function retry() {
  await restoreSession(true)
  if (session.phase === 'ready') await router.replace(session.user ? '/me' : '/login')
}
</script>
<template>
  <div class="m01-shell">
    <AppHeader v-if="session.user" />
    <main v-if="session.phase === 'idle' || session.phase === 'loading'" class="connection" aria-live="polite">
      <span class="m01-spinner large"></span><h1>正在确认登录状态</h1><p>正在与校园集市连接，请稍候。</p>
    </main>
    <main v-else-if="session.phase === 'error'" class="connection">
      <AppIcon name="info" :size="36" /><h1>暂时无法连接</h1><p role="alert">{{ session.error }}</p>
      <button class="m01-button primary" @click="retry"><AppIcon name="refresh" :size="17" /> 重试连接</button>
    </main>
    <RouterView v-else-if="session.user || route.name === 'login'" />
    <main v-else class="connection" aria-live="polite"><span class="m01-spinner large"></span><p>正在前往登录界面…</p></main>
    <footer class="footer">校园集市 <span>·</span> 让闲置流转，让校园更有温度</footer>
  </div>
</template>
<style scoped>
:global(body){margin:0}.m01-shell{min-height:100dvh;display:flex;flex-direction:column;font-family:Inter,-apple-system,BlinkMacSystemFont,'PingFang SC','Microsoft YaHei',sans-serif;background:#f6f7fb;color:#0f172a;-webkit-font-smoothing:antialiased}.m01-shell :deep(*){box-sizing:border-box}.m01-shell :deep(button){font-family:inherit}.m01-shell :deep(input){font:inherit}.m01-shell :deep(button),.m01-shell :deep(a),.m01-shell :deep(label[for='avatar-file']){-webkit-tap-highlight-color:transparent}.m01-shell :deep(button){cursor:pointer}.m01-shell :deep(button:disabled){cursor:not-allowed}.m01-shell :deep(:focus-visible){outline:3px solid #818cf8;outline-offset:4px}.m01-shell :deep(.m01-button){border:1px solid #dce2ec;min-height:44px;padding:11px 20px;border-radius:12px;background:white;color:#475569;display:inline-flex;justify-content:center;align-items:center;gap:9px;font-size:14px;font-weight:600;text-decoration:none;transition:background .18s,border-color .18s,box-shadow .18s,filter .18s}.m01-shell :deep(.m01-button:hover:not(:disabled):not(.login-button):not(.primary)){background:#f1f5ff;border-color:#bec9ef}.m01-shell :deep(.m01-button.primary){border-color:transparent;color:white;background:linear-gradient(100deg,#4f46e5,#2563eb);box-shadow:0 4px 12px #4f46e51f}.m01-shell :deep(.m01-input){border:1px solid #dce2ec;border-radius:12px;background:#f8fafc;min-height:48px;padding:12px 14px;width:100%;min-width:0;color:#17213b;font-size:14px}.m01-shell :deep(.m01-spinner){display:inline-block;width:16px;height:16px;flex-shrink:0;border:2px solid currentColor;border-right-color:transparent;border-radius:50%;animation:spin .8s linear infinite}.connection{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center;padding:64px 24px;gap:14px;color:#53637d}.footer{margin-top:auto;color:#65738a;font-size:11px;padding:24px;text-align:center}.footer span{margin:0 6px}@keyframes spin{to{transform:rotate(360deg)}}

.m01-shell :deep(.m01-button.primary:hover:not(:disabled):not(.login-button)){filter:brightness(.94);box-shadow:0 4px 14px #4f46e535}
</style>
