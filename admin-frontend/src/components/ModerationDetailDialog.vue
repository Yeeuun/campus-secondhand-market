<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { adminApi } from '../api/adminApi.js'

const props = defineProps({ kind: String, row: Object })
const emit = defineEmits(['close', 'moderate', 'error'])
const loading = ref(true)
const error = ref('')
const target = ref(null)
const reason = ref('')
const closeButton = ref(null)
const previousFocus = document.activeElement
let active = true

const statusText = (row) => props.kind === 'review'
  ? (row.hidden ? '已隐藏' : '可见')
  : ({ open: '开放中', closed: '已关闭', off_shelf: '已强制关闭' })[row.status] || row.status || '—'
const statusClass = (row) => props.kind === 'review'
  ? (row.hidden ? 'status-disabled' : 'status-active')
  : ({ open: 'status-active', closed: 'status-muted', off_shelf: 'status-rejected' })[row.status] || 'status-muted'
const disposed = () => props.kind === 'review' ? Boolean(target.value?.hidden) : target.value?.status === 'off_shelf'

async function load() {
  loading.value = true
  error.value = ''
  reason.value = ''
  target.value = null
  try {
    const result = await adminApi.lookupModerationTarget(props.kind, props.row.id)
    if (active) target.value = result
  } catch (failure) {
    if (active) {
      error.value = failure.message || '详情加载失败'
      if (failure.status === 401 || failure.status === 403) emit('error', failure)
    }
  } finally {
    if (active) loading.value = false
  }
}
function submit() {
  if (!reason.value.trim() || disposed()) return
  emit('moderate', props.kind, props.row.id, reason.value.trim())
}
function onKeydown(event) {
  if (event.key === 'Escape') emit('close')
  if (event.key !== 'Tab') return
  const controls = [...event.currentTarget.querySelectorAll('button:not(:disabled), a[href], textarea:not(:disabled)')]
  const first = controls[0], last = controls.at(-1)
  if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus() }
  else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus() }
}
onMounted(() => { closeButton.value.focus(); load() })
onUnmounted(() => { active = false; previousFocus?.focus() })
</script>

<template>
  <div class="modal-backdrop" @click.self="emit('close')" @keydown="onKeydown">
    <section class="modal-card detail-card" role="dialog" aria-modal="true" aria-labelledby="moderation-detail-title" :aria-busy="loading">
      <div class="modal-heading">
        <div><span class="modal-eyebrow">内容治理</span><h3 id="moderation-detail-title">{{ kind === 'review' ? '评价详情' : '求购帖详情' }} #{{ row.id }}</h3></div>
        <button ref="closeButton" class="modal-close" aria-label="关闭详情" @click="emit('close')">×</button>
      </div>
      <p v-if="loading" role="status">正在加载详情…</p>
      <div v-else-if="error" role="alert"><p>{{ error }}</p><button class="button button-quiet" @click="load">重新加载</button></div>
      <template v-else-if="target">
        <div class="decision-context">
          <strong>当前状态 <span class="status" :class="statusClass(target)">{{ statusText(target) }}</span></strong>
          <p v-if="disposed()">该记录已处置，无需重复操作。</p>
          <p v-else>处置后会写入审计日志{{ kind === 'review' ? '并重新计算用户信誉分' : '' }}。</p>
        </div>
        <dl class="detail-fields">
          <template v-if="kind === 'review'">
            <dt>记录 ID</dt><dd>#{{ target.id }}</dd>
            <dt>关联订单</dt><dd>#{{ target.orderId }}</dd>
            <dt>评价等级</dt><dd>{{ target.level || '—' }}</dd>
            <dt>评价正文</dt><dd>{{ target.content || '无评价正文' }}</dd>
          </template>
          <template v-else>
            <dt>记录 ID</dt><dd>#{{ target.id }}</dd>
            <dt>标题</dt><dd>{{ target.title || '—' }}</dd>
            <dt>描述</dt><dd>{{ target.description || '—' }}</dd>
          </template>
        </dl>
        <label v-if="!disposed()" class="field-label">处置理由 <em>必填</em><textarea v-model="reason" maxlength="200" rows="3" placeholder="说明违规原因，便于发布者查看与后续追溯"></textarea></label>
        <div class="modal-actions">
          <button class="button button-quiet" @click="emit('close')">关闭</button>
          <button v-if="!disposed()" class="button button-danger-light" :disabled="!reason.trim()" @click="submit">{{ kind === 'review' ? '隐藏评价并重算信誉' : '确认强制关闭' }}</button>
        </div>
      </template>
    </section>
  </div>
</template>
