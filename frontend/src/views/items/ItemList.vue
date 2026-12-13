<template>
  <div>
    <!-- 渐变 Hero -->
    <section class="rounded-3xl bg-gradient-to-r from-indigo-600 via-blue-600 to-cyan-500 p-6 sm:p-8 text-white shadow-lg shadow-indigo-500/15 mb-6 flex flex-col md:flex-row md:items-center justify-between gap-4">
      <div>
        <span class="inline-block text-[11px] font-semibold bg-white/20 px-3 py-1 rounded-full mb-2">校内实名认证 · 当场交易</span>
        <h1 class="text-2xl sm:text-3xl font-bold tracking-tight">让宿舍闲置物品流转起来</h1>
        <p class="text-xs sm:text-sm text-blue-100 mt-1">教材书籍、数码配件、生活好物，先沟通再确认下单，安全省心。</p>
      </div>
      <button
        class="self-start md:self-center px-5 py-2.5 rounded-xl bg-white text-indigo-600 font-semibold text-sm shadow-md hover:bg-blue-50 transition whitespace-nowrap"
        @click="router.push('/items/publish')"
      >＋ 发布我的闲置</button>
    </section>

    <!-- 筛选卡 -->
    <div class="bg-white rounded-2xl p-4 shadow-sm border border-slate-200/70 mb-6">
      <form @submit.prevent="search(1)">
        <div class="grid grid-cols-1 md:grid-cols-6 gap-3">
          <input
            v-model.trim="q.keyword"
            placeholder="搜索教材、鼠标、台灯..."
            class="md:col-span-2 bg-slate-50 border border-slate-200 rounded-xl px-3.5 py-2 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
          <select v-model="q.categoryId" class="bg-slate-50 border border-slate-200 rounded-xl px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/20">
            <option :value="null">全部分类</option>
            <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select>
          <div class="md:col-span-2 flex items-center gap-1.5">
            <input v-model="q.minPrice" type="number" min="0" placeholder="最低 ¥" class="w-full bg-slate-50 border border-slate-200 rounded-xl px-2.5 py-2 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20" />
            <span class="text-slate-400 text-sm">-</span>
            <input v-model="q.maxPrice" type="number" min="0" placeholder="最高 ¥" class="w-full bg-slate-50 border border-slate-200 rounded-xl px-2.5 py-2 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20" />
          </div>
          <button type="submit" class="bg-indigo-600 hover:bg-indigo-700 text-white rounded-xl px-4 py-2 text-sm font-semibold shadow-sm transition">立即筛选</button>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-3 mt-3 pt-3 border-t border-slate-100">
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-xs font-semibold text-slate-600">成色（可多选）</span>
            <label
              v-for="c in CONDITION_OPTIONS"
              :key="c.value"
              class="px-3 py-1.5 rounded-full text-xs font-medium border transition cursor-pointer select-none"
              :class="q.conditions.includes(c.value)
                ? 'bg-indigo-600 text-white border-indigo-600 shadow-sm'
                : 'bg-slate-50 text-slate-600 border-slate-200 hover:border-indigo-300'"
            >
              <input v-model="q.conditions" type="checkbox" :value="c.value" class="hidden" />{{ c.label }}
            </label>
          </div>
          <button type="button" class="text-xs text-slate-500 hover:text-indigo-600 font-medium transition" @click="reset">重置筛选</button>
        </div>
      </form>
    </div>

    <!-- 结果头 -->
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-base font-bold text-slate-900">精选在售（{{ total }}）</h2>
      <span class="text-xs text-slate-400">仅展示在售商品 · 卖家同意下单后转为已售</span>
    </div>

    <!-- 状态区 -->
    <div v-if="loading" class="bg-white rounded-2xl border border-slate-200/70 py-16 text-center text-sm text-slate-400">加载中…</div>
    <div v-else-if="error" class="bg-white rounded-2xl border border-slate-200/70 py-16 text-center text-sm text-rose-600">
      {{ error }}
      <button class="ml-3 px-3 py-1.5 rounded-xl border border-slate-200 text-slate-600 hover:bg-slate-50" @click="load">重试</button>
    </div>
    <div v-else-if="!items.length" class="bg-white rounded-2xl border border-slate-200/70 py-16 text-center text-sm text-slate-400">暂无符合条件的在售商品</div>
    <div v-else class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
      <ItemCard v-for="it in items" :key="it.id" :item="it" @open="open" />
    </div>

    <!-- 分页 -->
    <div v-if="total > pageSize" class="flex justify-center items-center gap-3 mt-8 text-sm">
      <button
        :disabled="page <= 1"
        class="px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-600 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed transition"
        @click="search(page - 1)"
      >上一页</button>
      <span class="text-slate-500 text-xs">{{ page }} / {{ Math.ceil(total / pageSize) }}</span>
      <button
        :disabled="page * pageSize >= total"
        class="px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-600 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed transition"
        @click="search(page + 1)"
      >下一页</button>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import ItemCard from '../../components/items/ItemCard.vue'
import { listItems, listCategories } from '../../api/m02/index.js'
import { CONDITION_OPTIONS } from '../../utils/items.js'

const router = useRouter()
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(false)
const error = ref('')
const categories = ref([])

const q = reactive({
  keyword: '',
  categoryId: null,
  minPrice: '',
  maxPrice: '',
  conditions: []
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

function search(p) {
  if (p < 1) return
  page.value = p
  load()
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
  router.push(`/items/${id}`)
}

onMounted(async () => {
  load()
  try {
    const data = await listCategories()
    categories.value = Array.isArray(data) ? data : (data.items || [])
  } catch (e) {
    // 分类由 E 模块提供，失败时仍可按关键词检索
  }
})
</script>
