<script setup>
import { computed, ref, watch } from 'vue'
const props = defineProps({ client: { type: Object, required: true }, targetType: { type: String, required: true }, targetId: { type: Number, required: true }, orderId: { type: Number, default: undefined } })
const emit = defineEmits(['submitted', 'error'])
const reason = ref(''), description = ref(''), linkedOrder = ref(''), busy = ref(false), saved = ref(false), duplicate = ref(false), error = ref('')
let generation = 0
watch(() => [props.targetType, props.targetId, props.orderId], () => { generation++; reason.value = ''; description.value = ''; linkedOrder.value = ''; saved.value = false; duplicate.value = false; error.value = '' })
const count = computed(() => [...description.value].length)
const fixedOrder = computed(() => props.targetType === 'order' ? props.targetId : props.orderId)
async function submit() {
  if (busy.value) return
  if (!reason.value) { error.value = '请选择举报原因。'; return }
  if (count.value > 200) { error.value = '补充说明不能超过200字。'; return }
  const orderId = fixedOrder.value || (linkedOrder.value ? Number(linkedOrder.value) : undefined)
  if (['trade_dispute', 'no_show'].includes(reason.value) && (!Number.isSafeInteger(orderId) || orderId <= 0)) { error.value = '交易纠纷或恶意爽约请填写关联订单号。'; return }
  busy.value = true; error.value = ''; const token = generation
  try {
    const result = await props.client.submitReport({ targetType: props.targetType, targetId: props.targetId, orderId, reason: reason.value, description: description.value })
    if (token === generation) { duplicate.value = result.duplicate === true; saved.value = true; emit('submitted', result) }
  } catch (e) { if (token === generation) { error.value = e.message; emit('error', e) } }
  finally { busy.value = false }
}
</script>

<template>
  <section class="d-report-form">
    <div v-if="saved" role="status" class="d-success"><strong>{{ duplicate ? '你已举报过该对象' : '举报已提交' }}</strong><p>{{ duplicate ? '已保留你在24小时内提交的举报，无需重复提交。' : '管理员将核实并处理，感谢你的反馈。' }}</p></div>
    <form v-else @submit.prevent="submit">
      <p class="d-help">请如实说明情况，举报提交后由管理员判断与处置。</p>
      <p v-if="error" role="alert" class="d-error">{{ error }}</p>
      <fieldset :disabled="busy"><legend>举报信息</legend>
        <label class="d-field">举报原因 *<select v-model="reason"><option value="" disabled>请选择原因</option><option value="no_show">恶意爽约</option><option value="offsite_fraud">站外引流 / 诈骗风险</option><option value="false_information">虚假信息</option><option value="prohibited_item">违禁物品</option><option value="harassment">辱骂骚扰</option><option value="trade_dispute">交易纠纷</option><option value="other">其他</option></select></label>
        <label v-if="['trade_dispute', 'no_show'].includes(reason) && !fixedOrder" class="d-field">关联订单号 *<input v-model="linkedOrder" type="number" min="1" step="1" placeholder="填写你参与的订单号"></label>
        <p v-if="fixedOrder" class="d-help">关联订单：#{{ fixedOrder }}</p>
        <label class="d-field">补充说明（选填）<textarea v-model="description" rows="4" placeholder="描述具体问题，方便管理员核实" /></label>
        <p class="d-count" :class="{'d-error':count>200}">{{ count }} / 200 字</p>
        <button type="submit" class="d-primary" :disabled="busy">{{ busy ? '正在提交…' : '提交举报' }}</button>
      </fieldset>
    </form>
  </section>
</template>
