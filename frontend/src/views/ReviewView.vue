<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ReviewForm from '../components/ReviewForm.vue'
import { dClient } from '../api/d.js'
const route = useRoute()
const orderId = computed(() => Number(route.params.orderId))
const valid = computed(() => Number.isSafeInteger(orderId.value) && orderId.value > 0)
</script>
<template><main class="d-page"><RouterLink class="d-back" to="/orders">← 返回我的订单</RouterLink><h1>评价订单 #{{ orderId }}</h1><ReviewForm v-if="valid" :client="dClient" :order-id="orderId" /><p v-else role="alert">请选择有效的订单后再评价。</p></main></template>

<style src="../d-styles.css"></style>
