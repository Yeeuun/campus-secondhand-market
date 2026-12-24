<template>
  <div class="b-page">
    <!-- 渐变 Hero -->
    <section class="b-hero">
      <div>
        <span class="b-hero-tag">校内实名认证 · 当场交易</span>
        <h1 class="b-hero-title">让宿舍闲置物品流转起来</h1>
        <p class="b-hero-desc">教材书籍、数码配件、生活好物，先沟通再确认下单，安全省心。</p>
      </div>
      <button class="b-hero-btn" @click="router.push('/items/publish')">＋ 发布我的闲置</button>
    </section>

    <!-- 筛选卡 -->
    <div class="b-panel">
      <form @submit.prevent="search(1)">
        <div class="b-filters">
          <input
            ref="searchField"
            v-model.trim="q.keyword"
            class="b-field b-span2"
            placeholder="搜索教材、鼠标、台灯..."
          />
          <BaseSelect
            v-model="q.categoryId"
            :options="categoryOptions"
            aria-label="按分类筛选"
          />
          <div class="b-span2 b-price-range">
            <input v-model="q.minPrice" type="number" min="0" placeholder="最低 ¥" class="b-field" />
            <span class="b-price-sep">-</span>
            <input v-model="q.maxPrice" type="number" min="0" placeholder="最高 ¥" class="b-field" />
          </div>
          <button type="submit" class="b-btn-primary">立即筛选</button>
        </div>

        <div class="b-filters-foot">
          <div class="b-cond-group">
            <span class="b-cond-label">成色（可多选）</span>
            <label
              v-for="c in CONDITION_OPTIONS"
              :key="c.value"
              class="b-chip"
              :class="{ 'is-active': q.conditions.includes(c.value) }"
            >
              <input v-model="q.conditions" type="checkbox" :value="c.value" class="b-hidden" />{{ c.label }}
            </label>
          </div>
          <button type="button" class="b-link-reset" @click="reset">重置筛选</button>
        </div>
      </form>
      <p v-if="categoriesError" class="b-tip">{{ categoriesError }}</p>
    </div>

    <!-- 猜你喜欢：仅浏览态展示，检索态把结果直接放到筛选卡下面，避免必须下滑才能看到搜索结果 -->
    <section v-if="showRecommend" class="b-panel b-recommend" aria-labelledby="recommend-title">
      <div class="b-recommend-head">
        <h2 id="recommend-title" class="b-result-title">猜你喜欢</h2>
        <span class="b-result-hint">根据你的近期浏览、收藏与检索偏好推荐</span>
      </div>
      <div class="b-grid">
        <ItemCard v-for="it in recommended" :key="`rec-${it.id}`" :item="it" @open="open" />
      </div>
    </section>

    <!-- 结果头 -->
    <div class="b-result-head">
      <h2 class="b-result-title">{{ searching ? '搜索结果' : '精选在售' }}（{{ total }}）</h2>
      <span class="b-result-hint">{{ searching ? searchingHint : '仅展示在售商品 · 卖家同意下单后转为已售' }}</span>
    </div>

    <!-- 状态区 -->
    <div v-if="loading" class="b-state">加载中…</div>
    <div v-else-if="error" class="b-state is-error">
      {{ error }}
      <button class="b-btn-retry" @click="load">重试</button>
    </div>
    <div v-else-if="!items.length" class="b-state">暂无符合条件的在售商品</div>
    <div v-else class="b-grid">
      <ItemCard v-for="it in items" :key="it.id" :item="it" @open="open" />
    </div>

    <button v-if="aiVisible" type="button" class="home-ai-entry" @click="aiOpen = true">AI 智能客服</button>
    <AiCustomerDialog v-model="aiOpen" scene="HOME" :usable="aiUsable"
      :limited="aiKind === 'user-limited'" :retry-after-seconds="aiRemaining" @degraded="aiDegraded" @search="focusSearch" @wanted="openWanted" :wanted-available="router.hasRoute('wanted')" />

    <!-- 分页 -->
    <div v-if="total > pageSize" class="b-pager">
      <button class="b-pager-btn" :disabled="page <= 1" @click="search(page - 1)">上一页</button>
      <span class="b-pager-info">{{ page }} / {{ Math.ceil(total / pageSize) }}</span>
      <button class="b-pager-btn" :disabled="page * pageSize >= total" @click="search(page + 1)">下一页</button>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import ItemCard from '../../components/items/ItemCard.vue'
import BaseSelect from '../../components/items/BaseSelect.vue'
import { listItems, listCategories, listRecommendedItems } from '../../api/m02/index.js'
import { CONDITION_OPTIONS, hasActiveQuery } from '../../utils/items.js'
import { recommendationPrefs, rememberSearch, rememberViewedItem } from '../../utils/recommendationPrefs.js'
import AiCustomerDialog from '../../components/m14/AiCustomerDialog.vue'
import { useAiAvailability } from '../../composables/useAiAvailability.js'

const router = useRouter()
const aiOpen = ref(false), searchField = ref(null)
const { canShow: aiVisible, canUse: aiUsable, kind: aiKind, remaining: aiRemaining, degraded: aiDegraded } =
  useAiAvailability(() => ({ key: 'home' }))
function openWanted() {
  if (!router.hasRoute('wanted')) return
  aiOpen.value = false
  router.push({ name: 'wanted' })
}
function focusSearch() {
  aiOpen.value = false
  nextTick(() => {
    searchField.value?.scrollIntoView({ behavior: 'smooth', block: 'center' })
    searchField.value?.focus({ preventScroll: true })
  })
}
const items = ref([])
const recommended = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(false)
const error = ref('')
const categories = ref([])
/** 分类接口（E 模块）未就绪时的提示，避免只看到「全部分类」却不知原因 */
const categoriesError = ref('')
const categoryOptions = computed(() => [
  { value: null, label: '全部分类' },
  ...categories.value.map((c) => ({ value: c.id, label: c.name }))
])

const q = reactive({
  keyword: '',
  categoryId: null,
  minPrice: '',
  maxPrice: '',
  conditions: []
})

/** 检索态：有关键词或任一筛选条件，此时隐藏推荐区，让结果紧贴筛选卡 */
const searching = computed(() => hasActiveQuery(q))
const showRecommend = computed(() => recommended.value.length > 0 && !searching.value)
const searchingHint = computed(() => {
  const parts = []
  if (q.keyword) parts.push(`关键词「${q.keyword}」`)
  if (q.categoryId) {
    const hit = categories.value.find((c) => c.id === q.categoryId)
    parts.push(`分类「${hit ? hit.name : q.categoryId}」`)
  }
  if (q.conditions.length) parts.push(`${q.conditions.length} 个成色条件`)
  return parts.length ? `当前筛选：${parts.join(' · ')}` : '仅展示在售商品 · 卖家同意下单后转为已售'
})

function buildParams(p) {
  const params = { page: p, pageSize }
  if (q.keyword) params.keyword = q.keyword
  if (q.categoryId) params.categoryId = q.categoryId
  if (q.minPrice !== '' && q.minPrice !== null) params.minPrice = q.minPrice
  if (q.maxPrice !== '' && q.maxPrice !== null) params.maxPrice = q.maxPrice
  if (q.conditions.length) params.conditions = [...q.conditions]
  return params
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await listItems(buildParams(page.value))
    items.value = data.items
    total.value = data.total
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function loadRecommended(override = null) {
  try {
    const params = { limit: 8, ...recommendationPrefs(), ...(override || {}) }
    if (!params.keyword) delete params.keyword
    if (params.categoryId == null) delete params.categoryId
    const data = await listRecommendedItems(params)
    recommended.value = Array.isArray(data) ? data : []
  } catch {
    // 推荐为非核心模块，失败时隐藏推荐区，不影响筛选检索主流程
    recommended.value = []
  }
}

function search(p) {
  if (p < 1) return
  page.value = p
  rememberSearch({ keyword: q.keyword, categoryId: q.categoryId })
  load()
  // 检索态不拉推荐：推荐按近期检索偏好召回，检索时展示只会把结果压到下面
  if (searching.value) recommended.value = []
  else loadRecommended()
}

function reset() {
  q.keyword = ''
  q.categoryId = null
  q.minPrice = ''
  q.maxPrice = ''
  q.conditions = []
  search(1)
}

function open(id) {
  rememberViewedItem(id)
  router.push(`/items/${id}`)
}

onMounted(async () => {
  load()
  loadRecommended()
  try {
    const data = await listCategories()
    categories.value = Array.isArray(data) ? data : (data.items || [])
    categoriesError.value = categories.value.length ? '' : '分类数据暂未返回，暂时只能按关键词检索'
  } catch (e) {
    // 分类由 E 模块提供，接口未就绪时按关键词检索仍可用
    categoriesError.value = '分类服务暂不可用，暂时只能按关键词检索'
  }
})
</script>

<style scoped>
.home-ai-entry {
  position:fixed; right:clamp(16px, 3vw, 40px); bottom:calc(20px + env(safe-area-inset-bottom, 0px));
  z-index:20; min-height:46px; padding:0 18px; border:1px solid #818cf8; border-radius:24px;
  color:white; background:linear-gradient(110deg,#4f46e5,#2563eb); font-weight:600; cursor:pointer;
  box-shadow:0 5px 18px #4338ca40;
}
.home-ai-entry:hover { filter:brightness(.95); }
.home-ai-entry:focus-visible { outline:3px solid #818cf8; outline-offset:3px; }
.b-page {
  --b-primary: #4f46e5;
  --b-primary-dark: #4338ca;
  --b-text: #0f172a;
  --b-muted: #64748b;
  --b-line: #e2e8f0;
  --b-danger: #e11d48;
  /* 与顶部导航同一内容宽度（1180 / 28），保证左右留白一致 */
  width: 100%;
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px 28px 48px;
  color: var(--b-text);
}

.b-hero {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 28px 30px;
  margin-bottom: 22px;
  border-radius: 24px;
  color: #fff;
  background: linear-gradient(100deg, #4f46e5, #2563eb 55%, #06b6d4);
  box-shadow: 0 10px 24px rgba(79, 70, 229, 0.18);
}

.b-hero-tag {
  display: inline-block;
  padding: 4px 12px;
  margin-bottom: 8px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.2);
}

.b-hero-title {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.01em;
}

.b-hero-desc {
  margin: 6px 0 0;
  font-size: 13px;
  color: #dbeafe;
}

.b-hero-btn {
  padding: 10px 20px;
  font-size: 14px;
  font-weight: 600;
  color: var(--b-primary);
  white-space: nowrap;
  background: #fff;
  border: none;
  border-radius: 12px;
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.12);
  cursor: pointer;
}

.b-hero-btn:hover {
  background: #eff6ff;
}

.b-panel {
  padding: 16px;
  margin-bottom: 22px;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 18px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.b-recommend {
  padding: 20px 18px 18px;
  background: linear-gradient(180deg, #f8faff, #fff 55%);
  border-color: #e0e7ff;
}

.b-recommend-head {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.b-recommend-head .b-result-title {
  margin: 0;
}

.b-filters {
  display: grid;
  grid-template-columns: 1fr;
  gap: 10px;
}

.b-field {
  width: 100%;
  padding: 9px 12px;
  font-size: 14px;
  color: var(--b-text);
  background: #f8fafc;
  border: 1px solid var(--b-line);
  border-radius: 12px;
  outline: none;
  box-sizing: border-box;
}

.b-field:focus {
  background: #fff;
  border-color: #a5b4fc;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.12);
}

.b-field::placeholder {
  color: #a3aebf;
  opacity: 1;
}

.b-tip {
  margin: 10px 0 0;
  font-size: 12px;
  color: #b45309;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 10px;
  padding: 8px 12px;
}

.b-price-range {
  display: flex;
  align-items: center;
  gap: 6px;
}

.b-price-sep {
  color: #94a3b8;
  font-size: 14px;
}

.b-btn-primary {
  padding: 9px 16px;
  font-size: 14px;
  font-weight: 600;
  color: #fff;
  background: var(--b-primary);
  border: none;
  border-radius: 12px;
  cursor: pointer;
}

.b-btn-primary:hover {
  background: var(--b-primary-dark);
}

.b-filters-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-top: 12px;
  margin-top: 12px;
  border-top: 1px solid #f1f5f9;
}

.b-cond-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.b-cond-label {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
}

.b-chip {
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 500;
  color: #475569;
  background: #f8fafc;
  border: 1px solid var(--b-line);
  border-radius: 999px;
  cursor: pointer;
  user-select: none;
}

.b-chip:hover {
  border-color: #c7d2fe;
}

.b-chip.is-active {
  color: #fff;
  background: var(--b-primary);
  border-color: var(--b-primary);
}

.b-hidden {
  display: none;
}

.b-link-reset {
  font-size: 12px;
  font-weight: 500;
  color: #64748b;
  background: none;
  border: none;
  cursor: pointer;
}

.b-link-reset:hover {
  color: var(--b-primary);
}

.b-result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.b-result-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
}

.b-result-hint {
  font-size: 12px;
  color: #94a3b8;
}

.b-state {
  padding: 60px 16px;
  font-size: 14px;
  color: #94a3b8;
  text-align: center;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 18px;
}

.b-state.is-error {
  color: var(--b-danger);
}

.b-btn-retry {
  padding: 6px 12px;
  margin-left: 12px;
  font-size: 13px;
  color: #475569;
  background: #fff;
  border: 1px solid var(--b-line);
  border-radius: 10px;
  cursor: pointer;
}

.b-btn-retry:hover {
  background: #f8fafc;
}

.b-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 20px;
}

.b-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  margin-top: 30px;
  font-size: 14px;
}

.b-pager-btn {
  padding: 8px 16px;
  font-size: 13px;
  color: #475569;
  background: #fff;
  border: 1px solid var(--b-line);
  border-radius: 12px;
  cursor: pointer;
}

.b-pager-btn:hover:not(:disabled) {
  background: #f8fafc;
}

.b-pager-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.b-pager-info {
  font-size: 12px;
  color: #64748b;
}

@media (min-width: 640px) {
  .b-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (min-width: 768px) {
  .b-filters {
    grid-template-columns: repeat(6, minmax(0, 1fr));
  }
  .b-span2 {
    grid-column: span 2;
  }
  .b-hero-title {
    font-size: 30px;
  }
}

@media (min-width: 1024px) {
  .b-grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .b-page {
    padding: 18px 16px 36px;
  }
}
</style>
