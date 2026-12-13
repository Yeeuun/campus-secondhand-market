<template>
  <div>
    <button
      class="mb-4 inline-flex items-center gap-1 text-xs font-semibold text-slate-500 hover:text-indigo-600 transition"
      @click="router.back()"
    >← 返回</button>

    <div v-if="loading" class="bg-white rounded-3xl border border-slate-200/70 py-20 text-center text-sm text-slate-400">加载中…</div>
    <div v-else-if="error" class="bg-white rounded-3xl border border-slate-200/70 py-20 text-center text-sm text-rose-600">{{ error }}</div>

    <template v-else-if="item">
      <div class="bg-white rounded-3xl border border-slate-200/70 p-6 shadow-sm grid grid-cols-1 md:grid-cols-2 gap-8 mb-6">
        <!-- 图片区 -->
        <div>
          <img
            :src="activeImage"
            :alt="item.title"
            class="w-full h-80 object-cover rounded-2xl border border-slate-100 bg-slate-50"
          />
          <div v-if="item.images.length > 1" class="flex flex-wrap gap-2 mt-3">
            <img
              v-for="(url, i) in item.images"
              :key="url"
              :src="url"
              class="w-16 h-16 rounded-xl object-cover cursor-pointer border-2 transition"
              :class="i === imageIndex ? 'border-indigo-600' : 'border-transparent hover:border-slate-300'"
              @click="imageIndex = i"
            />
          </div>
        </div>

        <!-- 信息区 -->
        <div class="flex flex-col justify-between">
          <div>
            <div class="flex flex-wrap items-center gap-2 mb-3">
              <span class="text-xs px-2.5 py-0.5 rounded-full font-semibold" :class="statusClass">{{ statusText }}</span>
              <span class="text-xs bg-slate-100 text-slate-600 px-2.5 py-0.5 rounded-full font-medium">{{ item.categoryName || '未分类' }}</span>
              <span class="text-xs bg-indigo-50 text-indigo-600 px-2.5 py-0.5 rounded-full font-medium">{{ conditionText(item.condition) }}</span>
            </div>

            <h1 class="text-2xl font-bold text-slate-900 mb-2">{{ item.title }}</h1>
            <div class="text-3xl font-bold text-rose-600 mb-4">¥{{ Number(item.price).toFixed(2) }}</div>
            <p class="text-sm text-slate-600 leading-relaxed mb-5 whitespace-pre-wrap">{{ item.description || '卖家未填写描述' }}</p>

            <div class="flex items-center gap-3 bg-slate-50 p-3.5 rounded-2xl border border-slate-100">
              <img v-if="item.seller && item.seller.avatarUrl" :src="item.seller.avatarUrl" class="w-10 h-10 rounded-full object-cover" />
              <div v-else class="w-10 h-10 rounded-full bg-gradient-to-br from-indigo-600 to-cyan-500 text-white flex items-center justify-center font-bold">{{ sellerInitial }}</div>
              <div class="text-xs">
                <div class="font-semibold text-slate-800">卖家：{{ sellerName }}</div>
                <div class="text-slate-400 mt-0.5">发布于 {{ item.createdAt }} · 仅限校内当面交易</div>
              </div>
            </div>

            <p v-if="item.status !== 'on_sale'" class="mt-4 text-xs text-amber-800 bg-amber-50 border border-amber-200 rounded-xl px-3.5 py-2.5">
              该商品当前{{ statusText }}，不可下单；历史会话与评价仍可查看。
            </p>
          </div>

          <div class="flex flex-wrap gap-2.5 pt-5 mt-5 border-t border-slate-100">
            <button
              class="px-4 py-2.5 rounded-xl border border-slate-200 text-sm font-medium hover:bg-slate-50 transition"
              @click="toggleFavorite"
            >{{ item.favorited ? '★ 已收藏' : '☆ 收藏' }}</button>

            <button
              :disabled="item.status !== 'on_sale'"
              class="px-4 py-2.5 rounded-xl border border-indigo-200 bg-indigo-50 text-indigo-600 text-sm font-semibold hover:bg-indigo-100 transition disabled:opacity-40 disabled:cursor-not-allowed"
              @click="consult"
            >站内咨询</button>

            <button
              v-if="item.status === 'on_sale'"
              class="flex-1 px-5 py-2.5 rounded-xl bg-gradient-to-r from-indigo-600 to-blue-600 hover:from-indigo-700 hover:to-blue-700 text-white text-sm font-semibold shadow-md shadow-indigo-500/20 transition"
              @click="order"
            >确认下单</button>
            <span v-else class="text-xs text-slate-400 self-center">当前状态不可下单</span>

            <button class="px-3 py-2.5 rounded-xl text-xs text-rose-600 hover:bg-rose-50 font-medium transition" @click="report">举报</button>

            <template v-if="isOwner">
              <button v-if="item.status !== 'sold'" class="px-4 py-2.5 rounded-xl border border-slate-200 text-sm font-medium hover:bg-slate-50 transition" @click="edit">编辑</button>
              <button v-if="item.status === 'on_sale'" class="px-4 py-2.5 rounded-xl border border-rose-200 text-rose-600 text-sm font-medium hover:bg-rose-50 transition" @click="offShelf">下架</button>
            </template>
          </div>
          <p v-if="actionError" class="mt-2 text-xs text-rose-600">{{ actionError }}</p>
        </div>
      </div>

      <!-- 评价区 -->
      <div class="bg-white rounded-3xl border border-slate-200/70 p-6 shadow-sm">
        <h3 class="text-base font-bold text-slate-900 mb-3">商品已买评价</h3>
        <p v-if="!item.reviewsAvailable" class="text-xs text-slate-400 py-6 text-center">评价服务暂不可用，稍后再试</p>
        <p v-else-if="!item.reviews.length" class="text-xs text-slate-400 py-6 text-center">暂无已买评价（订单完成后 7 天内可评，超 7 天默认好评）</p>
        <div v-else>
          <div v-for="(r, i) in item.reviews" :key="i" class="border-t border-slate-100 py-3.5 text-sm first:border-t-0">
            <div class="flex items-center justify-between mb-1">
              <span class="font-semibold text-slate-800">
                {{ r.reviewerNickname || '匿名用户' }}
                <span class="ml-2 text-xs px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700">{{ r.level }}</span>
                <span v-if="r.autoDefault" class="ml-1.5 text-[11px] px-2 py-0.5 rounded-full bg-indigo-50 text-indigo-600">系统默认好评</span>
              </span>
              <span class="text-xs text-slate-400">{{ r.createdAt }}</span>
            </div>
            <p class="text-slate-600 text-xs">{{ r.content || '（无文字评价）' }}</p>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getItem, addFavorite, removeFavorite, changeItemStatus } from '../../api/m02/index.js'
import { getMe } from '../../api/m01/index.js'
import { STATUS_TEXT, STATUS_CLASS, conditionText } from '../../utils/items.js'

const route = useRoute()
const router = useRouter()
const item = ref(null)
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const imageIndex = ref(0)
const me = ref(null)

const activeImage = computed(() => {
  if (!item.value) return ''
  return item.value.images[imageIndex.value] || item.value.images[0] || ''
})
const statusText = computed(() => STATUS_TEXT[item.value.status] || item.value.status)
const statusClass = computed(() => STATUS_CLASS[item.value.status] || '')
const myId = computed(() => (me.value && (me.value.userId ?? me.value.id)) || null)
const isOwner = computed(() => !!myId.value && !!item.value && myId.value === item.value.sellerId)
const sellerName = computed(() => {
  if (!item.value) return ''
  return (item.value.seller && item.value.seller.nickname) || ('用户 ' + item.value.sellerId)
})
const sellerInitial = computed(() => (sellerName.value || '用').slice(0, 1))

async function load() {
  loading.value = true
  error.value = ''
  try {
    item.value = await getItem(route.params.id)
    imageIndex.value = 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function toggleFavorite() {
  actionError.value = ''
  try {
    if (item.value.favorited) {
      await removeFavorite(item.value.id)
      item.value.favorited = false
    } else {
      await addFavorite(item.value.id)
      item.value.favorited = true
    }
  } catch (e) {
    actionError.value = e.message
  }
}

function order() {
  router.push({ path: '/orders/new', query: { itemId: item.value.id } })
}

function consult() {
  router.push({ path: '/messages', query: { itemId: item.value.id } })
}

/** 跳转 D 模块举报表单，携带商品 ID（FR-P1-07-01）。 */
function report() {
  router.push({ path: '/reports/new', query: { itemId: item.value.id } })
}

function edit() {
  router.push({ path: '/items/publish', query: { id: item.value.id } })
}

async function offShelf() {
  if (!window.confirm('确认下架该商品？下架后相关会话将转为只读。')) return
  actionError.value = ''
  try {
    await changeItemStatus(item.value.id, 'off_shelf')
    await load()
  } catch (e) {
    actionError.value = e.message
  }
}

onMounted(async () => {
  load()
  try {
    me.value = await getMe({ silent: true })
  } catch (e) {
    me.value = null
  }
})
</script>
