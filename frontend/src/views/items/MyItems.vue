<template>
  <div class="bg-white rounded-3xl border border-slate-200/70 shadow-sm p-6">
    <div class="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-slate-100 mb-4">
      <div>
        <h2 class="text-base font-bold text-slate-900">我的发布（三态管理）</h2>
        <p class="text-[11px] text-slate-400 mt-0.5">在售可下架；卖家自主下架可重新上架；已售与管理员强制下架不可重上</p>
      </div>
      <div class="flex gap-1.5 text-xs">
        <button
          v-for="t in tabs"
          :key="t.value"
          class="px-3.5 py-1.5 rounded-full font-semibold transition"
          :class="status === t.value ? 'bg-slate-900 text-white shadow-sm' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'"
          @click="switchTab(t.value)"
        >{{ t.label }}</button>
      </div>
    </div>

    <p v-if="error" class="text-xs text-rose-600 mb-3">{{ error }}</p>
    <div v-if="loading" class="py-16 text-center text-sm text-slate-400">加载中…</div>
    <div v-else-if="!items.length" class="py-16 text-center text-sm text-slate-400">该状态下暂无发布商品</div>

    <div v-else class="space-y-3">
      <div
        v-for="it in items"
        :key="it.id"
        class="rounded-2xl border border-slate-200/80 p-4 flex flex-wrap items-center justify-between gap-3 hover:border-indigo-200 hover:shadow-sm transition"
      >
        <div class="flex items-center gap-3.5 min-w-0">
          <img v-if="it.coverUrl" :src="it.coverUrl" :alt="it.title" class="w-16 h-12 rounded-xl object-cover bg-slate-50" />
          <div v-else class="w-16 h-12 rounded-xl bg-slate-100 flex items-center justify-center text-[10px] text-slate-300">无图</div>
          <div class="min-w-0">
            <div class="flex items-center gap-2 flex-wrap">
              <span class="text-[11px] px-2.5 py-0.5 rounded-full font-semibold" :class="statusClass(it.status)">{{ statusText(it.status) }}</span>
              <span class="font-semibold text-sm text-slate-800 truncate max-w-[280px]">{{ it.title }}</span>
            </div>
            <div class="text-rose-600 text-sm font-bold mt-1">¥{{ Number(it.price).toFixed(2) }}</div>
          </div>
        </div>

        <div class="flex flex-wrap gap-2">
          <button class="px-3.5 py-1.5 rounded-xl border border-slate-200 text-xs font-medium text-slate-600 hover:bg-slate-50 transition" @click="open(it.id)">查看</button>
          <button v-if="it.status !== 'sold'" class="px-3.5 py-1.5 rounded-xl border border-slate-200 text-xs font-medium text-slate-600 hover:bg-slate-50 transition" @click="edit(it.id)">编辑</button>
          <button v-if="it.status === 'on_sale'" class="px-3.5 py-1.5 rounded-xl border border-rose-200 text-xs font-medium text-rose-600 hover:bg-rose-50 transition" @click="off(it.id)">下架</button>
          <button v-if="it.status === 'off_shelf'" class="px-3.5 py-1.5 rounded-xl bg-emerald-600 text-white text-xs font-semibold hover:bg-emerald-700 transition" @click="on(it.id)">重新上架</button>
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
import { listMyItems, changeItemStatus } from '../../api/m02/index.js'
import { STATUS_TEXT, STATUS_CLASS } from '../../utils/items.js'

const router = useRouter()
const tabs = [
  { label: '全部', value: '' },
  { label: '在售', value: 'on_sale' },
  { label: '已售', value: 'sold' },
  { label: '已下架', value: 'off_shelf' }
]
const status = ref('')
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(false)
const error = ref('')

const statusText = (s) => STATUS_TEXT[s] || s
const statusClass = (s) => STATUS_CLASS[s] || ''

async function load(p = 1) {
  loading.value = true
  error.value = ''
  page.value = p
  try {
    const params = { page: p, pageSize }
    if (status.value) params.status = status.value
    const data = await listMyItems(params)
    items.value = data.items
    total.value = data.total
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function switchTab(v) {
  status.value = v
  load(1)
}

async function off(id) {
  if (!window.confirm('确认下架该商品？')) return
  try {
    await changeItemStatus(id, 'off_shelf')
    load(page.value)
  } catch (e) {
    error.value = e.message
  }
}

async function on(id) {
  try {
    await changeItemStatus(id, 'on_shelf')
    load(page.value)
  } catch (e) {
    error.value = e.message
  }
}

function open(id) {
  router.push(`/items/${id}`)
}

function edit(id) {
  router.push({ path: '/items/publish', query: { id } })
}

onMounted(() => load(1))
</script>
