<script setup>
import { ref, watch, onUnmounted } from 'vue'
import CreditBadge from './CreditBadge.vue'
import { useCreditRefresh } from '../utils/useCreditRefresh.js'
const props = defineProps({ client: { type: Object, required: true }, userId: { type: Number, required: true }, refreshKey: { type: Number, default: 0 } })
const items = ref([]), total = ref(0), page = ref(1), loading = ref(false), error = ref('')
const reasons = { review: '交易评价', auto_review: '超时默认好评', no_show: '恶意爽约处罚', violation: '违规举报处罚', hidden_recalculation: '隐藏恶意评价后重算' }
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
    <p class="d-help">初始 100 分，范围 0～120 分。好评 +2，中评 0，差评 -5，超时默认好评 +1。恶意爽约或违规举报成立扣 10～20 分。</p>
    <h3>信用变动明细</h3>
    <div :aria-busy="loading">
      <p v-if="loading" role="status">正在加载信用明细…</p>
      <div v-else-if="error" role="alert"><p class="d-error">{{ error }}</p><button type="button" @click="load">重新加载</button></div>
      <p v-else-if="!items.length" class="d-notice">暂无信用变动记录。</p>
      <ol v-else class="d-credit-logs">
        <li v-for="entry in items" :key="entry.id">
          <div><strong>{{ reasons[entry.reasonType] || entry.reasonType }}</strong><span class="d-credit-delta">{{ entry.delta > 0 ? '+' : '' }}{{ entry.delta }} 分</span></div>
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
