<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { summarizeConversation } from '../../api/m14/index.js'
import { agreementLabel, reasonText } from '../../composables/useAiAvailability.js'

const props = defineProps({
  conversationId: { type: [Number, String], required: true },
  itemId: { type: [Number, String], default: null },
  itemTitle: { type: String, default: '' },
  eligible: Boolean,
  usable: Boolean,
  available: { type: Boolean, default: true }
})
const emit = defineEmits(['degraded'])
const open = ref(false), summary = ref(null), loading = ref(false), error = ref('')
const fields = [
  { key: 'price', label: '交易价格' },
  { key: 'appointmentTime', label: '面交时间' },
  { key: 'meetingPlace', label: '面交地点' }
]
let generation = 0
function close() {
  ++generation
  open.value = false; loading.value = false; summary.value = null; error.value = ''
}
watch(() => props.conversationId, close, { immediate: true })
onBeforeUnmount(() => { ++generation })
function show() {
  if (!props.eligible || !props.usable) return
  open.value = true
  load()
}
async function load() {
  if (!open.value || !props.eligible || !props.usable || loading.value) return
  const current = ++generation
  loading.value = true; error.value = ''; summary.value = null
  try {
    const result = await summarizeConversation(Number(props.conversationId))
    if (current !== generation) return
    if (result.degraded) {
      error.value = result.reason === 'USER_RATE_LIMIT' && result.retryAfterSeconds > 0
        ? `操作过于频繁，请约 ${Math.ceil(result.retryAfterSeconds)} 秒后重试。` : reasonText(result.reason)
      emit('degraded', result.reason, result.retryAfterSeconds)
    } else summary.value = result
  } catch (failure) {
    if (current === generation) error.value = failure.message || '摘要加载失败，请稍后重试。'
  } finally { if (current === generation) loading.value = false }
}
function statusOf(field) {
  return ['CONFIRMED', 'UNCONFIRMED', 'NOT_MENTIONED', 'CONFLICT'].includes(field?.status)
    ? field.status : 'UNCONFIRMED'
}
function valueOf(field) {
  const status = statusOf(field)
  if (status === 'NOT_MENTIONED') return '暂无相关约定'
  if (status === 'CONFLICT') return '双方说法存在分歧'
  return field?.value || '尚无明确内容'
}
const conclusion = computed(() => {
  if (!summary.value) return ''
  const states = fields.map(field => statusOf(summary.value[field.key]))
  // The current API summary repeats the three card values. Present the overall outcome here.
  const text = summary.value.summary || ''
  if (text && !/^价格(?:已确认|尚未确认|未提及|存在分歧)/.test(text)) return text
  if (states.includes('CONFLICT')) return '部分交易约定存在分歧，建议双方继续沟通后再确认。'
  if (states.every(state => state === 'CONFIRMED')) return '双方已确认主要交易约定，建议面交前再次核对。'
  if (states.every(state => state === 'NOT_MENTIONED')) return '当前会话尚未提及明确的交易约定。'
  return '部分交易约定仍需双方确认，建议继续通过站内消息沟通。'
})
</script>

<template>
  <div v-if="eligible || open" class="summary-entry">
    <button v-if="eligible && available" type="button" class="summary-trigger" :disabled="!usable" @click="show">一键会话摘要</button>
    <el-dialog :model-value="open" class="m14-summary-dialog" title="AI 会话摘要" width="min(620px, 94vw)"
      align-center destroy-on-close @update:model-value="value => { if (!value) close() }">
      <div class="summary-content">
        <p class="intro">根据当前可见聊天记录提取交易约定，供双方核对。</p>
        <div v-if="itemId" class="item-context">
          <span>关联商品</span><strong>{{ itemTitle || '商品 #' + itemId }}</strong>
        </div>
        <div v-if="loading" class="loading" role="status">
          <span class="spinner" aria-hidden="true"></span> 正在生成会话摘要…
        </div>
        <p v-else-if="error" class="error" role="alert">{{ error }}</p>
        <template v-else-if="summary">
          <div class="cards">
            <article v-for="field in fields" :key="field.key" class="info-card">
              <span class="field-icon" aria-hidden="true">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path v-if="field.key === 'price'" d="M4 7h9l7 7-6 6-10-10V7z M8 10h.01" />
                  <template v-else-if="field.key === 'appointmentTime'"><circle cx="12" cy="12" r="9" /><path d="M12 7v5l4 2" /></template>
                  <template v-else><path d="M19 10c0 5-7 11-7 11S5 15 5 10a7 7 0 1 1 14 0z" /><circle cx="12" cy="10" r="2" /></template>
                </svg>
              </span>
              <div class="field-body">
                <div class="field-head"><strong>{{ field.label }}</strong>
                  <span class="status" :class="statusOf(summary[field.key]).toLowerCase()">{{ agreementLabel(statusOf(summary[field.key])) }}</span>
                </div>
                <div class="field-value">{{ valueOf(summary[field.key]) }}</div>
              </div>
            </article>
          </div>
          <section class="conclusion">
            <h3>会话总结</h3><p>{{ conclusion }}</p>
            <small>摘要仅供参考，不会创建订单、修改交易信息或发送消息。请以双方实际沟通为准。</small>
            <small v-if="summary.truncated">部分较早消息未纳入摘要，请核对原始会话。</small>
          </section>
        </template>
      </div>
      <template #footer>
        <div class="summary-footer">
          <button type="button" class="retry" :disabled="loading || !usable" @click="load">重新生成</button>
          <button type="button" class="done" @click="close">完成</button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.summary-entry { display:contents; }
.summary-trigger { border:1px solid #c7d2fe; color:#4338ca; background:#eef2ff; border-radius:10px; padding:10px 14px; min-height:44px; cursor:pointer; font:inherit; font-size:14px; font-weight:600; }
button:disabled { opacity:.55; cursor:not-allowed; }
.summary-content { color:#334155; overflow-wrap:anywhere; }
.intro { margin:0 0 14px; color:#64748b; font-size:14px; line-height:1.6; }
.item-context { display:flex; align-items:center; gap:10px; padding:10px 12px; margin-bottom:16px; background:#eef2ff; border-radius:10px; color:#3730a3; font-size:13px; }
.item-context span { color:#6366a1; flex:none; }
.cards { display:grid; gap:10px; }
.info-card { display:flex; align-items:flex-start; gap:12px; padding:13px; border:1px solid #e2e8f0; background:white; border-radius:14px; }
.field-icon { display:grid; place-items:center; width:36px; height:36px; flex:none; border-radius:11px; color:#4f46e5; background:#eef2ff; }
.field-body { min-width:0; flex:1; }.field-head { display:flex; align-items:center; justify-content:space-between; gap:8px; flex-wrap:wrap; }
.field-head strong { font-size:14px; }.field-value { margin-top:5px; font-size:14px; line-height:1.5; }
.status { font-size:12px; padding:3px 9px; border-radius:20px; font-weight:600; }
.confirmed { color:#166534; background:#dcfce7; }.unconfirmed { color:#9a3412; background:#ffedd5; }
.not_mentioned { color:#475569; background:#e2e8f0; }.conflict { color:#991b1b; background:#fee2e2; }
.conclusion { margin-top:16px; padding:14px; border-radius:14px; background:#f1f5ff; }
.conclusion h3 { margin:0 0 6px; font-size:15px; color:#3730a3; }.conclusion p { margin:0 0 7px; line-height:1.6; font-size:14px; }
.conclusion small { display:block; color:#64748b; line-height:1.6; font-size:12px; }
.loading { display:flex; align-items:center; justify-content:center; gap:10px; min-height:130px; color:#4f46e5; }
.spinner { width:18px; height:18px; border:2px solid #c7d2fe; border-top-color:#4f46e5; border-radius:50%; animation:spin .8s linear infinite; }
@keyframes spin { to { transform:rotate(360deg); } }
@media (prefers-reduced-motion:reduce) { .spinner { animation:none; } }
.error { padding:12px; color:#9a3412; background:#fff7ed; border-radius:10px; }
.summary-footer { display:flex; justify-content:flex-end; gap:10px; }
.summary-footer button { padding:9px 18px; border-radius:10px; cursor:pointer; font:inherit; }
.retry { color:#4338ca; border:1px solid #c7d2fe; background:white; }.done { color:white; border:1px solid #4f46e5; background:#4f46e5; }
</style>

<style>
.m14-summary-dialog.el-dialog {
  display:flex; flex-direction:column; margin:auto !important; padding:0; overflow:hidden;
  max-height:calc(100vh - 32px); max-height:calc(100dvh - 32px); border-radius:20px;
}
.m14-summary-dialog .el-dialog__header { flex:none; margin:0; padding:17px 50px 17px 20px; background:#eef2ff; border-bottom:1px solid #dce3ff; }
.m14-summary-dialog .el-dialog__title { color:#3730a3; font-weight:650; font-size:17px; }
.m14-summary-dialog .el-dialog__headerbtn { top:8px; right:8px; }
.m14-summary-dialog .el-dialog__body { min-height:0; overflow-y:auto; padding:18px 20px; background:#f5f7fc; }
.m14-summary-dialog .el-dialog__footer { flex:none; padding:12px 20px; border-top:1px solid #e2e8f0; background:white; }
</style>
