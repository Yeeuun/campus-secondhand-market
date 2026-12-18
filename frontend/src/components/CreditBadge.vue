<script setup>
import { ref, watch, onUnmounted } from 'vue'
import { useCreditRefresh } from '../utils/useCreditRefresh.js'
const props = defineProps({ client: { type: Object, required: true }, userId: { type: Number, required: true }, refreshKey: { type: Number, default: 0 } })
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
  <section class="d-credit-badge" aria-label="用户信誉" :aria-busy="loading">
    <span v-if="loading" role="status">正在加载信誉…</span>
    <div v-else-if="error" role="alert"><span>{{ error }}</span> <button type="button" @click="load">重试</button></div>
    <template v-else-if="summary">
      <span>信誉分 <strong>{{ summary.score }}</strong> / 120</span>
      <span class="d-credit-label" :data-low="summary.lowCredit">{{ summary.label }}</span>
      <p v-if="summary.lowCredit" role="status" class="d-credit-warning">{{ summary.warning }}</p>
    </template>
  </section>
</template>
