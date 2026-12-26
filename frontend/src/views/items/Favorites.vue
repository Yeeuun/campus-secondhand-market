<template>
  <div class="b-card">
    <div class="back-row"><ProfileBackLink /></div>
    <div class="b-head">
      <h2 class="b-head-title">我的收藏（{{ total }}）</h2>
      <span class="b-head-hint">点击卡片查看商品详情</span>
    </div>

    <p v-if="error" class="b-error">{{ error }}</p>
    <div v-if="loading" class="b-state">加载中…</div>
    <div v-else-if="!items.length" class="b-state">还没有收藏任何商品</div>

    <div v-else class="b-grid">
      <div v-for="f in items" :key="f.itemId" class="b-fav">
        <div class="b-fav-imgwrap" @click="open(f.itemId)">
          <img :src="f.coverUrl || placeholder" alt="商品图" class="b-fav-img" @error="onImgError" />
          <span class="b-badge" :class="statusClass(f.itemStatus)">{{ statusText(f.itemStatus) }}</span>
        </div>
        <div class="b-fav-body">
          <div class="b-fav-title" @click="open(f.itemId)">{{ f.title }}</div>
          <div class="b-fav-foot">
            <span class="b-fav-price">¥{{ Number(f.price).toFixed(2) }}</span>
            <button class="b-fav-cancel" @click="cancel(f.itemId)">取消收藏</button>
          </div>
          <div class="b-fav-time">收藏于 {{ f.favoritedAt }}</div>
        </div>
      </div>
    </div>

    <div v-if="total > pageSize" class="b-pager">
      <button class="b-pager-btn" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span class="b-pager-info">{{ page }} / {{ Math.ceil(total / pageSize) }}</span>
      <button class="b-pager-btn" :disabled="page * pageSize >= total" @click="load(page + 1)">下一页</button>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listFavorites, removeFavorite } from '../../api/m02/index.js'
import ProfileBackLink from '../../components/ProfileBackLink.vue'
import { STATUS_TEXT, STATUS_CLASS } from '../../utils/items.js'

const router = useRouter()
const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(false)
const error = ref('')
const placeholder = 'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="240" height="180"><rect width="100%" height="100%" fill="%23f1f5f9"/><text x="50%" y="52%" font-family="PingFang SC,Microsoft YaHei,sans-serif" font-size="14" fill="%2394a3b8" text-anchor="middle" dominant-baseline="middle">暂无图片</text></svg>'

/** 图片 404 时退回占位图，避免出现空白灰块 */
function onImgError(event) {
  const el = event.target
  if (el.dataset.fallback === '1') return
  el.dataset.fallback = '1'
  el.src = placeholder
}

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

<style scoped>
.back-row { margin: 0 0 4px; }
.b-card {
  --b-line: #e2e8f0;
  --b-danger: #e11d48;
  --b-primary: #4f46e5;
  width: 100%;
  max-width: 1180px;
  box-sizing: border-box;
  padding: 22px;
  margin: 24px auto 48px;
  color: #0f172a;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 22px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.b-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 16px;
  margin-bottom: 16px;
  border-bottom: 1px solid #f1f5f9;
}

.b-head-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
}

.b-head-hint {
  font-size: 11px;
  color: #94a3b8;
}

.b-error {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--b-danger);
}

.b-state {
  padding: 60px 16px;
  font-size: 14px;
  color: #94a3b8;
  text-align: center;
}

.b-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 16px;
}

.b-fav {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 16px;
}

.b-fav:hover {
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.08);
  transform: translateY(-1px);
}

.b-fav-imgwrap {
  position: relative;
  cursor: pointer;
}

.b-fav-img {
  display: block;
  width: 100%;
  height: 128px;
  object-fit: cover;
  background: #f8fafc;
}

.b-badge {
  position: absolute;
  top: 10px;
  left: 10px;
  padding: 2px 9px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 999px;
}

.badge-on-sale {
  color: #047857;
  background: #ecfdf5;
}

.badge-sold {
  color: #1d4ed8;
  background: #eff6ff;
}

.badge-off-shelf {
  color: #475569;
  background: #f1f5f9;
}

.b-fav-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  justify-content: space-between;
  padding: 14px;
}

.b-fav-title {
  margin-bottom: 4px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: #1e293b;
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: pointer;
}

.b-fav-title:hover {
  color: var(--b-primary);
}

.b-fav-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.b-fav-price {
  font-size: 14px;
  font-weight: 700;
  color: var(--b-danger);
}

.b-fav-cancel {
  padding: 0;
  font-size: 11px;
  color: #94a3b8;
  background: none;
  border: none;
  cursor: pointer;
}

.b-fav-cancel:hover {
  color: var(--b-danger);
}

.b-fav-time {
  margin-top: 6px;
  font-size: 11px;
  color: #94a3b8;
}

.b-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  margin-top: 28px;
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

@media (min-width: 1024px) {
  .b-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .b-card {
    margin: 16px 12px 36px;
    padding: 16px;
  }
}
</style>
