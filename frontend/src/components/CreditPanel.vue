<script setup>
import { ref, watch, onUnmounted } from 'vue'
import CreditBadge from './CreditBadge.vue'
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
  <section class="d-credit-panel">
    <h2>我的信誉分</h2>
    <CreditBadge :client="client" :user-id="userId" :refresh-key="refreshKey" />
    <p class="d-help">初始 100 分，范围 0～120 分。主动好评 +2，中评 0，差评 -5，超过 7 天默认好评 +1。举报成立：恶意爽约、虚假信息及其他确认违规扣 10 分，站外引流 / 诈骗风险扣 20 分。分值超出范围按上下限截断，明细记录实际变动。</p>
    <p class="d-help">100～120 分为“信用极好”，60～99 分为“信用良好”，0～59 分为“信用待观察”。管理员隐藏恶意评价后，系统剔除该评价并重算信誉分。</p>
    <h3>信用变动明细</h3>
    <div :aria-busy="loading">
      <p v-if="loading" role="status">正在加载信用明细…</p>
      <div v-else-if="error" role="alert"><p class="d-error">{{ error }}</p><button type="button" @click="load">重新加载</button></div>
      <p v-else-if="!items.length" class="d-notice">暂无信用变动记录。</p>
      <ol v-else class="d-credit-logs">
        <li v-for="entry in items" :key="entry.id">
          <div><strong>{{ entry.reasonType === 'review' && entry.requestedDelta === 1 ? '超时默认好评' : reasons[entry.reasonType] || entry.reasonType }}</strong><span class="d-credit-delta">{{ entry.delta > 0 ? '+' : '' }}{{ entry.delta }} 分</span></div>
          <p>变更后 {{ entry.balance }} 分 · 关联记录 #{{ entry.refId }}</p>
          <p v-if="entry.voided" class="d-help">对应评价已隐藏，其计分权重已剔除；本条保留原始变动记录。</p>
          <time :datetime="entry.createdAt">{{ entry.createdAt?.replace('T', ' ').slice(0, 19) }}</time>
        </li>
      </ol>
      <nav v-if="total > 10 && !loading" class="d-pagination" aria-label="信用明细分页">
        <button type="button" :disabled="page === 1" @click="turn(-1)">上一页</button><span>第 {{ page }} 页，共 {{ total }} 条</span><button type="button" :disabled="page * 10 >= total" @click="turn(1)">下一页</button>
      </nav>
    </div>
  </section>
</template>
