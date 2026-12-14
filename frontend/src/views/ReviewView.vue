<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ReviewForm from '../components/ReviewForm.vue'
import { dClient } from '../api/d.js'
const route = useRoute()
const orderId = computed(() => Number(route.params.orderId))
</script>
<template><main class="d-page"><RouterLink to="/orders">返回我的订单</RouterLink><h1>评价订单 #{{ orderId }}</h1><ReviewForm :client="dClient" :order-id="orderId" /></main></template>
