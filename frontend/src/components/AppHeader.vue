<script setup>
import { session } from '../state/session.js'
import AppIcon from './AppIcon.vue'
import UserAvatar from './UserAvatar.vue'
import MessageBadge from './MessageBadge.vue'
const adminUrl = import.meta.env.VITE_ADMIN_FRONTEND_URL
</script>

<template>
  <header class="header">
    <div class="header-inner">
      <RouterLink class="brand" :to="session.user ? '/me' : '/login'" aria-label="校园集市首页">
        <span class="brand-symbol">校</span>
        <span><strong>校园集市</strong><small>CAMPUS MARKET</small></span>
      </RouterLink>
      <nav v-if="session.user" class="nav" aria-label="主导航">
        <RouterLink to="/items">逛商品</RouterLink>
        <RouterLink to="/items/publish">发布</RouterLink>
        <RouterLink to="/wanted">求购</RouterLink>
        <RouterLink to="/messages">站内消息<MessageBadge /></RouterLink>
        <RouterLink to="/me">个人中心</RouterLink>
        <a v-if="session.user.role === 'admin' && adminUrl" :href="adminUrl">管理后台</a>
      </nav>
      <RouterLink v-if="session.user" class="user-chip" to="/me">
        <UserAvatar :url="session.user.avatarUrl" :nickname="session.user.nickname" :size="30" />
        <span>{{ session.user.nickname }}</span>
      </RouterLink>
      <span v-else class="campus-label"><AppIcon name="shield" :size="16" /> 校园邮箱认证</span>
    </div>
  </header>
</template>

<style scoped>
.header { border-bottom: 1px solid #e5eaf2; background: #ffffffed; }
.header-inner { max-width: 1180px; min-height: 80px; margin: auto; padding: 0 28px; display: flex; align-items: center; justify-content: space-between; gap: 24px; }
.brand { display: flex; align-items: center; gap: 11px; color: #17213b; text-decoration: none; }
.brand-symbol { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 13px; background: linear-gradient(135deg,#4f46e5,#06b6d4); color: white; font-size: 20px; font-weight: 700; box-shadow: 0 4px 10px #4f46e51a; }
.brand strong { display: block; font-size: 18px; letter-spacing: .06em; }
.brand small { display: block; font-size: 9px; color: #64748b; margin-top: 4px; letter-spacing: .15em; }
.campus-label { color: #58667f; font-size: 12px; display: flex; align-items: center; gap: 7px; }
.nav { display: flex; gap: 5px; background: #f1f4f9; border-radius: 30px; padding: 4px; margin-left: auto; }
.nav a { color: #55647d; text-decoration: none; padding: 8px 18px; font-size: 13px; border-radius: 24px; }
.nav a.router-link-active { color: #4338ca; background: white; box-shadow: 0 2px 6px #1e293b08; }
.user-chip { display: flex; align-items: center; gap: 8px; color: #475569; font-size: 12px; text-decoration: none; min-width: 0; }
.user-chip > span { max-width: 130px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
@media (max-width: 640px) { .header-inner { min-height: 72px; padding: 0 18px; gap: 10px; flex-wrap: wrap; } .brand strong { font-size: 16px; } .user-chip { display: none; } .nav a { padding: 8px 11px; font-size: 12px; } .campus-label { font-size: 11px; } }
@media (max-width: 360px) { .brand small { font-size: 8px; } .nav { gap: 0; } .nav a { padding: 8px; } }
</style>
