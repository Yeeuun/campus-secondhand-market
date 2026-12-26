<script setup>
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { createOrder } from '../../api/orders.js'
import { orderErrorMessage } from '../../utils/orderErrors.js'

const props = defineProps({ modelValue: Boolean, itemId: { type: [Number, String], required: true }, demoMode: Boolean })
const emit = defineEmits(['update:modelValue', 'created', 'conflict'])
const form = reactive({ appointTime: '', appointPlace: '' })
const submitting = ref(false)
const fieldError = ref('')
const submitError = ref('')
async function demoStore() {
  if (!import.meta.env.DEV) throw new Error('演示模式仅限开发环境')
  return import('../../utils/demoOrders.js')
}
const close = () => { if (!submitting.value) emit('update:modelValue', false) }
function localTodayStart() {
  const now = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T00:00`
}
const minAppointment = ref(localTodayStart())
watch(() => props.modelValue, open => { if (open) { minAppointment.value = localTodayStart(); form.appointTime = ''; form.appointPlace = ''; fieldError.value = ''; submitError.value = '' } })

function validate() {
  const itemId = Number(props.itemId)
  if (!Number.isSafeInteger(itemId) || itemId < 1) return '商品编号无效'
  if (!form.appointTime || !Number.isFinite(new Date(form.appointTime).getTime()) || new Date(form.appointTime).getTime() <= Date.now()) return '预约时间必须晚于当前时间'
  if (!form.appointPlace.trim()) return '请填写交易地点'
  if (form.appointPlace.trim().length > 100) return '交易地点不能超过 100 个字符'
  return ''
}

async function submit() {
  if (submitting.value) return
  fieldError.value = validate()
  submitError.value = ''
  if (fieldError.value) return
  submitting.value = true
  try {
    const body = { itemId: Number(props.itemId), appointTime: `${form.appointTime}:00`, appointPlace: form.appointPlace.trim() }
    const result = props.demoMode
      ? (await demoStore()).demoCreate(body)
      : await createOrder(body)
    ElMessage.success(props.demoMode ? '演示申请已创建' : '购买申请已提交')
    emit('created', result)
    emit('update:modelValue', false)
  } catch (failure) {
    submitError.value = orderErrorMessage(failure)
    ElMessage.error(submitError.value)
    if (failure?.status === 409) emit('conflict')
  } finally { submitting.value = false }
}
</script>

<template>
  <el-dialog class="m04-scope m04-create-order-dialog" :model-value="modelValue" title="发起购买申请" width="min(480px, calc(100vw - 28px))" :close-on-click-modal="!submitting" :show-close="!submitting" @update:model-value="close">
    <p class="dialog-intro">商品 #{{ itemId }} <span v-if="demoMode">· 开发演示数据</span> · 请先咨询卖家并约定交易时间和地点</p>
    <form class="create-form" @submit.prevent="submit">
      <label for="appoint-time">预约日期与时间</label>
      <input id="appoint-time" v-model="form.appointTime" type="datetime-local" :min="minAppointment"
        :disabled="submitting" @input="fieldError = ''" />
      <label for="appoint-place">交易地点</label>
      <textarea id="appoint-place" v-model="form.appointPlace" rows="3" maxlength="100" placeholder="例如：图书馆南门" :disabled="submitting" @input="fieldError = ''"></textarea>
      <div class="field-meta"><span>请与卖家约定校园内的见面地点</span><span>{{ form.appointPlace.length }}/100</span></div>
      <p v-if="fieldError" class="form-error" role="alert">{{ fieldError }}</p>
      <p v-if="submitError" class="form-error" role="alert">{{ submitError }}</p>
      <div class="dialog-actions"><button type="button" class="action-btn" :disabled="submitting" @click="close">返回</button><button type="submit" class="action-btn primary" :disabled="submitting">{{ submitting ? '提交中…' : '提交申请' }}</button></div>
    </form>
  </el-dialog>
</template>

<style scoped>
:global(.m04-create-order-dialog.el-dialog) { padding: 24px; border: 1px solid #e3e8f1; border-radius: 20px; background: #fff; color: #1e293b; box-shadow: 0 16px 48px #253b6426; }
:global(.m04-create-order-dialog .el-dialog__header) { margin: 0; padding: 0 30px 16px 0; border-bottom: 1px solid #edf0f5; }
:global(.m04-create-order-dialog .el-dialog__title) { color: #1e293b; font-size: 19px; font-weight: 600; }
:global(.m04-create-order-dialog .el-dialog__headerbtn) { top: 12px; right: 12px; }
:global(.m04-create-order-dialog .el-dialog__body) { padding: 16px 0 0; }
.dialog-intro { margin: 0 0 16px; color: #64748b; font-size: 13px; line-height: 1.65; }
.create-form { gap: 10px; }
.create-form label { margin-top: 4px; color: #334155; font-size: 13px; font-weight: 600; }
.create-form input[type="datetime-local"] { width: 100%; min-width: 0; height: 44px; padding: 0 12px; border: 1px solid #d5dfeb; border-radius: 11px; background: #fff; color: #334155; font: inherit; font-size: 14px; }
.create-form input[type="datetime-local"]:focus { outline: 1px solid #6366f1; border-color: #6366f1; }
.create-form input[type="datetime-local"]::-webkit-calendar-picker-indicator { cursor: pointer; opacity: .75; }
.create-form textarea { min-height: 88px; border-color: #d5dfeb; border-radius: 11px; padding: 11px 13px; resize: vertical; }
.create-form textarea:focus { outline: none; border-color: #6366f1; }
.field-meta { color: #64748b; }
.dialog-actions { margin-top: 10px; gap: 10px; }
.dialog-actions .action-btn { min-height: 40px; padding: 0 17px; border: 1px solid #d5dfeb; border-radius: 11px; background: #fff; color: #475569; font-size: 13px; }
.dialog-actions .action-btn:hover:not(:disabled) { background: #f1f5ff; border-color: #bec9ef; }
.dialog-actions .action-btn.primary { color: #fff; border-color: #4f46e5; background: #4f46e5; }
.dialog-actions .action-btn.primary:hover:not(:disabled) { background: #4338ca; }
@media (max-width: 560px) { :global(.m04-create-order-dialog.el-dialog) { padding: 18px; } }
</style>
