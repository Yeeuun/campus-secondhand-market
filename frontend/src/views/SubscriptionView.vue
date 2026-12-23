<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import ProfileSidebar from '../components/ProfileSidebar.vue'
import BaseSelect from '../components/items/BaseSelect.vue'
import AppIcon from '../components/AppIcon.vue'
import { listCategories } from '../api/m02/index.js'
import { createSubscription, deleteSubscription, listSubscriptions, updateSubscription } from '../api/subscriptions.js'
import {
  MAX_SUBSCRIPTIONS, subscriptionCategoryLabel, subscriptionPayload, subscriptionPriceLabel, validateSubscription,
} from '../utils/subscriptions.js'

const subscriptions = ref([])
const categories = ref([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const formError = ref('')
const busy = ref(false)
const editingId = ref(null)
const form = reactive({ keyword: '', categoryId: null, maxPrice: '', enabled: true })

const categoryOptions = computed(() => [
  { value: null, label: '不限分类' },
  ...categories.value.map(item => ({ value: item.id, label: item.name, disabled: item.enabled === false })),
])
const remaining = computed(() => Math.max(0, MAX_SUBSCRIPTIONS - subscriptions.value.length))

function resetForm() {
  editingId.value = null
  formError.value = ''
  Object.assign(form, { keyword: '', categoryId: null, maxPrice: '', enabled: true })
}

function startEdit(entry) {
  editingId.value = entry.id
  formError.value = ''
  notice.value = ''
  Object.assign(form, {
    keyword: entry.keyword,
    categoryId: entry.categoryId ?? null,
    maxPrice: entry.maxPrice == null ? '' : entry.maxPrice,
    enabled: entry.enabled,
  })
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    subscriptions.value = await listSubscriptions()
  } catch (failure) {
    error.value = failure.message || '加载关键词订阅失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

async function loadCategories() {
  try {
    categories.value = await listCategories()
  } catch (failure) {
    categories.value = []
    formError.value = failure.message || '分类加载失败，分类筛选暂不可用'
  }
}

async function submit() {
  if (busy.value) return
  const payload = subscriptionPayload(form)
  const message = validateSubscription(payload)
  if (message) {
    formError.value = message
    return
  }
  if (!editingId.value && subscriptions.value.length >= MAX_SUBSCRIPTIONS) {
    formError.value = `每个用户最多订阅 ${MAX_SUBSCRIPTIONS} 个关键词`
    return
  }
  busy.value = true
  formError.value = ''
  notice.value = ''
  try {
    if (editingId.value) {
      await updateSubscription(editingId.value, payload)
      notice.value = '订阅已更新'
    } else {
      await createSubscription(payload)
      notice.value = '订阅已添加'
    }
    resetForm()
    await load()
  } catch (failure) {
    formError.value = failure.message || '保存订阅失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

async function toggle(entry) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await updateSubscription(entry.id, {
      keyword: entry.keyword,
      categoryId: entry.categoryId ?? null,
      maxPrice: entry.maxPrice ?? null,
      enabled: !entry.enabled,
    })
    notice.value = entry.enabled ? '订阅已停用' : '订阅已启用'
    await load()
  } catch (failure) {
    error.value = failure.message || '更新订阅状态失败'
  } finally {
    busy.value = false
  }
}

async function remove(entry) {
  if (busy.value) return
  if (!window.confirm(`确认删除关键词“${entry.keyword}”的订阅？`)) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await deleteSubscription(entry.id)
    if (editingId.value === entry.id) resetForm()
    notice.value = '订阅已删除'
    await load()
  } catch (failure) {
    error.value = failure.message || '删除订阅失败'
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  load()
  loadCategories()
})
</script>

<template>
  <main class="subscriptions-page">
    <div class="breadcrumb"><RouterLink to="/me">个人中心</RouterLink> / 关键词订阅</div>
    <div class="layout">
      <ProfileSidebar />
      <section class="card" aria-labelledby="subscriptions-title">
        <div class="heading">
          <AppIcon name="mail" :size="22" />
          <div>
            <h1 id="subscriptions-title">关键词订阅</h1>
            <p>发布的新商品命中关键词时，通过站内系统通知提醒你；最多订阅 {{ MAX_SUBSCRIPTIONS }} 个关键词。</p>
          </div>
        </div>

        <form class="form" @submit.prevent="submit">
          <div class="form-head">
            <strong>{{ editingId ? '编辑订阅' : '添加关键词订阅' }}</strong>
            <span>还可添加 {{ remaining }} 个</span>
          </div>
          <div class="grid">
            <label class="field">
              <span>关键词</span>
              <input v-model="form.keyword" type="text" maxlength="30" placeholder="例如：高数、教材、自行车" required />
            </label>
            <label class="field">
              <span>商品分类（可选）</span>
              <BaseSelect v-model="form.categoryId" :options="categoryOptions" aria-label="选择订阅分类" />
            </label>
            <label class="field">
              <span>最高价（元，可选）</span>
              <input v-model="form.maxPrice" type="number" min="0" max="99999.99" step="0.01" placeholder="留空表示不限价格" />
            </label>
            <label class="field checkbox-field">
              <input v-model="form.enabled" type="checkbox" />
              <span>启用订阅（新增后立即生效）</span>
            </label>
          </div>
          <p v-if="formError" class="alert" role="alert">{{ formError }}</p>
          <div class="form-actions">
            <button type="submit" class="primary" :disabled="busy">{{ busy ? '保存中…' : editingId ? '保存修改' : '添加订阅' }}</button>
            <button v-if="editingId" type="button" class="secondary" :disabled="busy" @click="resetForm">取消编辑</button>
          </div>
        </form>

        <p v-if="notice" class="notice" role="status">{{ notice }}</p>
        <p v-if="error" class="alert" role="alert">{{ error }} <button type="button" class="link-button" @click="load">重试</button></p>

        <p v-if="loading" class="empty" role="status">正在加载关键词订阅…</p>
        <p v-else-if="!error && !subscriptions.length" class="empty">还没有订阅关键词，添加后新商品发布时会第一时间通知你。</p>
        <ul v-else class="list">
          <li v-for="entry in subscriptions" :key="entry.id" class="row" :class="{ disabled: !entry.enabled }">
            <div class="row-main">
              <div class="row-title">
                <strong>{{ entry.keyword }}</strong>
                <span class="status" :class="entry.enabled ? 'enabled' : 'paused'">{{ entry.enabled ? '已启用' : '已停用' }}</span>
              </div>
              <small>
                分类：{{ subscriptionCategoryLabel(entry.categoryId, categories) }} ·
                价格：{{ subscriptionPriceLabel(entry.maxPrice) }} ·
                更新于 {{ entry.updatedAt || '暂无' }}
              </small>
            </div>
            <div class="row-actions">
              <button type="button" class="secondary" :disabled="busy" @click="startEdit(entry)">编辑</button>
              <button type="button" class="secondary" :disabled="busy" @click="toggle(entry)">{{ entry.enabled ? '停用' : '启用' }}</button>
              <button type="button" class="danger" :disabled="busy" @click="remove(entry)">删除</button>
            </div>
          </li>
        </ul>
      </section>
    </div>
  </main>
</template>

<style scoped>
.subscriptions-page{width:100%;max-width:1180px;margin:0 auto;padding:30px 28px 38px;flex:1}.breadcrumb{font-size:12px;color:#64748b;margin-bottom:20px}.breadcrumb a{color:#4338ca;text-decoration:none}.layout{display:grid;grid-template-columns:255px minmax(0,1fr);gap:26px;align-items:start}.card{background:white;border:1px solid #e3e8f1;border-radius:23px;padding:30px 34px;min-width:0}.heading{display:flex;align-items:center;gap:14px;color:#4338ca}.heading h1{font-size:20px;margin:0;color:#1e293b}.heading p{font-size:12px;color:#64748b;margin:5px 0 0;line-height:1.7}.form{margin-top:24px;padding:20px;border:1px solid #e5eaf3;border-radius:18px;background:#f8faff}.form-head{display:flex;justify-content:space-between;align-items:center;gap:12px;margin-bottom:14px;color:#1e293b}.form-head span{font-size:12px;color:#64748b}.grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}.field{display:grid;gap:7px;font-size:12px;color:#475569}.field input[type=text],.field input[type=number]{box-sizing:border-box;width:100%;min-height:44px;padding:10px 12px;font:inherit;font-size:14px;color:#0f172a;background:#fff;border:1px solid #e2e8f0;border-radius:12px;outline:none}.field input[type=text]:focus,.field input[type=number]:focus{border-color:#a5b4fc;box-shadow:0 0 0 3px rgba(79,70,229,.12)}.checkbox-field{display:flex;align-items:center;gap:8px;align-self:end;min-height:44px;padding-bottom:8px}.checkbox-field input{width:16px;height:16px;accent-color:#4f46e5}.form-actions{display:flex;gap:10px;margin-top:16px}.primary,.secondary,.danger{border-radius:10px;padding:9px 16px;font:inherit;font-size:13px;cursor:pointer;border:1px solid transparent}.primary{background:#4f46e5;color:white}.primary:disabled,.secondary:disabled,.danger:disabled{opacity:.55;cursor:not-allowed}.secondary{background:white;color:#475569;border-color:#dbe2ee}.secondary:hover:not(:disabled){border-color:#a5b4fc;color:#4338ca}.danger{background:#fff;color:#be123c;border-color:#fecdd3}.danger:hover:not(:disabled){background:#fff1f2}.link-button{border:0;background:transparent;color:#4338ca;text-decoration:underline;cursor:pointer;font:inherit;padding:0}.alert{color:#9f1239;font-size:13px;margin:12px 0 0}.notice{margin:14px 0 0;padding:10px 12px;border-radius:10px;background:#ecfdf5;color:#047857;font-size:13px}.list{list-style:none;padding:0;margin:22px 0 0}.row{display:flex;align-items:center;justify-content:space-between;gap:16px;padding:16px 0;border-top:1px solid #edf0f5}.row.disabled .row-main{opacity:.62}.row-main{min-width:0}.row-title{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.row-title strong{font-size:15px;color:#1e293b;overflow-wrap:anywhere}.row-main small{display:block;margin-top:7px;color:#64748b;font-size:12px;line-height:1.7}.status{font-size:11px;padding:2px 8px;border-radius:999px}.status.enabled{background:#ecfdf5;color:#047857}.status.paused{background:#f1f5f9;color:#64748b}.row-actions{display:flex;gap:8px;flex:0 0 auto;flex-wrap:wrap;justify-content:flex-end}.empty{padding:35px;text-align:center;color:#64748b;font-size:13px}@media(max-width:760px){.subscriptions-page{padding:24px 18px}.layout{grid-template-columns:1fr}.card{padding:24px 20px}.grid{grid-template-columns:1fr}.row{flex-wrap:wrap}.row-actions{justify-content:flex-start}}
</style>