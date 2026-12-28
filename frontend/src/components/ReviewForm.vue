<script setup>
import { computed, ref, watch } from 'vue'
import { formatDateTime } from '../utils/orderPresentation.js'
import AppIcon from './AppIcon.vue'
const props = defineProps({ client: { type: Object, required: true }, orderId: { type: Number, required: true } })
const emit = defineEmits(['submitted', 'error'])
const level = ref(''), content = ref(''), files = ref([]), eligibility = ref(null), loading = ref(false), busy = ref(false), error = ref(''), saved = ref(false)
let generation = 0
const count = computed(() => [...content.value].length)
const ratingOptions = [
  { value: 'good', label: '好评', description: '顺利又愉快', mouth: 'M8 13c1 4 7 4 8 0' },
  { value: 'medium', label: '中评', description: '还有改进空间', mouth: 'M8 15h8' },
  { value: 'bad', label: '差评', description: '这次不太满意', mouth: 'M8 16c1-4 7-4 8 0' },
]
const unavailable = computed(() => ({ REVIEW_EXISTS: '你已评价此订单，不能修改或追评。', ORDER_NOT_COMPLETED: '订单完成后可评价。', REVIEW_EXPIRED: '7天评价期限已结束，系统将为未评价方补默认好评。' })[eligibility.value?.reason] || '当前无法评价。')
async function load() {
  const token = ++generation; loading.value = true; error.value = ''; eligibility.value = null
  try { const value = await props.client.eligibility(props.orderId); if (token === generation) eligibility.value = value }
  catch (e) { if (token === generation) { error.value = e.message; emit('error', e) } }
  finally { if (token === generation) loading.value = false }
}
watch(() => props.orderId, () => { level.value = ''; content.value = ''; files.value = []; saved.value = false; load() }, { immediate: true })
async function upload(entry, token = generation) {
  entry.status = 'uploading'; entry.error = ''
  try { const result = await props.client.uploadReviewImage(entry.file); if (token === generation) { entry.url = result.url; entry.status = 'done' } }
  catch (e) { if (token === generation) { entry.status = 'failed'; entry.error = e.message; emit('error', e) } }
}
async function addImages(event) {
  const incoming = [...event.target.files]; event.target.value = ''
  if (files.value.length + incoming.length > 3) { error.value = '最多上传3张返图，请减少选择。'; return }
  error.value = ''
  for (const file of incoming) {
    const entry = { file, status: 'waiting', url: '', error: '' }
    files.value.push(entry)
    // Upload the reactive entry so async state updates are visible in the template.
    upload(files.value[files.value.length - 1])
  }
}
async function submit() {
  if (busy.value) return
  if (!level.value) { error.value = '请选择评价等级。'; return }
  if (count.value > 200) { error.value = '评价文字不能超过200字。'; return }
  if (files.value.some(file => file.status !== 'done')) { error.value = '请重试或移除上传失败的图片，等待图片上传完成。'; return }
  busy.value = true; error.value = ''; const token = generation
  try {
    const result = await props.client.submitReview({ orderId: props.orderId, level: level.value, content: content.value, images: files.value.map(file => file.url) })
    if (token === generation) { saved.value = true; emit('submitted', result) }
  } catch (e) {
    if (token === generation) {
      error.value = e.message; emit('error', e)
      if (['REVIEW_EXISTS', 'REVIEW_EXPIRED', 'ORDER_STATE_CONFLICT'].includes(e.code)) {
        eligibility.value = { canReview: false, reason: e.code === 'ORDER_STATE_CONFLICT' ? 'ORDER_NOT_COMPLETED' : e.code }
      }
    }
  } finally { busy.value = false }
}
</script>

<template>
  <section class="d-review-form review-card" :aria-busy="loading || busy" aria-label="订单评价表单">
    <div v-if="loading" class="review-loading" role="status"><span class="review-spinner"></span><p>正在检查评价资格…</p><span>稍等一下，马上就好</span></div>
    <div v-else-if="saved" role="status" class="d-success review-state">
      <span class="review-state-icon success-icon"><AppIcon name="check" :size="30" /></span>
      <h2>评价已提交</h2><p>感谢你的认真反馈，让校园里的每次交易更有参考。</p><p class="state-caption">每笔订单双方各可评价一次。</p>
      <RouterLink class="review-return" to="/orders">返回我的订单 <AppIcon name="arrow" :size="16" /></RouterLink>
    </div>
    <template v-else>
      <div v-if="error" role="alert" class="d-error review-error"><AppIcon name="info" :size="17" /><span>{{ error }}</span></div>
      <div v-if="!eligibility && !loading" class="review-state"><span class="review-state-icon"><AppIcon name="refresh" :size="28" /></span><h2>暂时无法获取评价资格</h2><p>检查网络连接后，再试一次。</p><button type="button" class="review-return" @click="load"><AppIcon name="refresh" :size="15" />重新检查</button></div>
      <div v-else-if="!eligibility.canReview" class="d-notice review-state"><span class="review-state-icon"><AppIcon name="info" :size="28" /></span><h2>当前暂不可评价</h2><p>{{ unavailable }}</p><RouterLink class="review-return" to="/orders">返回我的订单 <AppIcon name="arrow" :size="16" /></RouterLink></div>
      <form v-else @submit.prevent="submit">
        <div class="review-form-heading"><span class="review-heading-icon"><AppIcon name="award" :size="21" /></span><div><h2>这次交易体验如何？</h2><p>选择一个最贴近你感受的评价</p></div><span class="required-tag">必选</span></div>
        <fieldset :disabled="busy"><legend class="sr-only">订单评价</legend>
          <div class="d-levels" role="radiogroup" aria-label="评价等级">
            <label v-for="option in ratingOptions" :key="option.value" class="review-rating" :data-level="option.value" :class="{selected:level===option.value}">
              <input v-model="level" type="radio" :value="option.value" :name="`review-level-${orderId}`" :aria-label="option.label">
              <span class="rating-check" aria-hidden="true"><AppIcon v-if="level===option.value" name="check" :size="11" /></span>
              <svg class="rating-face" width="35" height="35" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M8.5 9h.01M15.5 9h.01" stroke-width="2.8"/><path :d="option.mouth"/></svg>
              <strong>{{ option.label }}</strong><span class="rating-description">{{ option.description }}</span>
            </label>
          </div>
          <div class="review-section">
            <label class="review-section-label" :for="`review-content-${orderId}`">评价内容 <span>选填</span></label>
            <div class="review-textarea-wrap"><textarea :id="`review-content-${orderId}`" v-model="content" rows="4" :aria-invalid="count>200" :aria-describedby="`review-count-${orderId}`" placeholder="聊聊商品的实际情况、沟通感受或面交体验吧…" /><span :id="`review-count-${orderId}`" class="d-count" :class="{'over-limit':count>200}">{{ count }} <span>/ 200</span></span></div>
          </div>
          <div class="review-section">
            <div class="review-upload-heading"><span class="review-section-label">交易返图 <span>选填</span></span><span class="review-image-count">{{ files.length }} / 3 张</span></div>
            <p class="review-upload-help">分享实拍图片，让这次交易的评价更完整。</p>
            <div class="review-upload-grid">
              <div v-for="(entry,index) in files" :key="index" class="review-upload-entry">
                <div class="review-upload-image"><img v-if="entry.url" :src="entry.url" :alt="`返图 ${index+1}`"><AppIcon v-else name="camera" :size="25" />
                  <span v-if="entry.status==='uploading'" class="review-upload-overlay" role="status"><span class="review-spinner"></span>上传中…</span>
                  <span v-if="entry.status==='done'" class="review-upload-done"><AppIcon name="check" :size="11" />已上传</span>
                  <button class="review-remove" type="button" :aria-label="`移除返图 ${index+1}`" :disabled="entry.status==='uploading'" @click="files.splice(index,1)"><svg width="12" height="12" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="m4 4 8 8m0-8-8 8" /></svg></button>
                </div>
                <span class="review-file-name" :title="entry.file.name">{{ entry.file.name }}</span>
                <span v-if="entry.error" role="alert" class="review-file-error">{{ entry.error }}</span><button v-if="entry.status==='failed'" class="review-retry" data-action="retry" type="button" @click="upload(entry)">重试上传</button>
              </div>
              <label v-if="files.length<3" class="review-add-image"><input type="file" aria-label="添加交易返图（选填，最多3张）" accept="image/jpeg,image/png" multiple @change="addImages"><AppIcon name="camera" :size="25" /><strong>添加返图</strong><span>JPEG / PNG</span></label>
            </div>
          </div>
          <div v-if="eligibility.deadline" class="review-deadline"><AppIcon name="info" :size="15" /><span>截止时间：{{ formatDateTime(eligibility.deadline) }}（北京时间）</span></div>
          <div class="review-form-actions"><p><AppIcon name="shield" :size="15" />提交后不可修改或追评</p><button class="d-primary" type="submit" :disabled="busy || files.some(file=>file.status==='uploading')"><span v-if="busy" class="review-spinner"></span>{{ busy ? '正在提交…' : '提交评价' }}<AppIcon v-if="!busy" name="arrow" :size="16" /></button></div>
        </fieldset>
      </form>
    </template>
  </section>
</template>

<style scoped>
.review-card { min-width:0; padding:30px; border:1px solid #e3e8f1; border-radius:18px; background:#fff; box-shadow:0 4px 20px #253b6404; color:#17213b; }
.review-card button,.review-card textarea { font:inherit; }
.review-card fieldset { min-width:0; border:0; padding:0; margin:0; }
.review-card button:disabled { cursor:not-allowed; opacity:.5; }
.review-form-heading { display:flex; align-items:center; gap:12px; margin-bottom:24px; }
.review-heading-icon { width:42px; height:42px; border-radius:12px; background:#f0f0fd; color:#6257ca; display:grid; place-items:center; flex-shrink:0; }
.review-form-heading h2 { font-size:17px; font-weight:600; margin:0 0 5px; line-height:1.5; }
.review-form-heading p { color:#8590a3; font-size:12px; margin:0; }
.required-tag { margin-left:auto; color:#8c94a5; font-size:10px; padding:3px 7px; border:1px solid #e8ecf2; border-radius:5px; flex-shrink:0; }
.sr-only { position:absolute; width:1px; height:1px; padding:0; margin:-1px; overflow:hidden; clip:rect(0,0,0,0); white-space:nowrap; border:0; }
.review-rating input { position:absolute; inset:0; margin:0; width:100%; height:100%; opacity:0; z-index:1; cursor:pointer; }
.d-levels { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:12px; }
.review-rating { position:relative; display:flex; flex-direction:column; align-items:center; padding:22px 6px 17px; gap:10px; border:1px solid #e4e9f1; border-radius:13px; background:#fff; cursor:pointer; transition:background .16s,border-color .16s,box-shadow .16s; }
.review-rating:hover { background:#fafbfe; border-color:#b8c1d3; }
.rating-face { color:#8994a7; }
.review-rating strong { font-size:14px; font-weight:600; color:#46536b; line-height:1.4; }
.rating-description { color:#8994a6; font-size:10px; text-align:center; line-height:1.6; }
.rating-check { position:absolute; right:10px; top:10px; width:15px; height:15px; border:1px solid #dfe4ee; border-radius:50%; display:grid; place-items:center; color:white; }
.review-rating.selected[data-level="good"] { border-color:#3d9e7c; background:#f2faf6; box-shadow:0 0 0 1px #3d9e7c; }
.review-rating.selected[data-level="good"] .rating-face,.review-rating.selected[data-level="good"] strong { color:#248363; }
.review-rating.selected[data-level="good"] .rating-check { background:#248363; border-color:#248363; }
.review-rating.selected[data-level="medium"] { border-color:#c18c3b; background:#fffaf0; box-shadow:0 0 0 1px #c18c3b; }
.review-rating.selected[data-level="medium"] .rating-face,.review-rating.selected[data-level="medium"] strong { color:#a27024; }
.review-rating.selected[data-level="medium"] .rating-check { background:#a27024; border-color:#a27024; }
.review-rating.selected[data-level="bad"] { border-color:#c57483; background:#fff5f7; box-shadow:0 0 0 1px #c57483; }
.review-rating.selected[data-level="bad"] .rating-face,.review-rating.selected[data-level="bad"] strong { color:#b4566a; }
.review-rating.selected[data-level="bad"] .rating-check { background:#b4566a; border-color:#b4566a; }
.review-rating:focus-within,.review-add-image:focus-within { outline:3px solid #b9b5f7; outline-offset:4px; }
fieldset:disabled .review-rating,fieldset:disabled .review-add-image { pointer-events:none; opacity:.6; }
.review-section { margin-top:29px; }
.review-section-label { display:inline-flex; align-items:center; gap:8px; font-size:13px; font-weight:600; color:#37445d; }
.review-section-label > span { font-size:11px; font-weight:400; color:#929bad; }
.review-textarea-wrap { position:relative; margin-top:12px; }
.review-textarea-wrap textarea { display:block; box-sizing:border-box; width:100%; min-height:150px; resize:vertical; border:1px solid #e1e6ef; border-radius:11px; padding:15px 15px 37px; color:#37445d; font-size:13px; line-height:1.85; background:#fcfdff; transition:border-color .16s,box-shadow .16s; }
.review-textarea-wrap textarea::placeholder { color:#9aa4b4; }
.review-textarea-wrap textarea:focus { outline:none; border-color:#8981d9; box-shadow:0 0 0 3px #4f46e50b; background:#fff; }
.review-textarea-wrap textarea[aria-invalid="true"] { border-color:#c66b79; }
.d-count { position:absolute; right:15px; bottom:11px; font-size:11px; color:#64748b; font-variant-numeric:tabular-nums; pointer-events:none; }
.d-count > span { color:#a2aab8; }.d-count.over-limit,.d-count.over-limit > span { color:#b42335; }
.review-upload-heading { display:flex; justify-content:space-between; align-items:center; gap:10px; }
.review-image-count { color:#8590a3; font-size:11px; font-variant-numeric:tabular-nums; }
.review-upload-help { margin:8px 0 14px; font-size:11px; line-height:1.8; color:#909aac; }
.review-upload-grid { display:flex; align-items:flex-start; flex-wrap:wrap; gap:12px; }
.review-add-image { position:relative; box-sizing:border-box; display:flex; flex-direction:column; justify-content:center; align-items:center; gap:8px; width:110px; height:108px; border:1px dashed #cdd5e5; border-radius:11px; color:#8591aa; background:#fafbfe; cursor:pointer; transition:background .16s,border-color .16s; }
.review-add-image:hover { border-color:#8981d9; background:#f7f6ff; color:#6257ca; }
.review-add-image strong { font-weight:400; font-size:12px; }.review-add-image > span { font-size:9px; color:#9aa4b5; }
.review-add-image input { position:absolute; inset:0; width:100%; height:100%; opacity:0; cursor:pointer; }
.review-upload-entry { width:110px; min-width:0; font-size:10px; }
.review-upload-image { position:relative; display:grid; place-items:center; height:108px; border:1px solid #e4e9f2; border-radius:11px; background:#f7f9fc; color:#98a4b8; }
.review-upload-image > img { width:100%; height:100%; position:absolute; inset:0; border-radius:10px; object-fit:cover; }
.review-remove { position:absolute; top:5px; right:5px; display:grid; place-items:center; padding:0; width:25px; height:25px; border:1px solid #e2e6ee; border-radius:50%; color:#526078; background:#fffffff5; cursor:pointer; }
.review-remove:hover:not(:disabled) { color:#b4566a; border-color:#c57483; }
.review-upload-done { position:absolute; display:flex; align-items:center; gap:3px; bottom:5px; left:5px; border-radius:5px; padding:3px 5px; font-size:9px; color:#267255; background:#fffffff2; }
.review-upload-overlay { position:absolute; inset:0; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:8px; border-radius:10px; color:#64748b; background:#f7f9fce8; font-size:11px; }
.review-file-name { display:block; overflow:hidden; white-space:nowrap; text-overflow:ellipsis; margin-top:6px; color:#8490a2; }
.review-file-error { display:block; color:#b42335; line-height:1.7; overflow-wrap:anywhere; }
.review-card .review-retry { color:#6257ca; font-size:10px; background:none; border:0; padding:4px 0; cursor:pointer; }
.review-deadline { display:flex; gap:7px; align-items:flex-start; color:#8993a6; font-size:10px; line-height:1.7; margin:25px 0 0; }
.review-deadline svg { flex-shrink:0; margin-top:1px; }
.review-form-actions { display:flex; align-items:center; justify-content:space-between; gap:12px; border-top:1px solid #edf0f5; margin-top:22px; padding-top:23px; }
.review-form-actions p { display:flex; align-items:center; gap:6px; margin:0; font-size:10px; line-height:1.8; color:#8a94a7; }
.review-card .d-primary { display:flex; align-items:center; justify-content:center; gap:9px; padding:12px 22px; min-height:44px; border:1px solid #4f46e5; border-radius:10px; color:#fff; background:#4f46e5; font-size:13px; font-weight:500; white-space:nowrap; box-shadow:0 3px 8px #4f46e51a; cursor:pointer; transition:background .16s,box-shadow .16s; }
.d-primary:hover:not(:disabled) { background:#4338ca; box-shadow:0 4px 12px #4f46e528; }
.review-error { display:flex; align-items:flex-start; gap:8px; margin-bottom:20px; padding:12px 14px; border:1px solid #f0d6dc; border-radius:9px; color:#ae4056; background:#fff7f8; font-size:12px; line-height:1.8; overflow-wrap:anywhere; }.review-error svg { flex-shrink:0; margin-top:3px; }
.review-state { padding:46px 10px; display:flex; flex-direction:column; align-items:center; text-align:center; }
.review-state-icon { display:grid; place-items:center; width:64px; height:64px; margin-bottom:22px; border-radius:50%; color:#6b6a9d; background:#f1f1fb; }.success-icon { color:#248363; background:#edf8f2; }
.review-state h2 { margin:0 0 13px; font-size:21px; }.review-state p { color:#79869b; font-size:13px; line-height:1.9; margin:0; max-width:380px; }.review-state .state-caption { font-size:11px; color:#9aa4b4; margin-top:8px; }
.review-return { display:inline-flex; align-items:center; justify-content:center; gap:8px; border:1px solid #e0e3f4; border-radius:9px; padding:11px 17px; background:#f7f6ff; color:#5b52bd; text-decoration:none; font-size:12px; margin-top:25px; cursor:pointer; }
.review-loading { display:flex; flex-direction:column; align-items:center; justify-content:center; min-height:340px; gap:15px; color:#747f95; }.review-loading p { margin:0; font-size:14px; }.review-loading > span:last-child { color:#a1aaba; font-size:11px; }
.review-spinner { display:inline-block; width:16px; height:16px; border:2px solid currentColor; border-right-color:transparent; border-radius:50%; animation:review-spin .8s linear infinite; flex-shrink:0; }
.review-card :is(button,a):focus-visible { outline:3px solid #b9b5f7; outline-offset:3px; }
@keyframes review-spin { to { transform:rotate(360deg); } }
@media(prefers-reduced-motion:reduce) { .review-card * { animation:none!important; transition:none!important; } }
@media(max-width:850px) { .review-card { padding:25px; }.d-levels { gap:9px; }.rating-description { font-size:9px; }.review-form-actions { flex-wrap:wrap; }.review-form-actions .d-primary { margin-left:auto; } }
@media(max-width:700px) { .review-card { padding:24px 20px; }.review-rating { padding:21px 4px 16px; }.review-section { margin-top:25px; }.rating-description { font-size:10px; }.review-form-heading h2 { font-size:16px; } }
@media(max-width:380px) { .rating-description { font-size:9px; }.review-card { padding:22px 17px; }.review-form-heading { gap:9px; }.review-form-heading h2 { font-size:15px; }.review-form-actions { flex-direction:column; align-items:stretch; }.review-form-actions .d-primary { margin:0; width:100%; }.review-form-actions p { justify-content:center; } }
</style>
