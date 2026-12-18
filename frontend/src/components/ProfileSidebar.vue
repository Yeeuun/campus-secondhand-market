<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { session, signOut } from '../state/session.js'
import AppIcon from './AppIcon.vue'
import UserAvatar from './UserAvatar.vue'
import StatusMessage from './StatusMessage.vue'
const router = useRouter()
const leaving = ref(false)
const error = ref('')
const pending = ref('')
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
      <RouterLink to="/me"><AppIcon name="user" :size="18" /> 个人资料 <span class="menu-arrow">›</span></RouterLink>
      <RouterLink :to="`/profiles/${session.user.userId}`"><AppIcon name="globe" :size="18" /> 我的公开主页 <span class="menu-arrow">›</span></RouterLink>
      <RouterLink to="/me/credit">我的信誉分 <span class="menu-arrow">›</span></RouterLink>
      <RouterLink to="/orders">我的订单 <span class="menu-arrow">›</span></RouterLink>
      <button v-for="item in ['我的发布','我的收藏']" :key="item" class="pending-link" @click="pending = `${item}功能尚未接入`">{{ item }} <span class="menu-arrow">›</span></button>
    </nav>
    <div class="sidebar-bottom">
      <p v-if="pending" role="status">{{ pending }}</p>
      <StatusMessage v-if="error" kind="error">{{ error }}</StatusMessage>
      <button class="logout-button" :disabled="leaving" @click="logout"><span v-if="leaving" class="m01-spinner"></span><AppIcon v-else name="logout" :size="17" />{{ leaving ? '正在退出' : '退出登录' }}</button>
    </div>
  </aside>
</template>

<style scoped>
.sidebar { border: 1px solid #e3e8f1; border-radius: 23px; background: white; overflow: hidden; box-shadow: 0 3px 10px #253b6404; }
.identity { background: linear-gradient(130deg,#4f46e5,#2563eb 65%,#0aa6d1); color: white; padding: 28px 24px 22px; }
.identity h2 { font-size: 17px; margin: 15px 0 5px; line-height: 1.6; overflow-wrap: anywhere; }
.identity p { color: #e0edff; font-size: 11px; margin: 0 0 20px; overflow-wrap: anywhere; }
.menu { display: flex; flex-direction: column; gap: 5px; padding: 16px 12px; }
.menu a { display: flex; align-items: center; gap: 10px; text-decoration: none; color: #53627b; font-size: 13px; padding: 13px 14px; border-radius: 12px; transition: background .18s; }
.menu a:hover { background: #f5f7fd; }
.pending-link { display:flex; align-items:center; color:#53627b; border:0; background:transparent; text-align:left; font:inherit; font-size:13px; padding:13px 14px; border-radius:12px; }.pending-link:hover { background:#f5f7fd; }.sidebar-bottom p { font-size:12px; color:#64748b; }
.menu a.router-link-active { background: #eef2ff; color: #4338ca; font-weight: 600; }
.menu-arrow { margin-left: auto; font-size: 18px; color: #8c9aba; }
.sidebar-bottom { padding: 4px 22px 20px; }
.logout-button { border: 0; border-top: 1px solid #edf0f5; padding: 17px 0 0; margin-top: 4px; display: flex; align-items: center; gap: 8px; color: #64748b; background: white; font-size: 12px; width: 100%; }
.logout-button:hover { color: #4338ca; }
.logout-button:disabled { opacity: .6; }
@media (max-width: 760px) { .identity { padding: 22px; } .identity h2 { display: inline; margin-left: 13px; vertical-align: middle; } .identity p { margin-top: 12px; margin-bottom: 14px; } .menu { flex-direction: row; padding: 12px; } .menu a { flex: 1; justify-content: center; padding: 12px 8px; font-size: 12px; } .menu-arrow { display: none; } .sidebar-bottom { padding-bottom: 16px; } .logout-button { justify-content: center; padding-top: 13px; } }
</style>
