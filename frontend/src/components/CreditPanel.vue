<script setup>
import { ref, watch, onUnmounted } from 'vue'
import CreditBadge from './CreditBadge.vue'
import StatusMessage from './StatusMessage.vue'
import { useCreditRefresh } from '../utils/useCreditRefresh.js'
const props = defineProps({ client: { type: Object, required: true }, userId: { type: Number, required: true }, refreshKey: { type: Number, default: 0 } })
const items = ref([]), total = ref(0), page = ref(1), loading = ref(false), error = ref('')
const reasons = { review: '交易评价', auto_review: '超时默认好评', no_show: '恶意爽约处罚', no_show_penalty: '恶意爽约处罚', violation: '违规举报处罚', violation_penalty: '违规举报处罚', hidden_recalculation: '隐藏恶意评价后重算', review_hidden_recalc: '隐藏恶意评价后重算' }
let generation = 0
async function load() {
  const token = ++generation; loading.value = true; error.value = ''
  items.value = []; total.value = 0
  try {
    const result = await props.client.creditLogs({ page: page.value, pageSize: 10 })
    if (token === generation) { items.value = result.items; total.value = result.total }
  } catch (e) { if (token === generation) error.value = e.message }
  finally { if (token === generation) loading.value = false }
}
function turn(delta) { page.value += delta; load() }
watch(() => [props.userId, props.refreshKey], () => { page.value = 1; load() }, { immediate: true })
useCreditRefresh(() => props.userId, () => { page.value = 1; load() })
onUnmounted(() => { generation++ })
</script>

<template>
  <section class="d-credit-panel ui-card" aria-labelledby="credit-title">
    <header class="ui-heading credit-heading">
      <h1 id="credit-title">我的信誉分</h1>
      <p>查看当前信誉等级和每一次分数变动。</p>
    </header>
    <section class="credit-overview" aria-labelledby="credit-overview-title">
      <h2 id="credit-overview-title">信誉概览</h2>
      <CreditBadge :client="client" :user-id="userId" :refresh-key="refreshKey" />
      <p class="credit-help">初始 100 分，范围 0～120 分。主动好评 +2，中评 0，差评 -5，超过 7 天默认好评 +1。举报成立：恶意爽约、虚假信息及其他确认违规扣 10 分，站外引流 / 诈骗风险扣 20 分。分值超出范围按上下限截断，明细记录实际变动。</p>
      <p class="credit-help">100～120 分为“信用极好”，60～99 分为“信用良好”，0～59 分为“信用待观察”。管理员隐藏恶意评价后，系统剔除该评价并重算信誉分。</p>
    </section>
    <section class="credit-history" aria-labelledby="credit-history-title" :aria-busy="loading">
      <h2 id="credit-history-title">信用变动明细</h2>
      <p class="history-description">按记录查看变动原因、分数和时间。</p>
      <p v-if="loading" role="status">正在加载信用明细…</p>
      <div v-else-if="error" class="history-state"><StatusMessage kind="error">{{ error }}</StatusMessage><button class="m01-button" type="button" @click="load">重新加载</button></div>
      <p v-else-if="!items.length" class="history-empty">暂无信用变动记录。</p>
      <ol v-else class="d-credit-logs credit-logs">
        <li v-for="entry in items" :key="entry.id">
          <div class="entry-main">
            <strong>{{ entry.reasonType === 'review' && entry.requestedDelta === 1 ? '超时默认好评' : reasons[entry.reasonType] || entry.reasonType }}</strong>
            <p>变更后 {{ entry.balance }} 分 · 关联记录 #{{ entry.refId }}</p>
            <p v-if="entry.voided" class="credit-help">对应评价已隐藏，其计分权重已剔除；本条保留原始变动记录。</p>
          </div>
          <div class="entry-meta">
            <span class="d-credit-delta" :data-direction="entry.delta > 0 ? 'up' : entry.delta < 0 ? 'down' : 'neutral'">{{ entry.delta > 0 ? '+' : '' }}{{ entry.delta }} 分</span>
            <time :datetime="entry.createdAt">{{ entry.createdAt?.replace('T', ' ').slice(0, 19) }}</time>
          </div>
        </li>
      </ol>
      <nav v-if="total > 10 && !loading" class="d-pagination" aria-label="信用明细分页">
        <button class="m01-button" type="button" :disabled="page === 1" @click="turn(-1)">上一页</button><span>第 {{ page }} 页，共 {{ total }} 条</span><button class="m01-button" type="button" :disabled="page * 10 >= total" @click="turn(1)">下一页</button>
      </nav>
    </section>
  </section>
</template>

<style scoped>
.d-credit-panel { min-width: 0; color: #334155; }
.credit-heading { margin-bottom: 24px; }
.credit-overview, .credit-history { min-width: 0; border-top: 1px solid #edf0f5; padding-top: 22px; }
.credit-history { margin-top: 24px; }
h2 { margin: 0; color: #1e293b; font-size: 16px; font-weight: 600; }
.credit-overview :deep(.d-credit-badge) {
  display: flex; align-items: baseline; flex-wrap: wrap; gap: 10px;
  margin: 12px 0; padding: 0; border: 0; background: transparent;
  color: #475569; font-size: 14px;
}
.credit-overview :deep(.d-credit-badge strong) { color: #1e293b; font-size: 30px; font-weight: 600; }
.credit-overview :deep(.d-credit-label) { background: #eef2ff; color: #4338ca; font-size: 12px; padding: 3px 8px; border-radius: 6px; }
.credit-overview :deep(.d-credit-label[data-low="true"]) { background: #fff0d6; color: #75440c; }
.credit-overview :deep(.d-credit-warning) { color: #75440c; font-size: 13px; line-height: 1.6; }
.credit-help, .history-description { color: #64748b; font-size: 12px; line-height: 1.7; margin: 8px 0 0; overflow-wrap: anywhere; }
.history-description { margin-bottom: 16px; }
.credit-logs { margin: 0; }
.credit-logs li { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; padding: 15px 0; border-bottom: 1px solid #edf0f5; }
.credit-logs li:first-child { border-top: 1px solid #edf0f5; }
.credit-logs li > .entry-main { display: block; min-width: 0; overflow-wrap: anywhere; }
.entry-main strong { color: #1e293b; font-size: 14px; font-weight: 600; }
.entry-main p { margin: 5px 0 0; font-size: 12px; color: #64748b; line-height: 1.6; }
.entry-meta { display: grid; justify-items: end; gap: 5px; flex-shrink: 0; }
.entry-meta time { color: #64748b; font-size: 12px; }
.d-credit-delta { font-size: 14px; font-weight: 600; color: #475569; }
.d-credit-delta[data-direction="up"] { color: #047857; }
.d-credit-delta[data-direction="down"] { color: #b42335; }
.history-empty { padding: 24px 0; color: #64748b; font-size: 13px; }
.history-state { display: grid; justify-items: start; gap: 10px; }
.d-pagination { display: flex; align-items: center; justify-content: flex-end; flex-wrap: wrap; gap: 10px; margin-top: 18px; color: #64748b; font-size: 12px; }
.d-pagination .m01-button, .history-state .m01-button { min-height: 36px; padding: 6px 12px; font-size: 13px; }
.m01-button:disabled { opacity: .55; }
@media (max-width: 760px) {
  .credit-logs li { flex-wrap: wrap; }
  .entry-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 12px; }
  .d-pagination { justify-content: flex-start; }
}
</style>
