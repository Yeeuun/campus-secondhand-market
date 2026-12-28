<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ReportForm from '../components/ReportForm.vue'
import { dClient } from '../api/d.js'
import { reportReturnTarget } from '../utils/dPresentation.js'
import { canGoBack } from '../utils/backNavigation.js'
import { reportTarget } from '../utils/reportTarget.js'
const route = useRoute()
const router = useRouter()
const target = computed(() => reportTarget(route.query))
const type = computed(() => target.value.type)
const id = computed(() => target.value.id)
const orderId = computed(() => Number(route.query.orderId) || undefined)
const returnTarget = computed(() => reportReturnTarget(route.query))
const valid = computed(() => target.value.valid)
/**
 * 举报页是“弹层式”子页面：返回必须回退历史，不能 push 目标页，
 * 否则目标页的「返回上一页」会退回到本页，形成举报页 ↔ 目标页的循环。
 */
function goBack() {
  const back = String(window.history.state?.back || '')
  if (canGoBack(back)) router.back()
  else router.replace(returnTarget.value.path)
}
</script>
<template><main class="d-page"><button type="button" class="d-back d-back--plain" @click="goBack">← {{ returnTarget.label }}</button><h1>提交举报</h1><ReportForm v-if="valid" :client="dClient" :target-type="type" :target-id="id" :order-id="orderId" /><p v-else role="alert">请从商品、用户或订单页面选择举报对象。</p></main></template>

<style src="../d-styles.css"></style>

<style scoped>
.d-back--plain { min-height: 0; padding: 0; border: 0; background: transparent; color: #64748b; font-size: 13px; font-weight: 400; cursor: pointer; }
.d-back--plain:hover:not(:disabled) { border: 0; background: transparent; color: #4338ca; }
</style>
