<template>
  <div class="max-w-2xl mx-auto bg-white rounded-3xl border border-slate-200/70 p-6 sm:p-8 shadow-sm">
    <h2 class="text-xl font-bold text-slate-900 mb-1">{{ isEdit ? '编辑商品' : '发布闲置商品' }}</h2>
    <p class="text-xs text-slate-400 mb-5">
      {{ isEdit ? '修改后商品将重新进入审核队列，审核期间仍按当前状态展示' : '填写商品基础信息，发布后即处于“在售”状态并进入管理员审核队列' }}
    </p>

    <form class="space-y-4" @submit.prevent="submit">
      <div>
        <label class="block text-xs font-semibold text-slate-600 mb-1.5">商品标题 *</label>
        <div class="relative">
          <input
            v-model.trim="form.title"
            maxlength="40"
            placeholder="2–40 字，例如：高数下册教材九成新"
            class="w-full bg-slate-50 border border-slate-200 rounded-xl px-3.5 py-2.5 pr-14 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
          />
          <span class="absolute right-3 top-1/2 -translate-y-1/2 text-[11px] text-slate-400">{{ form.title.length }}/40</span>
        </div>
      </div>

      <div class="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div>
          <label class="block text-xs font-semibold text-slate-600 mb-1.5">分类 *</label>
          <select
            v-model="form.categoryId"
            class="w-full bg-slate-50 border border-slate-200 rounded-xl px-3 py-2.5 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
          >
            <option :value="null" disabled>请选择分类</option>
            <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select>
        </div>
        <div>
          <label class="block text-xs font-semibold text-slate-600 mb-1.5">价格（元）*</label>
          <input
            v-model="form.price"
            type="number"
            min="0"
            max="99999.99"
            step="0.01"
            placeholder="0.00"
            class="w-full bg-slate-50 border border-slate-200 rounded-xl px-3 py-2.5 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
          />
        </div>
        <div>
          <label class="block text-xs font-semibold text-slate-600 mb-1.5">成色 *</label>
          <select
            v-model="form.condition"
            class="w-full bg-slate-50 border border-slate-200 rounded-xl px-3 py-2.5 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
          >
            <option :value="null" disabled>请选择成色</option>
            <option v-for="c in CONDITION_OPTIONS" :key="c.value" :value="c.value">{{ c.label }}</option>
          </select>
        </div>
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-600 mb-1.5">商品描述</label>
        <div class="relative">
          <textarea
            v-model="form.description"
            maxlength="1000"
            rows="4"
            placeholder="描述新旧程度、瑕疵与校内交易便利地点…（选填，最多 1000 字）"
            class="w-full bg-slate-50 border border-slate-200 rounded-xl px-3.5 py-2.5 pb-7 text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
          ></textarea>
          <span class="absolute right-3 bottom-2.5 text-[11px] text-slate-400">{{ form.description.length }}/1000</span>
        </div>
      </div>

      <div>
        <label class="block text-xs font-semibold text-slate-600 mb-1.5">商品图片 *</label>
        <ImageUploader v-model="form.imageUrls" :max="9" />
      </div>

      <p v-if="error" class="text-xs text-rose-600 bg-rose-50 border border-rose-100 rounded-xl px-3.5 py-2.5">{{ error }}</p>

      <div class="flex gap-3 pt-2">
        <button
          type="submit"
          :disabled="submitting"
          class="flex-1 py-3 rounded-xl bg-gradient-to-r from-indigo-600 to-blue-600 hover:from-indigo-700 hover:to-blue-700 text-white text-sm font-semibold shadow-md shadow-indigo-500/20 transition disabled:opacity-60 disabled:cursor-not-allowed"
        >{{ submitting ? '提交中…' : (isEdit ? '保存修改' : '立即发布（状态：在售）') }}</button>
        <button
          type="button"
          class="px-5 py-3 rounded-xl border border-slate-200 text-sm font-medium text-slate-600 hover:bg-slate-50 transition"
          @click="router.back()"
        >取消</button>
      </div>

      <p class="text-[11px] text-slate-400 pt-1">发布后商品立即进入在售列表，并进入管理员审核队列；审核驳回或管理员强制下架后不可重新上架。</p>
    </form>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ImageUploader from '../../components/items/ImageUploader.vue'
import { getItem, publishItem, updateItem, listCategories } from '../../api/m02/index.js'
import { CONDITION_OPTIONS } from '../../utils/items.js'

const route = useRoute()
const router = useRouter()
const isEdit = computed(() => Boolean(route.query.id))
const categories = ref([])
const submitting = ref(false)
const error = ref('')

const form = reactive({
  title: '',
  categoryId: null,
  price: '',
  condition: null,
  description: '',
  imageUrls: []
})

function validate() {
  const title = form.title.trim()
  if (title.length < 2) return '标题需 2 至 40 个字符'
  if (title.length > 40) return '标题不得超过 40 字'
  if (!form.categoryId) return '请选择分类'
  if (!form.condition) return '请选择成色'
  const price = Number(form.price)
  if (form.price === '' || Number.isNaN(price) || price < 0) return '请填写有效价格'
  if (price > 99999.99) return '价格不得超过 99999.99'
  if (!/^\d+(\.\d{1,2})?$/.test(String(form.price))) return '价格最多两位小数'
  if (!form.imageUrls.length) return '至少上传 1 张图片'
  if (form.imageUrls.length > 9) return '最多上传 9 张图片'
  return ''
}

function payload() {
  return {
    title: form.title.trim(),
    categoryId: form.categoryId,
    price: Number(form.price),
    condition: form.condition,
    description: form.description,
    imageUrls: form.imageUrls
  }
}

async function submit() {
  error.value = validate()
  if (error.value) return
  submitting.value = true
  try {
    const result = isEdit.value
      ? await updateItem(route.query.id, payload())
      : await publishItem(payload())
    router.push(`/items/${result.id}`)
  } catch (e) {
    error.value = e.message
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  try {
    const data = await listCategories()
    categories.value = Array.isArray(data) ? data : (data.items || [])
  } catch (e) {
    categories.value = []
  }

  if (isEdit.value) {
    try {
      const item = await getItem(route.query.id)
      Object.assign(form, {
        title: item.title,
        categoryId: item.categoryId,
        price: item.price,
        condition: item.condition,
        description: item.description || '',
        imageUrls: item.images || []
      })
    } catch (e) {
      error.value = e.message
    }
  }
})
</script>
