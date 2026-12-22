<script setup>
import { ref, watch, onUnmounted } from 'vue'
import { useCreditRefresh } from '../utils/useCreditRefresh.js'
const props = defineProps({ client: { type: Object, required: true }, userId: { type: Number, required: true }, refreshKey: { type: Number, default: 0 }, compact: Boolean })
const summary = ref(null), error = ref(''), loading = ref(false)
let generation = 0
async function load() {
  const token = ++generation
  summary.value = null; error.value = ''; loading.value = true
  try { const value = await props.client.credit(props.userId); if (token === generation) summary.value = value }
  catch (e) { if (token === generation) error.value = e.message }
  finally { if (token === generation) loading.value = false }
}
watch(() => [props.userId, props.refreshKey], load, { immediate: true })
useCreditRefresh(() => props.userId, load)
onUnmounted(() => { generation++ })
</script>

<template>
  <section class="d-credit-badge" :class="{ 'd-credit-compact': compact }" aria-label="用户信誉" :aria-busy="loading">
    <span v-if="loading" role="status">正在加载信誉…</span>
    <div v-else-if="error" role="alert"><span>{{ error }}</span> <button type="button" @click="load">重试</button></div>
    <template v-else-if="summary">
      <svg v-if="compact" class="credit-shield" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3l8 3v5c0 5-4 8-8 10-4-2-8-5-8-10V6z M8 12l3 3 5-6" /></svg>
      <span>信誉分 <strong>{{ summary.score }}</strong> / 120</span>
      <span class="d-credit-label" :data-low="summary.lowCredit">{{ summary.label }}</span>
      <p v-if="summary.lowCredit" role="status" class="d-credit-warning">{{ summary.warning }}</p>
    </template>
  </section>
</template>

<style scoped>
.d-credit-badge.d-credit-compact { display:flex; align-items:center; flex-wrap:wrap; gap:5px; margin:0; padding:0; border:0; border-radius:0; background:transparent; color:#475569; font-size:13px; line-height:18px; }
.d-credit-compact .credit-shield { flex:none; color:#6366a5; }
.d-credit-compact strong { font-size:13px; font-weight:600; font-variant-numeric:tabular-nums; }
.d-credit-compact .d-credit-label { padding:1px 6px; border-radius:5px; background:#eef0ff; color:#48498d; font-size:11px; line-height:16px; }
.d-credit-compact .d-credit-label[data-low="true"] { background:#fff0d6; color:#75440c; }
.d-credit-compact .d-credit-warning { flex-basis:100%; margin:2px 0 0; color:#75440c; font-size:12px; line-height:18px; }
</style>
