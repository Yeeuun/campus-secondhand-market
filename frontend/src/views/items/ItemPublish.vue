<template>
  <div class="b-card">
    <h2 class="b-title">{{ isEdit ? '编辑商品' : '发布闲置商品' }}</h2>
    <p class="b-subtitle">
      {{ isEdit ? '修改后商品将重新进入审核队列，审核期间仍按当前状态展示' : '填写商品基础信息，发布后即处于“在售”状态并进入管理员审核队列' }}
    </p>

    <section v-if="wantedMatches.length" class="b-wanted-match" aria-labelledby="wanted-match-title">
      <div class="b-wanted-match-head">
        <div>
          <h3 id="wanted-match-title">发布成功！发现 {{ wantedMatches.length }} 条匹配求购需求</h3>
          <p>系统已按分类与关键词匹配当前在售商品，可直接联系买家沟通。</p>
        </div>
        <button type="button" class="b-btn-cancel" @click="router.push(`/items/${publishedItemId}`)">先看商品详情</button>
      </div>
      <ul class="b-wanted-list">
        <li v-for="post in wantedMatches" :key="post.id" class="b-wanted-item">
          <div class="b-wanted-info">
            <strong>{{ post.title }}</strong>
            <span>预算 ¥{{ Number(post.maxPrice || 0).toFixed(2) }} · 成色：{{ wantedConditionLabel(post.conditionExpectation) }} · 分类：{{ post.categoryName || `#${post.categoryId}` }}</span>
          </div>
          <button type="button" class="b-assist-apply" :disabled="contactingWantedId === post.id"
            @click="contactWanted(post)">{{ contactingWantedId === post.id ? '正在创建会话…' : '联系买家' }}</button>
        </li>
      </ul>
      <p v-if="wantedMatchError" class="b-error">{{ wantedMatchError }}</p>
    </section>

    <form class="b-form" @submit.prevent="submit">
      <div class="b-group b-group--title">
        <label class="b-label">商品标题 *</label>
        <div class="b-rel">
          <input
            v-model.trim="form.title"
            maxlength="40"
            placeholder="2–40 字，例如：高数下册教材九成新"
            class="b-input b-input--counter"
          />
          <span class="b-counter">{{ form.title.length }}/40</span>
        </div>
      </div>

      <div class="b-row3">
        <div class="b-group">
          <label class="b-label">分类 *</label>
          <BaseSelect
            v-model="form.categoryId"
            :options="categoryOptions"
            aria-label="选择商品分类"
          />
          <p v-if="!categories.length" class="b-hint">
            分类数据暂未加载，暂时无法提交发布，可先用关键词在列表页检索
          </p>
        </div>
        <div class="b-group">
          <label class="b-label">价格（元）*</label>
          <input
            v-model="form.price"
            type="text"
            inputmode="decimal"
            maxlength="9"
            placeholder="0.00"
            class="b-input"
            @blur="normalizePrice"
            @keyup.enter="normalizePrice"
          />
        </div>
        <div class="b-group">
          <label class="b-label">成色 *</label>
          <BaseSelect
            v-model="form.condition"
            :options="conditionOptions"
            aria-label="选择商品成色"
          />
        </div>
      </div>

      <div class="b-group b-group--desc">
        <label class="b-label">商品描述</label>
        <div class="b-rel">
          <textarea
            v-model="form.description"
            maxlength="1000"
            rows="9"
            placeholder="描述新旧程度、瑕疵与校内交易便利地点…（选填，最多 1000 字）"
            class="b-input b-textarea"
          ></textarea>
          <span class="b-counter b-counter--bottom">{{ form.description.length }}/1000</span>
        </div>
      </div>

      <div class="b-group b-group--images">
        <label class="b-label">商品图片 *</label>
        <ImageUploader v-model="form.imageUrls" :max="9" />
      </div>

      <!-- M12 发布辅助：只生成建议，用户点击后才会写入表单 -->
      <div class="b-assist">
        <div class="b-assist-head">
          <div>
            <div class="b-assist-title">智能发布辅助</div>
            <p class="b-assist-sub">
              根据已填写的标题、描述和成色，生成成色术语、标题与描述建议；只提供参考，不会自动发布。
            </p>
          </div>
          <button type="button" class="b-assist-trigger" :disabled="assisting" @click="requestAssist">
            {{ assisting ? '生成中…' : '帮我生成建议' }}
          </button>
        </div>

        <p v-if="assistError" class="b-error">{{ assistError }}</p>

        <div v-if="assist" class="b-assist-result">
          <p class="b-assist-source" :class="{ 'is-ai': assist.source === 'ai' }">{{ assistNotice }}</p>

          <div v-if="assist.conditionTerm" class="b-assist-row">
            <span class="b-assist-label">成色术语</span>
            <div class="b-assist-value">
              <span class="b-assist-term">{{ assist.conditionTerm }}</span>
            </div>
          </div>

          <div v-if="assist.titleSuggestion" class="b-assist-row">
            <span class="b-assist-label">标题建议</span>
            <div class="b-assist-value">
              <span>{{ assist.titleSuggestion }}</span>
              <button type="button" class="b-assist-apply" @click="applyTitle">使用该标题</button>
            </div>
          </div>

          <div v-if="assist.descriptionSuggestion" class="b-assist-row">
            <span class="b-assist-label">描述建议</span>
            <div class="b-assist-value">
              <p class="b-assist-desc">{{ assist.descriptionSuggestion }}</p>
              <button type="button" class="b-assist-apply" @click="applyDescription">使用该描述</button>
            </div>
          </div>

          <div v-if="assist.referencePriceMin != null && assist.referencePriceMax != null" class="b-assist-row">
            <span class="b-assist-label">校内参考价</span>
            <div class="b-assist-value">
              <span>¥{{ Number(assist.referencePriceMin).toFixed(2) }} ~ ¥{{ Number(assist.referencePriceMax).toFixed(2) }}</span>
              <small v-if="assist.priceBasis" class="b-assist-basis">{{ assist.priceBasis }}</small>
            </div>
          </div>

          <ul v-if="assist.tips && assist.tips.length" class="b-assist-tips">
            <li v-for="(tip, i) in assist.tips" :key="i">{{ tip }}</li>
          </ul>

          <div v-if="assist.titleSuggestion || assist.descriptionSuggestion" class="b-assist-actions">
            <button type="button" class="b-assist-apply" @click="applyAll">全部应用到表单</button>
          </div>
        </div>
      </div>

      <p v-if="error" class="b-error">{{ error }}</p>

      <div class="b-actions">
        <button type="submit" class="b-btn-primary" :disabled="submitting">
          {{ submitting ? '提交中…' : (isEdit ? '保存修改' : '立即发布（状态：在售）') }}
        </button>
        <button type="button" class="b-btn-cancel" @click="router.back()">取消</button>
      </div>

      <p class="b-footnote">发布后商品立即进入在售列表，并进入管理员审核队列；审核驳回或管理员强制下架后不可重新上架。</p>
    </form>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ImageUploader from '../../components/items/ImageUploader.vue'
import BaseSelect from '../../components/items/BaseSelect.vue'
import { getItem, publishItem, updateItem, listCategories, assistItemPublish } from '../../api/m02/index.js'
import { contactWantedBuyer, getWantedRecommendations } from '../../api/wanted.js'
import { CONDITION_OPTIONS, normalizePriceInput } from '../../utils/items.js'
import { wantedConditionLabel } from '../../utils/wanted.js'

const route = useRoute()
const router = useRouter()
const isEdit = computed(() => Boolean(route.query.id))
const categories = ref([])
const submitting = ref(false)
const error = ref('')
const wantedMatches = ref([])
const publishedItemId = ref(null)
const contactingWantedId = ref(null)
const wantedMatchError = ref('')

/** M12 发布辅助状态：assist 为最近一次生成结果，用户点击应用前不会改动表单 */
const assisting = ref(false)
const assist = ref(null)
const assistError = ref('')
const assistNotice = computed(() => {
  const result = assist.value
  if (!result) return ''
  // 后端判定图片识别失败或模型超时：优先展示统一提示语
  if (result.notice) return result.notice
  if (result.source === 'ai') return '由 AI 生成，请核对后使用'
  if (result.aiAvailable) return 'AI 暂不可用，已切换为本地规则建议'
  return '未配置 AI 模型，以下为本地规则建议'
})

/** 下拉选项：首项是占位文字（disabled + hidden，不出现在可选列表里），配合校验阻止空提交 */
const categoryOptions = computed(() => [
  { value: null, label: '请选择分类', disabled: true, hidden: true },
  ...categories.value.map((c) => ({ value: c.id, label: c.name }))
])
const conditionOptions = [
  { value: null, label: '请选择成色', disabled: true, hidden: true },
  ...CONDITION_OPTIONS.map((c) => ({ value: c.value, label: c.label }))
]

const form = reactive({
  title: '',
  categoryId: null,
  price: '',
  condition: null,
  description: '',
  imageUrls: []
})

function normalizePrice() {
  form.price = normalizePriceInput(form.price)
}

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
  wantedMatchError.value = ''
  try {
    const data = payload()
    const result = isEdit.value
      ? await updateItem(route.query.id, data)
      : await publishItem(data)
    if (!isEdit.value) {
      try {
        const matches = await getWantedRecommendations({
          categoryId: data.categoryId,
          title: data.title,
          description: data.description,
          price: data.price,
          condition: data.condition,
        })
        if (Array.isArray(matches) && matches.length) {
          wantedMatches.value = matches
          publishedItemId.value = result.id
          window.scrollTo({ top: 0, behavior: 'smooth' })
          return
        }
      } catch {
        // 求购推荐失败不阻塞发布成功后的商品详情跳转
      }
    }
    router.push(`/items/${result.id}`)
  } catch (e) {
    error.value = e.message
  } finally {
    submitting.value = false
  }
}

async function contactWanted(post) {
  if (contactingWantedId.value) return
  contactingWantedId.value = post.id
  wantedMatchError.value = ''
  try {
    const result = await contactWantedBuyer(post.id)
    if (!result?.conversationId) throw new Error('未返回会话信息')
    await router.push({ path: '/messages', query: { conversation: String(result.conversationId) } })
  } catch (e) {
    wantedMatchError.value = e.message || '发起会话失败，请稍后重试'
  } finally {
    contactingWantedId.value = null
  }
}

/** 调用 M12 发布辅助：仅传当前已填内容，不提交商品 */
async function requestAssist() {
  assisting.value = true
  assistError.value = ''
  try {
    const result = await assistItemPublish({
      title: form.title.trim(),
      description: form.description.trim(),
      condition: form.condition,
      categoryId: form.categoryId,
      imageUrls: form.imageUrls
    })
    assist.value = result || null
  } catch (e) {
    // V2.10 BR-P2-12-01：图片识别失败/超时统一提示手动填写，不阻断发布
    console.warn('M12 发布辅助调用失败', e)
    assistError.value = 'AI 助手暂忙，请手动填写'
  } finally {
    assisting.value = false
  }
}

function applyTitle() {
  const value = (assist.value?.titleSuggestion || '').slice(0, 40)
  if (value) form.title = value
}

function applyDescription() {
  const value = (assist.value?.descriptionSuggestion || '').slice(0, 1000)
  if (value) form.description = value
}

function applyAll() {
  applyTitle()
  applyDescription()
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

<style scoped>
.b-card {
  --b-primary: #4f46e5;
  --b-line: #e2e8f0;
  --b-danger: #e11d48;
  box-sizing: border-box;
  width: 100%;
  max-width: 1080px;
  padding: 26px;
  margin: 24px auto 48px;
  color: #0f172a;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 22px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.b-title {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 700;
}

.b-subtitle {
  margin: 0 0 20px;
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.6;
}

.b-wanted-match {
  margin-bottom: 18px;
  padding: 18px;
  border: 1px solid #c7d2fe;
  border-radius: 16px;
  background: #f5f7ff;
}

.b-wanted-match-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.b-wanted-match-head h3 {
  margin: 0 0 4px;
  font-size: 16px;
  color: #312e81;
}

.b-wanted-match-head p {
  margin: 0;
  font-size: 12px;
  color: #6366f1;
}

.b-wanted-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.b-wanted-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid #e0e7ff;
  border-radius: 12px;
  background: #fff;
}

.b-wanted-info {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.b-wanted-info strong {
  font-size: 14px;
  color: #1e293b;
  overflow-wrap: anywhere;
}

.b-wanted-info span {
  font-size: 12px;
  color: #64748b;
}

.b-assist-basis {
  display: block;
  margin-top: 3px;
  color: #64748b;
  font-size: 11px;
  line-height: 1.5;
}

.b-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.b-group {
  display: flex;
  flex-direction: column;
}

.b-label {
  margin-bottom: 6px;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
}

.b-input {
  width: 100%;
  padding: 10px 12px;
  font-size: 14px;
  color: #0f172a;
  background: #f8fafc;
  border: 1px solid var(--b-line);
  border-radius: 12px;
  outline: none;
  box-sizing: border-box;
  font-family: inherit;
}

.b-input:focus {
  background: #fff;
  border-color: #a5b4fc;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.12);
}

/* 占位文字降低对比度，避免与真实输入值混淆 */
.b-input::placeholder {
  color: #a3aebf;
  opacity: 1;
}

.b-hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: #b45309;
  line-height: 1.5;
}

.b-input--counter {
  padding-right: 60px;
}

.b-textarea {
  padding-bottom: 26px;
  resize: vertical;
  line-height: 1.6;
}

.b-rel {
  position: relative;
}

.b-counter {
  position: absolute;
  top: 50%;
  right: 12px;
  font-size: 11px;
  color: #94a3b8;
  transform: translateY(-50%);
}

.b-counter--bottom {
  top: auto;
  bottom: 10px;
  transform: none;
}

.b-row3 {
  display: grid;
  grid-template-columns: 1fr;
  gap: 12px;
}

.b-error {
  padding: 10px 14px;
  margin: 0;
  font-size: 12px;
  color: var(--b-danger);
  background: #fff1f2;
  border: 1px solid #fecdd3;
  border-radius: 12px;
}

.b-actions {
  display: flex;
  gap: 12px;
  padding-top: 6px;
}

.b-btn-primary {
  flex: 1;
  padding: 12px 18px;
  font-size: 14px;
  font-weight: 600;
  color: #fff;
  background: linear-gradient(90deg, #4f46e5, #2563eb);
  border: none;
  border-radius: 12px;
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.22);
  cursor: pointer;
}

.b-btn-primary:hover:not(:disabled) {
  background: linear-gradient(90deg, #4338ca, #1d4ed8);
}

.b-btn-primary:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.b-btn-cancel {
  padding: 12px 20px;
  font-size: 14px;
  font-weight: 500;
  color: #475569;
  background: #fff;
  border: 1px solid var(--b-line);
  border-radius: 12px;
  cursor: pointer;
}

.b-btn-cancel:hover {
  background: #f8fafc;
}

.b-footnote {
  padding-top: 4px;
  margin: 0;
  font-size: 11px;
  color: #94a3b8;
  line-height: 1.6;
}

/* M12 智能发布辅助 */
.b-assist {
  padding: 16px 18px;
  background: #f8fafc;
  border: 1px dashed #c7d2fe;
  border-radius: 16px;
}

.b-assist-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.b-assist-title {
  font-size: 14px;
  font-weight: 700;
  color: #1e293b;
}

.b-assist-sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.6;
}

.b-assist-trigger {
  flex-shrink: 0;
  padding: 9px 16px;
  font-size: 13px;
  font-weight: 600;
  color: #4f46e5;
  background: #fff;
  border: 1px solid #c7d2fe;
  border-radius: 12px;
  cursor: pointer;
}

.b-assist-trigger:hover:not(:disabled) {
  background: #eef2ff;
}

.b-assist-trigger:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.b-assist-result {
  padding-top: 14px;
  margin-top: 14px;
  border-top: 1px solid #e2e8f0;
}

.b-assist-source {
  margin: 0 0 10px;
  font-size: 12px;
  color: #92400e;
}

.b-assist-source.is-ai {
  color: #4338ca;
}

.b-assist-row {
  display: flex;
  gap: 10px;
  margin-bottom: 10px;
}

.b-assist-label {
  flex-shrink: 0;
  width: 64px;
  padding-top: 2px;
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
}

.b-assist-value {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
  font-size: 13px;
  color: #0f172a;
  line-height: 1.6;
}

.b-assist-term {
  padding: 1px 10px;
  font-size: 12px;
  font-weight: 600;
  color: #4f46e5;
  background: #eef2ff;
  border-radius: 999px;
}

.b-assist-desc {
  flex: 1 1 100%;
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

.b-assist-apply {
  padding: 4px 10px;
  font-size: 12px;
  color: #4338ca;
  background: #fff;
  border: 1px solid #c7d2fe;
  border-radius: 999px;
  cursor: pointer;
}

.b-assist-apply:hover {
  background: #eef2ff;
}

.b-assist-tips {
  padding-left: 18px;
  margin: 8px 0 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.8;
}

.b-assist-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}

@media (min-width: 640px) {
  .b-card {
    padding: 32px;
  }
  .b-row3 {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

/* 桌面端也保持单列：商品描述独立一行，商品图片另起一行 */
@media (min-width: 960px) {
  .b-form {
    display: grid;
    grid-template-columns: minmax(0, 1fr);
    gap: 18px;
    align-items: start;
  }
  .b-group--desc .b-textarea {
    min-height: 188px;
  }
}
</style>
