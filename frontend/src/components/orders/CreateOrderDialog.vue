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
watch(() => props.modelValue, open => { if (open) { form.appointTime = ''; form.appointPlace = ''; fieldError.value = ''; submitError.value = '' } })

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
  <el-dialog class="m04-scope" :model-value="modelValue" title="发起购买申请" width="min(440px, calc(100vw - 28px))" :close-on-click-modal="!submitting" :show-close="!submitting" @update:model-value="close">
    <p class="dialog-intro">商品 #{{ itemId }} <span v-if="demoMode">· 开发演示数据</span> · 请先咨询卖家并约定交易时间和地点</p>
    <form class="create-form" @submit.prevent="submit">
      <label for="appoint-time">预约日期与时间</label>
      <input id="appoint-time" v-model="form.appointTime" type="datetime-local" :disabled="submitting" @input="fieldError = ''" />
      <label for="appoint-place">交易地点</label>
      <textarea id="appoint-place" v-model="form.appointPlace" rows="3" maxlength="100" placeholder="例如：图书馆南门" :disabled="submitting" @input="fieldError = ''"></textarea>
      <div class="field-meta"><span>请与卖家约定校园内的见面地点</span><span>{{ form.appointPlace.length }}/100</span></div>
      <p v-if="fieldError" class="form-error" role="alert">{{ fieldError }}</p>
      <p v-if="submitError" class="form-error" role="alert">{{ submitError }}</p>
      <div class="dialog-actions"><button type="button" class="action-btn" :disabled="submitting" @click="close">返回</button><button type="submit" class="action-btn primary" :disabled="submitting">{{ submitting ? '提交中…' : '提交申请' }}</button></div>
    </form>
  </el-dialog>
</template>
