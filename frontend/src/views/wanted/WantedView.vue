<template>
  <div class="wanted-page">
    <div v-if="isMine" class="back-row"><ProfileBackLink /></div>
    <section class="wanted-hero">
      <div>
        <span class="wanted-tag">校内求购专区</span>
        <h1>说说你想收什么，让卖家来找你</h1>
        <p>发布预算与成色要求，求购中帖子会展示在广场；交易仍通过站内沟通，不涉及线上付款。</p>
      </div>
      <button class="wanted-primary" type="button" @click="startCreate">＋ 发布求购</button>
    </section>

    <div class="wanted-tabs" role="tablist" aria-label="求购视图">
      <button type="button" role="tab" :aria-selected="!isMine" :class="{ active: !isMine }"
        @click="router.push('/wanted')">求购广场</button>
      <button type="button" role="tab" :aria-selected="isMine" :class="{ active: isMine }"
        @click="router.push('/my/wanted')">我的求购</button>
    </div>

    <form v-if="formVisible" class="wanted-panel wanted-form" @submit.prevent="submitForm">
      <div class="wanted-form-head">
        <h2>{{ editingId ? '编辑求购帖' : '发布求购帖' }}</h2>
        <button type="button" class="wanted-link" @click="cancelForm">取消</button>
      </div>
      <div class="wanted-grid">
        <label class="wanted-field wanted-span2">
          <span>求购标题</span>
          <input v-model="form.title" type="text" maxlength="40" minlength="2" required
            placeholder="例如：求购考研数学三教材" />
        </label>
        <label class="wanted-field">
          <span>商品分类</span>
          <BaseSelect v-model="form.categoryId" :options="categoryOptions" aria-label="选择求购分类" />
          <small v-if="categoriesError">{{ categoriesError }}</small>
        </label>
        <label class="wanted-field">
          <span>最高预算（元）</span>
          <input v-model="form.maxPrice" type="number" min="0" step="0.01" required placeholder="例如：30.00" />
        </label>
        <label class="wanted-field">
          <span>成色期望</span>
          <BaseSelect v-model="form.conditionExpectation" :options="WANTED_CONDITION_OPTIONS" aria-label="选择成色期望" />
        </label>
        <label class="wanted-field wanted-span2">
          <span>求购描述</span>
          <textarea v-model="form.description" rows="4" maxlength="2000" required
            placeholder="写明版本、成色、可接受价格和面交地点等"></textarea>
        </label>
      </div>
      <p v-if="formError" class="wanted-alert" role="alert">{{ formError }}</p>
      <div class="wanted-form-actions">
        <button type="submit" class="wanted-primary" :disabled="submitting">
          {{ submitting ? '提交中…' : editingId ? '保存修改' : '发布求购' }}
        </button>
      </div>
    </form>

    <p v-if="notice" class="wanted-notice" role="status">{{ notice }}</p>
    <p v-if="error" class="wanted-alert wanted-list-alert" role="alert">
      {{ error }}
      <button type="button" class="wanted-link" @click="load">重试</button>
    </p>

    <div v-if="loading" class="wanted-panel wanted-state">正在加载求购信息…</div>
    <div v-else-if="!error && !posts.length" class="wanted-panel wanted-state">
      <strong>{{ isMine ? '你还没有发布求购帖' : '暂时没有求购中的帖子' }}</strong>
      <p>{{ isMine ? '点击右上角发布你的第一个求购需求。' : '发布一条求购帖，帮助卖家更快找到你。' }}</p>
    </div>

    <div v-else class="wanted-list">
      <article v-for="post in posts" :key="post.id" class="wanted-card"
        :class="{ 'is-off-shelf': post.status === 'off_shelf' }">
        <div class="wanted-card-head">
          <div>
            <span class="wanted-status" :class="`status-${post.status}`">{{ wantedStatusLabel(post.status) }}</span>
            <span class="wanted-id">#{{ post.id }}</span>
          </div>
          <strong class="wanted-price">预算 ¥{{ formatWantedPrice(post.maxPrice) }}</strong>
        </div>
        <h3>{{ post.title }}</h3>
        <p class="wanted-desc">{{ post.description }}</p>
        <div class="wanted-meta">
          <span>分类：{{ post.categoryName || `分类 #${post.categoryId}` }}</span>
          <span>成色：{{ wantedConditionLabel(post.conditionExpectation) }}</span>
          <span>{{ post.status === 'off_shelf' ? wantedStatusHint(post.status) : `发布人 #${post.buyerId}` }}</span>
        </div>
        <div v-if="matchesByPost[post.id]?.length" class="wanted-matches">
          <span class="wanted-matches-title">匹配在售商品</span>
          <RouterLink v-for="item in matchesByPost[post.id]" :key="item.id" class="wanted-match-row"
            :to="`/items/${item.id}`">
            <span class="wanted-match-name">{{ item.title }}</span>
            <span class="wanted-match-price">¥{{ formatWantedPrice(item.price) }}</span>
          </RouterLink>
        </div>
        <p v-if="post.status === 'off_shelf'" class="wanted-off-tip" role="status">
          该求购帖已被管理员处置下架，用户侧不可编辑、关闭或重新开启。
        </p>
        <div v-if="isMine && post.status !== 'off_shelf'" class="wanted-actions">
          <button v-if="canEditWanted(post.status)" type="button" class="wanted-secondary" @click="startEdit(post)">编辑</button>
          <button v-if="canCloseWanted(post.status)" type="button" class="wanted-secondary" :disabled="busyId === post.id"
            @click="closePost(post)">关闭求购</button>
          <button v-if="canReopenWanted(post.status)" type="button" class="wanted-primary wanted-small"
            :disabled="busyId === post.id" @click="reopenPost(post)">重新开启</button>
        </div>
        <div v-else-if="post.status === 'open' && post.buyerId !== currentUserId" class="wanted-actions">
          <button type="button" class="wanted-primary wanted-small" :disabled="contactBusyId === post.id"
            @click="contactBuyer(post)">{{ contactBusyId === post.id ? '正在创建会话…' : '我有闲置，联系买家' }}</button>
        </div>
      </article>
    </div>

    <nav v-if="!isMine && !loading && !error && total > PAGE_SIZE" class="wanted-pager" aria-label="求购列表分页">
      <button type="button" class="wanted-secondary" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
      <span class="wanted-pager-info">第 {{ page }} / {{ totalPages }} 页 · 共 {{ total }} 条</span>
      <button type="button" class="wanted-secondary" :disabled="page >= totalPages" @click="goPage(page + 1)">下一页</button>
    </nav>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BaseSelect from '../../components/items/BaseSelect.vue'
import ProfileBackLink from '../../components/ProfileBackLink.vue'
import { listCategories } from '../../api/m02/index.js'
import {
  closeWantedPost, contactWantedBuyer, createWantedPost, getWantedMatches, listMyWantedPosts,
  listWantedPostsPage, reopenWantedPost, updateWantedPost,
} from '../../api/wanted.js'
import { session } from '../../state/session.js'
import {
  WANTED_CONDITION_OPTIONS, canCloseWanted, canEditWanted, canReopenWanted, formatWantedPrice,
  wantedConditionLabel, wantedPayload, wantedStatusHint, wantedStatusLabel,
} from '../../utils/wanted.js'

const route = useRoute()
const router = useRouter()
const isMine = computed(() => route.name === 'my-wanted')

const posts = ref([])
const page = ref(1)
const total = ref(0)
const PAGE_SIZE = 20
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))
const categories = ref([])
const loading = ref(false)
const error = ref('')
const notice = ref('')
const busyId = ref(null)
const contactBusyId = ref(null)
const matchesByPost = ref({})
const formVisible = ref(false)
const editingId = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({ title: '', categoryId: null, conditionExpectation: null, maxPrice: '', description: '' })
const currentUserId = computed(() => Number(session.user?.id || 0))

const categoryOptions = computed(() => [
  { value: null, label: categories.value.length ? '请选择分类' : '分类暂不可用', disabled: true },
  ...categories.value.map(item => ({ value: item.id, label: item.name, disabled: item.enabled === false })),
])

function resetForm() {
  editingId.value = null
  formError.value = ''
  Object.assign(form, { title: '', categoryId: null, conditionExpectation: null, maxPrice: '', description: '' })
}

function startCreate() {
  resetForm()
  formVisible.value = true
  notice.value = ''
}

function cancelForm() {
  formVisible.value = false
  resetForm()
}

function startEdit(post) {
  if (!canEditWanted(post.status)) return
  editingId.value = post.id
  formError.value = ''
  notice.value = ''
  Object.assign(form, {
    title: post.title,
    categoryId: post.categoryId,
    conditionExpectation: post.conditionExpectation ?? null,
    maxPrice: post.maxPrice,
    description: post.description,
  })
  formVisible.value = true
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    if (isMine.value) {
      const loaded = await listMyWantedPosts()
      total.value = loaded.length
      posts.value = loaded
    } else {
      const result = await listWantedPostsPage(page.value, PAGE_SIZE)
      const items = Array.isArray(result?.items) ? result.items : []
      // 空页（例如处置后数量减少）自动回退一页，避免停留在空白页
      if (!items.length && page.value > 1) {
        page.value -= 1
        return load()
      }
      total.value = Number(result?.total || 0)
      posts.value = items
    }
    await loadMatches(posts.value)
  } catch (failure) {
    error.value = failure.message || '加载求购帖失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function goPage(next) {
  const target = Math.min(Math.max(1, next), totalPages.value)
  if (target === page.value) return
  page.value = target
  load()
}

async function loadMatches(loadedPosts) {
  const openPosts = loadedPosts.filter(post => post.status === 'open')
  if (!openPosts.length) {
    matchesByPost.value = {}
    return
  }
  const entries = await Promise.all(openPosts.map(async post => {
    try {
      const matches = await getWantedMatches(post.id)
      return [post.id, Array.isArray(matches) ? matches.slice(0, 5) : []]
    } catch {
      return [post.id, []]
    }
  }))
  matchesByPost.value = Object.fromEntries(entries)
}

async function contactBuyer(post) {
  if (contactBusyId.value) return
  contactBusyId.value = post.id
  error.value = ''
  notice.value = ''
  try {
    const result = await contactWantedBuyer(post.id)
    if (!result?.conversationId) throw new Error('未返回会话信息')
    await router.push({ path: '/messages', query: { conversation: String(result.conversationId) } })
  } catch (failure) {
    error.value = failure.message || '发起会话失败，请稍后重试'
  } finally {
    contactBusyId.value = null
  }
}

async function loadCategories() {
  try {
    categories.value = await listCategories()
  } catch (failure) {
    categories.value = []
    formError.value = failure.message || '分类加载失败，暂时无法发布求购'
  }
}

async function submitForm() {
  if (submitting.value) return
  if (!form.categoryId) {
    formError.value = '请选择商品分类'
    return
  }
  const payload = wantedPayload(form)
  if (payload.title.length < 2) {
    formError.value = '标题需 2 至 40 个字符'
    return
  }
  if (payload.maxPrice == null || !Number.isFinite(payload.maxPrice) || payload.maxPrice < 0) {
    formError.value = '请输入不小于 0 的预算价格'
    return
  }
  if (!payload.description) {
    formError.value = '请填写求购描述'
    return
  }
  submitting.value = true
  formError.value = ''
  try {
    if (editingId.value) {
      await updateWantedPost(editingId.value, payload)
      notice.value = '求购帖已更新'
    } else {
      await createWantedPost(payload)
      notice.value = '求购帖已发布'
    }
    formVisible.value = false
    resetForm()
    await load()
  } catch (failure) {
    formError.value = failure.message || '提交失败，请检查填写内容'
    if (editingId.value) await load()
  } finally {
    submitting.value = false
  }
}

async function runAction(post, text, action) {
  if (busyId.value) return
  busyId.value = post.id
  error.value = ''
  notice.value = ''
  try {
    await action(post.id)
    notice.value = text
  } catch (failure) {
    error.value = failure.message || '操作失败，请稍后重试'
  } finally {
    busyId.value = null
    await load()
  }
}

function closePost(post) {
  return runAction(post, '求购帖已关闭，可随时重新开启', closeWantedPost)
}

function reopenPost(post) {
  return runAction(post, '求购帖已重新开启', reopenWantedPost)
}

onMounted(async () => {
  await Promise.all([load(), loadCategories()])
})

watch(() => route.name, async () => {
  cancelForm()
  notice.value = ''
  await load()
})
</script>

<style scoped>
/* 与「逛商品」页一致：同一内容宽度（1180 / 28）与左右留白 */
.wanted-page { width: 100%; max-width: 1180px; margin: 0 auto; padding: 24px 28px 48px; color: #1e293b; }
.back-row { margin: 0 0 4px; }
.wanted-hero { display: flex; align-items: center; justify-content: space-between; gap: 24px; padding: 30px 32px; border-radius: 24px; color: white; background: linear-gradient(125deg, #4f46e5, #2563eb 62%, #0ea5c6); box-shadow: 0 12px 28px #4f46e526; }
.wanted-tag { display: inline-block; padding: 4px 11px; margin-bottom: 12px; border: 1px solid #ffffff55; border-radius: 999px; background: #ffffff1c; font-size: 12px; }
.wanted-hero h1 { margin: 0 0 9px; font-size: 25px; line-height: 1.35; }
.wanted-hero p { margin: 0; max-width: 610px; color: #e6efff; font-size: 13px; line-height: 1.7; }
.wanted-primary, .wanted-secondary { border: 0; border-radius: 12px; padding: 11px 19px; font-family: inherit; font-size: 13px; font-weight: 600; cursor: pointer; white-space: nowrap; }
.wanted-primary { color: white; background: #4f46e5; }
.wanted-hero .wanted-primary { flex: 0 0 auto; color: #4338ca; background: white; }
.wanted-primary:disabled, .wanted-secondary:disabled { opacity: .55; cursor: not-allowed; }
.wanted-secondary { color: #53627b; border: 1px solid #dbe3f0; background: white; }
.wanted-small { padding: 8px 14px; font-size: 12px; }
.wanted-link { border: 0; background: transparent; color: #4f46e5; font-family: inherit; font-size: 13px; cursor: pointer; }
.wanted-tabs { display: flex; gap: 8px; margin: 22px 0 16px; }
.wanted-tabs button { border: 1px solid #dbe3f0; border-radius: 999px; padding: 8px 18px; color: #53627b; background: white; font-family: inherit; font-size: 13px; cursor: pointer; }
.wanted-tabs button.active { color: white; border-color: #4f46e5; background: #4f46e5; }
.wanted-panel { border: 1px solid #e3e8f1; border-radius: 18px; background: white; padding: 22px; box-shadow: 0 4px 14px #253b6408; }
.wanted-form { margin-bottom: 18px; }
.wanted-form-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.wanted-form-head h2 { margin: 0; font-size: 17px; }
.wanted-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
.wanted-span2 { grid-column: 1 / -1; }
.wanted-field { display: flex; flex-direction: column; gap: 7px; font-size: 13px; color: #40506a; }
.wanted-field input, .wanted-field textarea { box-sizing: border-box; width: 100%; border: 1px solid #dbe3f0; border-radius: 11px; padding: 11px 12px; color: #1e293b; background: #fbfcff; font-family: inherit; font-size: 13px; }
.wanted-field textarea { resize: vertical; line-height: 1.65; }
.wanted-field small { color: #b45309; font-size: 12px; }
.wanted-form-actions { display: flex; justify-content: flex-end; margin-top: 16px; }
.wanted-notice, .wanted-alert { margin: 0 0 14px; padding: 11px 14px; border-radius: 12px; font-size: 13px; }
.wanted-notice { color: #166534; background: #f0fdf4; border: 1px solid #bbf7d0; }
.wanted-alert { color: #b91c1c; background: #fef2f2; border: 1px solid #fecaca; }
.wanted-list-alert { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.wanted-state { text-align: center; padding: 42px 22px; color: #64748b; }
.wanted-state strong { display: block; margin-bottom: 8px; color: #334155; font-size: 15px; }
.wanted-state p { margin: 0; font-size: 13px; }
.wanted-list { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.wanted-pager { display: flex; align-items: center; justify-content: center; gap: 14px; margin: 20px 0 4px; }
.wanted-pager-info { color: #64748b; font-size: 13px; }
.wanted-card { display: flex; flex-direction: column; min-width: 0; border: 1px solid #e3e8f1; border-radius: 18px; background: white; padding: 20px; box-shadow: 0 3px 12px #253b6408; }
.wanted-card.is-off-shelf { background: #f8fafc; border-color: #e2e8f0; }
.wanted-card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.wanted-status { display: inline-block; padding: 3px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.status-open { color: #047857; background: #ecfdf5; }
.status-closed { color: #475569; background: #f1f5f9; }
.status-off_shelf { color: #b91c1c; background: #fef2f2; }
.wanted-id { margin-left: 6px; color: #94a3b8; font-size: 12px; }
.wanted-price { color: #4f46e5; font-size: 15px; white-space: nowrap; }
.wanted-card h3 { margin: 13px 0 8px; font-size: 16px; line-height: 1.45; overflow-wrap: anywhere; }
.wanted-desc { margin: 0 0 14px; color: #52627b; font-size: 13px; line-height: 1.75; white-space: pre-wrap; overflow-wrap: anywhere; flex: 1; }
.wanted-meta { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 8px; color: #7b8aa3; font-size: 12px; border-top: 1px solid #eef2f8; padding-top: 12px; }
.wanted-off-tip { margin: 12px 0 0; padding: 9px 11px; border-radius: 10px; color: #b91c1c; background: #fef2f2; font-size: 12px; line-height: 1.6; }
.wanted-matches { margin-top: 12px; padding: 10px 12px; border-radius: 12px; background: #f8faff; border: 1px solid #e5eaf7; display: grid; gap: 7px; }
.wanted-matches-title { font-size: 12px; font-weight: 600; color: #4338ca; }
.wanted-match-row { display: flex; justify-content: space-between; gap: 10px; color: #334155; text-decoration: none; font-size: 12px; line-height: 1.5; }
.wanted-match-row:hover .wanted-match-name { color: #4f46e5; text-decoration: underline; }
.wanted-match-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.wanted-match-price { flex: 0 0 auto; color: #4f46e5; font-weight: 600; }
.wanted-actions { display: flex; justify-content: flex-end; gap: 9px; margin-top: 14px; }
@media (max-width: 760px) {
  .wanted-hero { align-items: flex-start; flex-direction: column; padding: 24px 22px; }
  .wanted-grid, .wanted-list { grid-template-columns: 1fr; }
}
@media (max-width: 720px) {
  .wanted-page { padding: 18px 16px 36px; }
}
</style>