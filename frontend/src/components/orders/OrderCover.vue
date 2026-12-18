<script setup>
import { computed, ref, watch } from 'vue'
const props = defineProps({ src: String, title: String })
const failed = ref(false)
watch(() => props.src, () => { failed.value = false })
const safe = computed(() => typeof props.src === 'string' && (props.src.startsWith('/uploads/') || /^https?:\/\//i.test(props.src)))
</script>

<template>
  <div class="order-cover">
    <img v-if="safe && !failed" :src="src" :alt="title || '商品封面'" @error="failed = true" />
    <span v-else aria-label="暂无商品封面">暂无图片</span>
  </div>
</template>
