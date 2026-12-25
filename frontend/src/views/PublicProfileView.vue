<script setup>
import { computed, onUnmounted, ref, watch } from 'vue'
import { creditClient } from '../api/credit.js'
import CreditBadge from '../components/CreditBadge.vue'
import { useRoute, useRouter } from 'vue-router'
import { getPublicProfile } from '../api/m01/index.js'
import { getBlocks, blockUser, unblockUser } from '../api/blocks.js'
import { formatDate } from '../utils/m01.js'
import { isOwnProfile, userReportLocation, reviewLevelLabel, reviewImages, reviewTime } from '../utils/publicProfile.js'
import { canGoBack } from '../utils/backNavigation.js'
import { session } from '../state/session.js'
import AppIcon from '../components/AppIcon.vue'
import UserAvatar from '../components/UserAvatar.vue'
import StatusMessage from '../components/StatusMessage.vue'
const route = useRoute()
const router = useRouter()
function goBack() {
  // 举报页是弹层式子页面：历史里若压着 /reports/new，回退会重新进入举报页（鬼打墙），
  // 这种情况直接落到商品列表，避免在两页之间来回。
  const back = String(window.history.state?.back || '')
  if (/^[1-9]\d*$/.test(String(route.query.fromConversation || ''))) router.push({path:'/messages',query:{conversation:route.query.fromConversation}})
  else if (canGoBack(back)) router.back()
  else router.push('/items')
}
const profile = ref(null)
const activelyBlocked = ref(false), blockBusy = ref(false), blockError = ref('')
const ownProfile = computed(() => isOwnProfile(session.user?.userId, profile.value?.user?.userId))
const loading = ref(true)
const error = ref('')
let generation = 0
const sections = [{ key: 'onSale', label: '在售商品' }, { key: 'sold', label: '历史已售' }, { key: 'reviews', label: '收到的评价' }]
async function load() {
  const current = ++generation
  loading.value = true; error.value = ''; profile.value = null
  try {
    const result = await getPublicProfile(route.params.id)
    if (current !== generation) return
    profile.value = result
    activelyBlocked.value = false
    if (!isOwnProfile(session.user?.userId, result.user.userId)) {
      const entries = await getBlocks()
      if (current === generation) activelyBlocked.value = entries.some(entry => String(entry.id) === String(result.user.userId))
    }
  }
  catch (failure) { if (current === generation) error.value = failure.message }
  finally { if (current === generation) loading.value = false }
}
async function toggleBlock() {
  if (blockBusy.value || ownProfile.value || !profile.value) return
  blockBusy.value = true; blockError.value = ''
  try {
    if (activelyBlocked.value) await unblockUser(profile.value.user.userId)
    else await blockUser(profile.value.user.userId)
    activelyBlocked.value = (await getBlocks()).some(entry => String(entry.id) === String(profile.value.user.userId))
  } catch (failure) { blockError.value = failure.message }
  finally { blockBusy.value = false }
}
watch(() => route.params.id, load, { immediate: true })
onUnmounted(() => generation++)
</script>

<template>
  <main class="public-page ui-page">
    <button type="button" class="ui-page-back" @click="goBack"><span aria-hidden="true">←</span> 返回上一页</button>
    <section class="public-card ui-card" aria-labelledby="public-title">
      <header class="ui-heading"><h1 id="public-title">公开主页</h1><p>查看用户公开资料、商品和收到的评价。</p></header>
      <div v-if="loading" class="empty" role="status"><span class="m01-spinner"></span><p>正在加载公开资料…</p></div>
      <div v-else-if="error" class="error-block"><StatusMessage kind="error">{{ error }}</StatusMessage><button class="m01-button" @click="load">重新加载</button></div>
      <template v-else-if="profile">
        <div class="public-identity">
          <UserAvatar :url="profile.user.avatarUrl" :nickname="profile.user.nickname" :size="76" />
          <div><h2>{{ profile.user.nickname }}</h2><p>注册于 {{ formatDate(profile.user.registeredAt) }}</p></div>
          <div v-if="!ownProfile && session.user" class="identity-actions"><button class="m13-action" :disabled="blockBusy" @click="toggleBlock"><AppIcon name="shield" :size="16" /> {{ activelyBlocked ? '解除' : '拉黑' }}</button><RouterLink :to="userReportLocation(profile.user.userId, route.fullPath)" class="m13-action"><AppIcon name="flag" :size="16" /> 举报</RouterLink></div>
        </div>
        <p v-if="blockError" class="block-error" role="alert">{{ blockError }}</p>
        <CreditBadge :client="creditClient" :user-id="Number(profile.user.userId)" />
        <p v-if="profile.user.bio" class="public-bio">{{ profile.user.bio }}</p>
        <p class="privacy-caption">此页展示公开资料、商品及收到的评价，不展示校园邮箱或登录信息。</p>
        <div class="sections">
          <section v-for="section in sections" :key="section.key" class="dependency">
            <h3>{{ section.label }}</h3>
            <div v-if="profile[section.key]?.status !== 'AVAILABLE'" class="empty">
              <AppIcon :name="section.key === 'reviews' ? 'book' : 'globe'" :size="25" /><p>数据服务尚未接入</p>
            </div>
            <p v-else-if="!profile[section.key].items.length" class="empty">暂无{{ section.label }}</p>
            <article v-for="entry in profile[section.key]?.status === 'AVAILABLE' ? profile[section.key].items : []" :key="entry.id" class="entry">
              <RouterLink v-if="section.key !== 'reviews'" :to="`/items/${entry.id}`" class="profile-item">
                <img v-if="entry.thumbnailUrl" :src="entry.thumbnailUrl" alt="商品缩略图" />
                <span><strong>{{ entry.title || '商品' }}</strong><p>{{ entry.price == null ? '价格暂未提供' : `¥${entry.price}` }}</p></span>
              </RouterLink>
              <template v-else>
                <strong>{{ reviewLevelLabel(entry.rating) }}</strong>
                <span class="review-author">{{ entry.reviewerNickname || '用户评价' }}</span>
                <p>{{ reviewTime(entry.createdAt) }}</p>
                <p>{{ entry.content || '暂无文字评价' }}</p>
                <div v-if="reviewImages(entry.images).length" class="review-images">
                  <a v-for="(url, index) in reviewImages(entry.images)" :key="url" :href="url" target="_blank" rel="noopener noreferrer">
                    <img :src="url" :alt="`评价返图 ${index + 1}`" loading="lazy" />
                  </a>
                </div>
                <span v-else class="review-author">无返图</span>
              </template>
            </article>
          </section>
        </div>
      </template>
    </section>
  </main>
</template>

<style scoped>
.public-review-images { display:flex; flex-wrap:wrap; gap:8px; }.public-review-images img { width:80px; height:80px; object-fit:cover; border-radius:8px; }
.public-page { flex: 1; max-width: 1124px; width: 100%; margin: 0 auto; padding: 32px 28px; }
.back-link { display: inline-block; font-size: 12px; color: #526789; text-decoration: none; margin-bottom: 24px; border:0; background:transparent; }
.back-link:hover { color: #4338ca; }
.public-card { background: white; border: 1px solid #e3e8f1; border-radius: 23px; padding: 30px 34px; }
.public-card .ui-heading { margin-bottom: 24px; }
.public-identity { display: flex; align-items: center; gap: 20px; padding: 25px; border-radius: 18px; background: linear-gradient(110deg,#eef2ff,#f2fbff); }
.public-identity h2 { font-size: 22px; overflow-wrap: anywhere; margin: 0 0 9px; }
.public-identity > div { min-width: 0; }
.public-identity p { font-size: 12px; color: #64748b; margin: 0; }
.public-badge { margin-left: auto; font-size: 11px; display: flex; align-items: center; gap: 6px; color: #4f46e5; flex-shrink: 0; }
.identity-actions{margin-left:auto;display:flex;align-self:flex-start;gap:8px;flex-wrap:wrap}.block-error{color:#9f1239;font-size:12px}
.public-bio { white-space:pre-wrap; overflow-wrap:anywhere; }
.privacy-caption { margin: 18px 0 30px; font-size: 11px; color: #64748b; line-height: 1.8; }
.sections { display: grid; grid-template-columns: repeat(3,minmax(0,1fr)); gap: 16px; }
.dependency { border: 1px solid #e7ecf3; border-radius: 16px; padding: 18px; }
.dependency h3 { margin: 0; font-size: 13px; color: #475569; }
.entry { border-top:1px solid #edf0f5; padding:12px 0; overflow-wrap:anywhere; font-size:13px; }.entry p { color:#64748b; white-space:pre-wrap; }
.review-author { margin-left: 8px; color: #64748b; font-size: 12px; }
.review-images { display: flex; gap: 6px; flex-wrap: wrap; }
.review-images img { width: 58px; height: 58px; border-radius: 8px; object-fit: cover; }
.profile-item { display:flex; align-items:center; gap:10px; color:inherit; text-decoration:none; }.profile-item img { width:44px; height:44px; object-fit:cover; border-radius:8px; }.profile-item:hover strong { color:#4338ca; }
.empty { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 30px 0 22px; text-align: center; color: #6b7d99; }
.empty p { font-size: 12px; margin: 13px 0 6px; color: #55647d; }
.empty span { font-size: 10px; line-height: 1.8; color: #64748b; }
.error-block { display: flex; flex-direction: column; gap: 20px; align-items: flex-start; }
@media (max-width: 760px) { .public-page { padding: 24px 18px; } .public-card { padding: 24px 20px; } .public-identity { padding: 20px 16px; gap: 14px; flex-wrap: wrap; } .identity-actions { flex-basis: 100%; margin-left: 0; } .public-identity h2 { font-size: 18px; } .public-badge { display: none; } .sections { grid-template-columns: 1fr; } }
</style>
