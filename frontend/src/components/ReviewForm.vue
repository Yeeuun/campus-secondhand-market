<script setup>
import { computed, ref, watch } from 'vue'
import { formatDateTime } from '../utils/orderPresentation.js'
const props = defineProps({ client: { type: Object, required: true }, orderId: { type: Number, required: true } })
const emit = defineEmits(['submitted', 'error'])
const level = ref(''), content = ref(''), files = ref([]), eligibility = ref(null), loading = ref(false), busy = ref(false), error = ref(''), saved = ref(false)
let generation = 0
const count = computed(() => [...content.value].length)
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
  <section class="d-review-form">
    <p v-if="loading" role="status">正在检查评价资格…</p>
    <div v-else-if="saved" role="status" class="d-success"><strong>评价已提交</strong><p>感谢你的反馈。每笔订单双方各可评价一次。</p></div>
    <template v-else>
      <p v-if="error" role="alert" class="d-error">{{ error }}</p>
      <button v-if="!eligibility && !loading" type="button" @click="load">重新检查</button>
      <p v-else-if="!eligibility.canReview" class="d-notice">{{ unavailable }}</p>
      <form v-else @submit.prevent="submit">
        <p class="d-help">订单完成后7天内可评价；超时未评默认好评。提交后不可修改或追评。</p>
        <p v-if="eligibility.deadline" class="d-help">截止时间：{{ formatDateTime(eligibility.deadline) }}（北京时间）</p>
        <fieldset :disabled="busy"><legend>这次交易体验如何？ <span aria-hidden="true">*</span></legend>
          <div class="d-levels"><label v-for="option in [{value:'good',label:'好评'},{value:'medium',label:'中评'},{value:'bad',label:'差评'}]" :key="option.value" :class="{selected:level===option.value}"><input v-model="level" type="radio" :value="option.value" :name="`review-level-${orderId}`">{{ option.label }}</label></div>
          <label class="d-field">评价内容（选填）<textarea v-model="content" rows="4" placeholder="商品情况、面交体验，分享给其他同学" /></label>
          <p class="d-count" :class="{'d-error':count>200}">{{ count }} / 200 字</p>
          <label class="d-field">交易返图（选填，最多3张）<input type="file" accept="image/jpeg,image/png" multiple :disabled="files.length>=3" @change="addImages"></label>
          <ul class="d-upload-list"><li v-for="(entry,index) in files" :key="index">
            <img v-if="entry.url" :src="entry.url" :alt="`返图 ${index+1}`"><span>{{ entry.file.name }}</span>
            <span v-if="entry.status==='uploading'" role="status">上传中…</span><span v-if="entry.error" role="alert" class="d-error">{{ entry.error }}</span>
            <button v-if="entry.status==='failed'" data-action="retry" type="button" @click="upload(entry)">重试</button>
            <button type="button" :disabled="entry.status==='uploading'" @click="files.splice(index,1)">移除</button>
          </li></ul>
          <button class="d-primary" type="submit" :disabled="busy || files.some(file=>file.status==='uploading')">{{ busy ? '正在提交…' : '提交评价' }}</button>
        </fieldset>
      </form>
    </template>
  </section>
</template>
