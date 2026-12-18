<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { getBlocks, unblockUser } from '../api/blocks.js'
import { reviewTime } from '../utils/publicProfile.js'
import ProfileSidebar from '../components/ProfileSidebar.vue'
import UserAvatar from '../components/UserAvatar.vue'
import AppIcon from '../components/AppIcon.vue'

const entries = ref([]), loading = ref(true), error = ref(''), busy = ref(null)
async function load() {
  loading.value = true; error.value = ''
  try { entries.value = await getBlocks() }
  catch (failure) { error.value = failure.message }
  finally { loading.value = false }
}
async function remove(id) {
  if (busy.value != null) return
  busy.value = id; error.value = ''
  try { await unblockUser(id); await load() }
  catch (failure) { error.value = failure.message }
  finally { busy.value = null }
}
onMounted(load)
</script>

<template>
  <main class="blocks-page">
    <div class="breadcrumb"><RouterLink to="/me">个人中心</RouterLink> / 黑名单</div>
    <div class="layout"><ProfileSidebar />
      <section class="card" aria-labelledby="blocks-title">
        <div class="heading"><AppIcon name="shield" :size="22" /><div><h1 id="blocks-title">黑名单</h1><p>管理已屏蔽的用户</p></div></div>
        <p v-if="error" class="error" role="alert">{{ error }} <button class="m01-button" @click="load">重试</button></p>
        <p v-if="loading" role="status">正在加载黑名单…</p>
        <p v-else-if="!error && !entries.length" class="empty">黑名单为空</p>
        <ul v-else class="list"><li v-for="entry in entries" :key="entry.id">
          <RouterLink :to="`/profiles/${entry.id}`" class="person"><UserAvatar :url="entry.avatarUrl" :nickname="entry.nickname" :size="48" /><span><strong>{{ entry.nickname }}</strong><small>拉黑时间：{{ reviewTime(entry.blockedAt) }}</small></span></RouterLink>
          <button class="m13-action" :disabled="busy != null" @click="remove(entry.id)"><AppIcon name="shield" :size="16" />{{ busy === entry.id ? '处理中' : '解除' }}</button>
        </li></ul>
      </section>
    </div>
  </main>
</template>

<style scoped>
.blocks-page{width:100%;max-width:1180px;margin:0 auto;padding:30px 28px 38px;flex:1}.breadcrumb{font-size:12px;color:#64748b;margin-bottom:20px}.breadcrumb a{color:#4338ca;text-decoration:none}.layout{display:grid;grid-template-columns:255px minmax(0,1fr);gap:26px;align-items:start}.card{background:white;border:1px solid #e3e8f1;border-radius:23px;padding:30px 34px;min-width:0}.heading{display:flex;align-items:center;gap:14px;color:#4338ca}.heading h1{font-size:20px;margin:0;color:#1e293b}.heading p{font-size:12px;color:#64748b;margin:5px 0}.list{list-style:none;padding:0;margin:24px 0 0}.list li{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:16px 0;border-top:1px solid #edf0f5}.person{display:flex;align-items:center;gap:12px;text-decoration:none;color:#1e293b;min-width:0}.person span{display:grid;gap:5px;min-width:0}.person strong{overflow-wrap:anywhere}.person small{color:#64748b;font-size:12px}.empty{padding:35px;text-align:center;color:#64748b}.error{color:#9f1239}@media(max-width:760px){.blocks-page{padding:24px 18px}.layout{grid-template-columns:1fr}.card{padding:24px 20px}.list li{flex-wrap:wrap}}
</style>
