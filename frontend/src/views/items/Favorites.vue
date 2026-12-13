<template>
  <div class="bg-white rounded-3xl border border-slate-200/70 shadow-sm p-6">
    <div class="flex items-center justify-between pb-4 border-b border-slate-100 mb-4">
      <h2 class="text-base font-bold text-slate-900">我的收藏（{{ total }}）</h2>
      <span class="text-[11px] text-slate-400">点击卡片查看商品详情</span>
    </div>

    <p v-if="error" class="text-xs text-rose-600 mb-3">{{ error }}</p>
    <div v-if="loading" class="py-16 text-center text-sm text-slate-400">加载中…</div>
    <div v-else-if="!items.length" class="py-16 text-center text-sm text-slate-400">还没有收藏任何商品</div>

    <div v-else class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
      <div
        v-for="f in items"
        :key="f.itemId"
        class="rounded-2xl border border-slate-200/80 overflow-hidden hover:shadow-md hover:-translate-y-0.5 transition flex flex-col"
      >
        <div class="relative cursor-pointer" @click="open(f.itemId)">
          <img :src="f.coverUrl || placeholder" alt="商品图" class="w-full h-32 object-cover bg-slate-50" />
          <span class="absolute top-2.5 left-2.5 text-[11px] px-2 py-0.5 rounded-full font-semibold" :class="statusClass(f.itemStatus)">
            {{ statusText(f.itemStatus) }}
          </span>
        </div>
        <div class="p-3.5 flex-1 flex flex-col justify-between">
          <div class="font-semibold text-sm text-slate-800 truncate mb-1 cursor-pointer hover:text-indigo-600 transition" @click="open(f.itemId)">
            {{ f.title }}
          </div>
          <div class="flex items-center justify-between">
            <span class="text-rose-600 font-bold text-sm">¥{{ Number(f.price).toFixed(2) }}</span>
            <button class="text-[11px] text-slate-400 hover:text-rose-600 transition" @click="cancel(f.itemId)">取消收藏</button>
          </div>
          <div class="text-[11px] text-slate-400 mt-1.5">收藏于 {{ f.favoritedAt }}</div>
        </div>
      </div>
    </div>

    <div v-if="total > pageSize" class="flex justify-center items-center gap-3 mt-8 text-sm">
      <button :disabled="page <= 1" class="px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-600 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed transition" @click="load(page - 1)">上一页</button>
      <span class="text-slate-500 text-xs">{{ page }} / {{ Math.ceil(total / pageSize) }}</span>
      <button :disabled="page * pageSize >= total" class="px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-600 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed transition" @click="load(page + 1)">下一页</button>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listFavorites, removeFavorite } from '../../api/m02/index.js'
import { STATUS_TEXT, STATUS_CLASS } from '../../utils/items.js'

const router = useRouter()
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(false)
const error = ref('')
const placeholder = 'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="120" height="90"><rect width="100%" height="100%" fill="%23f8fafc"/></svg>'

const statusText = (s) => STATUS_TEXT[s] || s
const statusClass = (s) => STATUS_CLASS[s] || ''

async function load(p = 1) {
  loading.value = true
  error.value = ''
  page.value = p
  try {
    const data = await listFavorites({ page: p, pageSize })
    items.value = data.items
    total.value = data.total
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function cancel(itemId) {
  try {
    await removeFavorite(itemId)
    load(page.value)
  } catch (e) {
    error.value = e.message
  }
}

function open(id) {
  router.push(`/items/${id}`)
}

onMounted(() => load(1))
</script>
