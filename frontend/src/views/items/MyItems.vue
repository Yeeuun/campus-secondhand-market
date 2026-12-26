<template>
  <div class="b-card">
    <div class="back-row"><ProfileBackLink /></div>
    <div class="b-head">
      <div class="b-head-text">
        <h2 class="b-head-title">我的发布</h2>
        <p class="b-head-hint">在售可下架；卖家自主下架可重新上架；已售与管理员强制下架不可重上</p>
      </div>
      <div class="b-tabs">
        <button
          v-for="t in tabs"
          :key="t.value"
          class="b-tab"
          :class="{ 'is-active': status === t.value }"
          @click="switchTab(t.value)"
        >{{ t.label }}</button>
      </div>
    </div>

    <p v-if="error" class="b-error">{{ error }}</p>
    <div v-if="loading" class="b-state">加载中…</div>
    <div v-else-if="!items.length" class="b-state">该状态下暂无发布商品</div>

    <div v-else class="b-list">
      <div v-for="it in items" :key="it.id" class="b-row">
        <div class="b-row-main">
          <img
            v-if="it.coverUrl && !brokenIds.has(it.id)"
            :src="it.coverUrl"
            :alt="it.title"
            class="b-thumb"
            @error="brokenIds.add(it.id)"
          />
          <div v-else class="b-thumb b-thumb--empty">{{ it.coverUrl ? '加载失败' : '无图' }}</div>
          <div class="b-row-body">
            <div class="b-row-titleline">
              <span class="b-badge" :class="statusClass(it.status)">{{ statusText(it.status) }}</span>
              <span class="b-row-title">{{ it.title }}</span>
            </div>
            <div class="b-price">¥{{ Number(it.price).toFixed(2) }}</div>
          </div>
        </div>

        <div class="b-row-actions">
          <button class="b-btn" @click="open(it.id)">查看</button>
          <button v-if="it.status !== 'sold'" class="b-btn" @click="edit(it.id)">编辑</button>
          <button v-if="it.status === 'on_sale'" class="b-btn b-btn--danger" @click="off(it.id)">下架</button>
          <button v-if="it.status === 'off_shelf'" class="b-btn b-btn--success" @click="on(it.id)">重新上架</button>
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
import { onMounted, reactive, ref } from 'vue'
import ProfileBackLink from '../../components/ProfileBackLink.vue'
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
/** 缩略图 404 的商品 id，避免破图只留灰块 */
const brokenIds = reactive(new Set())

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

<style scoped>
.back-row { margin: 0 0 4px; }
.b-card {
  --b-primary: #4f46e5;
  --b-line: #e2e8f0;
  --b-danger: #e11d48;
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
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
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
  margin: 2px 0 0;
  font-size: 11px;
  color: #94a3b8;
}

.b-tabs {
  display: flex;
  gap: 6px;
  font-size: 12px;
}

.b-tab {
  padding: 6px 14px;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  background: #f1f5f9;
  border: none;
  border-radius: 999px;
  cursor: pointer;
}

.b-tab:hover {
  background: #e2e8f0;
}

.b-tab.is-active {
  color: #fff;
  background: #0f172a;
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

.b-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.b-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px;
  border: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 16px;
}

.b-row:hover {
  border-color: #c7d2fe;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.06);
}

.b-row-main {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.b-thumb {
  width: 64px;
  height: 48px;
  object-fit: cover;
  background: #f8fafc;
  border-radius: 12px;
}

.b-thumb--empty {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  color: #cbd5e1;
  background: #f1f5f9;
}

.b-row-body {
  min-width: 0;
}

.b-row-titleline {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.b-row-title {
  max-width: 280px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: #1e293b;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.b-badge {
  padding: 3px 10px;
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

.b-price {
  margin-top: 4px;
  font-size: 14px;
  font-weight: 700;
  color: var(--b-danger);
}

.b-row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.b-btn {
  padding: 6px 14px;
  font-size: 12px;
  font-weight: 500;
  color: #475569;
  background: #fff;
  border: 1px solid var(--b-line);
  border-radius: 10px;
  cursor: pointer;
}

.b-btn:hover {
  background: #f8fafc;
}

.b-btn--danger {
  color: var(--b-danger);
  border-color: #fecdd3;
}

.b-btn--danger:hover {
  background: #fff1f2;
}

.b-btn--success {
  font-weight: 600;
  color: #fff;
  background: #059669;
  border-color: #059669;
}

.b-btn--success:hover {
  background: #047857;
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

@media (max-width: 720px) {
  .b-card {
    margin: 16px 12px 36px;
    padding: 16px;
  }
}
</style>
