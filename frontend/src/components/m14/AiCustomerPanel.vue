<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { askCustomer } from '../../api/m14/index.js'
import { AI_DISCLAIMER, reasonText, stripDisclaimer } from '../../composables/useAiAvailability.js'

const props = defineProps({
  itemId: { type: [Number, String], default: null },
  conversationId: { type: [Number, String], default: null },
  scene: { type: String, default: null },
  wantedAvailable: { type: Boolean, default: false },
  canConsult: { type: Boolean, default: true },
  usable: { type: Boolean, default: true },
  limited: { type: Boolean, default: false },
  retryAfterSeconds: { type: Number, default: null }
})
const emit = defineEmits(['consult', 'degraded', 'search', 'wanted'])
const question = ref(''), entries = ref([]), loading = ref(false), history = ref(null)
const quick = computed(() => props.scene === 'HOME'
  ? ['交易流程是什么？', '信誉分如何计算？', '如何举报？', '订单什么时候自动完成？']
  : props.itemId ? ['商品多少钱？', '商品成色怎么样？', '如何下单？'] : ['如何下单？', '订单什么时候自动完成？', '如何举报？'])
const length = computed(() => Array.from(question.value).length)
const canSend = computed(() => props.usable && !loading.value && !!question.value.trim() && length.value <= 500)
let generation = 0
watch(() => [props.itemId, props.conversationId, props.scene], () => {
  ++generation; question.value = ''; entries.value = []; loading.value = false
}, { immediate: true })
onBeforeUnmount(() => { ++generation })
function limitText(seconds) {
  return seconds > 0 ? `提问过于频繁，请约 ${Math.ceil(seconds)} 秒后重试。` : reasonText('USER_RATE_LIMIT')
}
function scrollLatest() {
  nextTick(() => { if (history.value) history.value.scrollTop = history.value.scrollHeight })
}
function input(event) {
  question.value = Array.from(event.target.value).slice(0, 500).join('')
  event.target.value = question.value
}
function keydown(event) {
  if (event.key !== 'Enter' || event.shiftKey || event.isComposing || event.keyCode === 229) return
  event.preventDefault()
  if (!event.repeat) send()
}
async function send() {
  if (!canSend.value) return
  const current = generation, text = question.value.trim(), index = entries.value.length
  const history = entries.value.filter(entry => !entry.pending && !entry.error && !entry.degraded)
    .slice(-4).map(entry => ({ question: entry.question, answer: entry.answer }))
  entries.value.push({ question: text, pending: true })
  question.value = ''; loading.value = true; scrollLatest()
  try {
    const result = await askCustomer({
      itemId: props.itemId == null ? null : Number(props.itemId),
      conversationId: props.conversationId == null ? null : Number(props.conversationId),
      ...(props.scene ? { scene: props.scene } : {}),
      history,
      question: text
    })
    if (current !== generation) return
    entries.value[index] = { question: text, ...result, pending: false }
    if (result.degraded) emit('degraded', result.reason, result.retryAfterSeconds)
  } catch (failure) {
    if (current === generation) entries.value[index] = { question: text, error: failure.message || '请求失败，请稍后重试。' }
  } finally {
    if (current === generation) { loading.value = false; scrollLatest() }
  }
}
</script>

<template>
  <section class="ai-chat" aria-label="智能客服">
    <div ref="history" class="chat-history" aria-live="polite" aria-relevant="additions text">
      <div class="chat-row assistant">
        <span class="avatar ai-avatar" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round">
            <rect x="4" y="7" width="16" height="13" rx="4" />
            <path d="M12 7V4m-2 0h4M8 16h8" /><circle cx="9" cy="12" r="1" /><circle cx="15" cy="12" r="1" />
          </svg>
        </span>
        <div class="bubble">{{ scene === 'HOME' ? '你好，我可以解答平台规则，也可以帮你处理简单计算和日常问题。' : '你好，我可以根据商品公开信息和平台规则协助解答，也欢迎提出日常问题。' }}</div>
      </div>
      <div v-if="!entries.length" class="quick">
        <button v-for="text in quick" :key="text" type="button" :disabled="!usable || loading" @click="question = text">{{ text }}</button>
      </div>
      <template v-for="(entry, index) in entries" :key="index">
        <div class="chat-row user">
          <span class="avatar user-avatar" aria-hidden="true">我</span>
          <div class="bubble">{{ entry.question }}</div>
        </div>
        <div class="chat-row assistant">
          <span class="avatar ai-avatar" aria-hidden="true">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round">
              <rect x="4" y="7" width="16" height="13" rx="4" />
              <path d="M12 7V4m-2 0h4M8 16h8" /><circle cx="9" cy="12" r="1" /><circle cx="15" cy="12" r="1" />
            </svg>
          </span>
          <div class="bubble">
            <div v-if="entry.pending" class="typing" role="status" aria-label="正在生成回答"><i></i><i></i><i></i></div>
            <template v-else>
              <p v-if="entry.error || entry.degraded" class="notice">{{ entry.error || (entry.reason === 'USER_RATE_LIMIT' ? limitText(entry.retryAfterSeconds) : reasonText(entry.reason)) }}</p>
              <p v-if="scene === 'HOME' && entry.guidance === 'WANTED' && !wantedAvailable" class="reply">当前版本尚未接入求购专区，可先使用首页搜索筛选。</p>
              <p v-else-if="entry.answer" class="reply">{{ stripDisclaimer(entry.answer, entry.disclaimer || AI_DISCLAIMER) }}</p>
              <div v-if="entry.sources?.length || entry.disclaimer" class="meta">
                <span v-if="entry.sources?.length">来源：{{ entry.sources.map(source => source.label).join('、') }}</span>
                <span v-if="entry.disclaimer">{{ entry.disclaimer }}</span>
              </div>
              <slot name="answer-extra" :entry="entry" />
              <button v-if="scene === 'HOME' && entry.guidance === 'WANTED' && wantedAvailable" type="button" class="consult" @click="emit('wanted')">前往求购专区</button>
              <button v-else-if="scene === 'HOME' && (entry.guidance === 'SEARCH' || (entry.guidance === 'WANTED' && !wantedAvailable))" type="button" class="consult" @click="emit('search')">前往首页搜索筛选</button>
              <button v-else-if="canConsult && scene !== 'HOME' && entry.needsHuman && (itemId || conversationId)" type="button" class="consult" @click="emit('consult')">咨询卖家</button>
            </template>
          </div>
        </div>
      </template>
    </div>
    <form class="composer" @submit.prevent="send">
      <p v-if="!usable" class="notice" role="status">{{ limited ? limitText(retryAfterSeconds) : '暂时无法继续提问，请稍后重试。' }}</p>
      <label class="sr-only" for="m14-question">输入问题</label>
      <textarea id="m14-question" :value="question" rows="2" :disabled="!usable || loading"
        placeholder="输入问题，Enter 发送，Shift+Enter 换行" @input="input" @keydown="keydown" />
      <div class="footer"><small>{{ length }}/500 字</small><button type="submit" :disabled="!canSend">{{ loading ? '回答中…' : '发送' }}</button></div>
    </form>
  </section>
</template>

<style scoped>
.ai-chat { display:flex; flex-direction:column; height:100%; min-height:0; color:#334155; font-size:14px; }
.chat-history { flex:1; min-height:0; overflow-y:auto; overscroll-behavior:contain; padding:20px 24px; }
.chat-row { display:flex; align-items:flex-start; gap:10px; margin-bottom:16px; }
.chat-row.user { flex-direction:row-reverse; }
.avatar { width:34px; height:34px; flex:0 0 34px; display:grid; place-items:center; border-radius:12px; font-weight:600; }
.ai-avatar { background:#4f46e5; color:white; }
.ai-avatar svg { width:22px; height:22px; }
.user-avatar { background:#e0e7ff; color:#4338ca; }
.bubble { min-width:0; max-width:min(78%, 520px); padding:10px 14px; border-radius:4px 16px 16px 16px; background:#fff; border:1px solid #e3e8f1; line-height:1.65; overflow-wrap:anywhere; white-space:pre-wrap; }
.user .bubble { background:#4f46e5; color:white; border-color:#4f46e5; border-radius:16px 4px 16px 16px; }
.quick { display:flex; flex-wrap:wrap; gap:8px; margin:0 0 16px 44px; }
.quick button,.consult { border:1px solid #dce2ec; background:#fff; color:#475569; border-radius:12px; padding:6px 12px; cursor:pointer; font:inherit; font-size:13px; }
.quick button:hover:not(:disabled),.consult:hover { color:#4338ca; background:#f1f5ff; border-color:#bec9ef; }
.reply,.notice { margin:0; }
.meta { display:grid; gap:2px; margin-top:6px; color:#64748b; font-size:12px; line-height:1.5; white-space:normal; }
.consult { margin-top:8px; }
.notice { color:#92400e; font-size:13px; }
.typing { display:flex; gap:4px; align-items:center; min-height:20px; }
.typing i { width:7px; height:7px; border-radius:50%; background:#818cf8; animation:pulse 1s infinite ease-in-out; }
.typing i:nth-child(2) { animation-delay:.15s; }.typing i:nth-child(3) { animation-delay:.3s; }
@keyframes pulse { 0%,80%,100% { opacity:.35; transform:translateY(0); } 40% { opacity:1; transform:translateY(-3px); } }
@media (prefers-reduced-motion:reduce) { .typing i { animation:none; } }
.composer { flex:none; padding:12px 24px; background:white; border-top:1px solid #edf0f5; }
textarea { box-sizing:border-box; display:block; width:100%; max-height:100px; padding:9px 12px; border:1px solid #dce2ec; border-radius:12px; font:inherit; resize:none; }
textarea:focus { outline:2px solid #a5b4fc; outline-offset:1px; }
.footer { display:flex; align-items:center; justify-content:space-between; margin-top:8px; }
small { color:#64748b; font-size:12px; }
.footer button { min-height:38px; background:#4f46e5; color:white; border:0; border-radius:12px; padding:8px 16px; cursor:pointer; font:inherit; font-size:13px; font-weight:600; }
.footer button:hover:not(:disabled) { background:#4338ca; }
button:focus-visible { outline:2px solid #4f46e5; outline-offset:2px; }
button:disabled { opacity:.55; cursor:not-allowed; }
.sr-only { position:absolute; width:1px; height:1px; overflow:hidden; clip-path:inset(50%); }
@media(max-width:480px) { .chat-history,.composer { padding:12px 14px; }.bubble { max-width:82%; padding:8px 10px; }.avatar { width:28px; height:28px; flex-basis:28px; border-radius:9px; }.quick { margin-left:38px; } }
</style>
