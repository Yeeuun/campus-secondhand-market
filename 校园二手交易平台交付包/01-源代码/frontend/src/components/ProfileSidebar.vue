<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { session, signOut } from '../state/session.js'
import { profileMenu } from '../utils/publicProfile.js'
import AppIcon from './AppIcon.vue'
import UserAvatar from './UserAvatar.vue'
import StatusMessage from './StatusMessage.vue'
const router = useRouter()
const leaving = ref(false)
const error = ref('')
async function logout() {
  if (leaving.value) return
  leaving.value = true; error.value = ''
  try { await signOut(); await router.replace('/login') }
  catch (failure) { error.value = failure.message }
  finally { leaving.value = false }
}
</script>

<template>
  <aside v-if="session.user" class="sidebar" aria-label="个人中心">
    <div class="identity">
      <UserAvatar :url="session.user.avatarUrl" :nickname="session.user.nickname" :size="54" />
      <h2>{{ session.user.nickname }}</h2>
      <p v-if="session.user.email">{{ session.user.email }}</p>
      <p v-else>校园邮箱认证用户</p>
    </div>
    <nav class="menu" aria-label="资料菜单">
      <RouterLink v-for="entry in profileMenu(session.user.userId)" :key="entry.to" :to="entry.to" class="sidebar-entry">
        <AppIcon :name="entry.icon" :size="18" /><span>{{ entry.label }}</span><span class="menu-arrow" aria-hidden="true">›</span>
      </RouterLink>
    </nav>
    <div class="sidebar-bottom">
      <StatusMessage v-if="error" kind="error">{{ error }}</StatusMessage>
      <button class="sidebar-entry logout-button" :disabled="leaving" @click="logout"><span v-if="leaving" class="m01-spinner"></span><AppIcon v-else name="logout" :size="18" /><span>{{ leaving ? '正在退出' : '退出登录' }}</span><span class="menu-arrow" aria-hidden="true">›</span></button>
    </div>
  </aside>
</template>

<style scoped>
.sidebar { border: 1px solid #e3e8f1; border-radius: 23px; background: white; overflow: hidden; box-shadow: 0 3px 10px #253b6404; }
.identity { background: linear-gradient(130deg,#4f46e5,#2563eb 65%,#0aa6d1); color: white; padding: 28px 24px 22px; }
.identity h2 { font-size: 17px; margin: 15px 0 5px; line-height: 1.6; overflow-wrap: anywhere; }
.identity p { color: #e0edff; font-size: 11px; margin: 0 0 20px; overflow-wrap: anywhere; }
.menu { display: flex; flex-direction: column; gap: 5px; padding: 16px 12px; }
.sidebar .sidebar-entry { display: flex; align-items: center; gap: 10px; text-decoration: none; color: #53627b; font-family: inherit; font-size: 13px; font-weight: 400; line-height: 20px; padding: 13px 14px; border-radius: 12px; transition: background .18s, color .18s; }
.sidebar-entry :deep(svg) { flex: 0 0 18px; }
.sidebar-entry:hover:not(:disabled) { background: #f5f7fd; color: #4338ca; }
.sidebar-entry:focus-visible { outline: 2px solid #818cf8; outline-offset: 2px; }
.sidebar-bottom p { font-size:12px; color:#64748b; }
.menu a.router-link-active { background: #eef2ff; color: #4338ca; }
.menu-arrow { margin-left: auto; font-size: 18px; color: #8c9aba; }
.sidebar-bottom { padding: 0 12px 16px; }
.logout-button { border: 0; background: white; width: 100%; text-align: left; }
.logout-button:disabled { opacity: .6; }
@media (max-width: 760px) { .identity { padding: 22px; } .identity h2 { display: inline; margin-left: 13px; vertical-align: middle; } .identity p { margin-top: 12px; margin-bottom: 14px; } .menu { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px; padding: 12px; } .menu a { justify-content: flex-start; padding: 10px 8px; gap: 6px; } .menu a span { white-space: nowrap; } .menu-arrow { display: none; } .logout-button { justify-content: center; } }
</style>
