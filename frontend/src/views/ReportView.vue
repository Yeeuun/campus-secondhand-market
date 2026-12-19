<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ReportForm from '../components/ReportForm.vue'
import { dClient } from '../api/d.js'
import { reportReturnTarget } from '../utils/dPresentation.js'
import { reportTarget } from '../utils/reportTarget.js'
const route = useRoute()
const target = computed(() => reportTarget(route.query))
const type = computed(() => target.value.type)
const id = computed(() => target.value.id)
const orderId = computed(() => Number(route.query.orderId) || undefined)
const returnTarget = computed(() => reportReturnTarget(route.query))
const valid = computed(() => target.value.valid)
</script>
<template><main class="d-page"><RouterLink class="d-back" :to="returnTarget.path">← {{ returnTarget.label }}</RouterLink><h1>提交举报</h1><ReportForm v-if="valid" :client="dClient" :target-type="type" :target-id="id" :order-id="orderId" /><p v-else role="alert">请从商品、用户或订单页面选择举报对象。</p></main></template>

<style src="../d-styles.css"></style>
