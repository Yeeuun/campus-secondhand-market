<script setup>
import { ref, watch, onUnmounted } from 'vue'
const props = defineProps({ client: { type: Object, required: true }, reviewId: { type: Number, required: true } })
const emit = defineEmits(['hidden'])
const reason = ref(''), busy = ref(false), error = ref(''), done = ref(false)
let generation = 0
watch(() => props.reviewId, () => { generation++; reason.value = ''; error.value = ''; done.value = false; busy.value = false })
onUnmounted(() => { generation++ })
async function hide() {
  if (busy.value || done.value) return
  if (!reason.value.trim()) { error.value = '请填写核查原因'; return }
  const token = ++generation
  busy.value = true; error.value = ''
  try {
    const summary = await props.client.hideReview(props.reviewId, reason.value.trim())
    if (token === generation) { done.value = true; emit('hidden', summary) }
  } catch (e) { if (token === generation) error.value = e.message }
  finally { if (token === generation) busy.value = false }
}
</script>

<template>
  <form class="d-credit-hide" @submit.prevent="hide">
    <p>已核实为恶意刷分、广告或言语辱骂的评价可以隐藏，系统将保留审计记录并重算信誉分。</p>
    <label class="d-field">核查原因<textarea v-model="reason" required maxlength="500" :disabled="busy || done" /></label>
    <p v-if="error" role="alert" class="d-error">{{ error }}</p>
    <p v-if="done" role="status">评价已隐藏，信誉分已重算。</p>
    <button v-else type="submit" :disabled="busy">{{ busy ? '正在隐藏并重算…' : '隐藏恶意评价并重算' }}</button>
  </form>
</template>
