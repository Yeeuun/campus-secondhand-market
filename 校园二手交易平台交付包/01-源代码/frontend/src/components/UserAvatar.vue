<script setup>
import { computed, ref, watch } from 'vue'
const props = defineProps({ url: { type: String, default: null }, nickname: { type: String, default: '同学' }, size: { type: Number, default: 48 } })
const broken = ref(false)
watch(() => props.url, () => { broken.value = false })
const initial = computed(() => [...(props.nickname || '同学')][0])
</script>

<template>
  <span class="avatar" :style="{ width: `${size}px`, height: `${size}px`, fontSize: `${size * 0.34}px` }">
    <img v-if="url && !broken" :src="url" :alt="`${nickname}的头像`" @error="broken = true" />
    <span v-else role="img" :aria-label="`${nickname}的默认头像`">{{ initial }}</span>
  </span>
</template>

<style scoped>
.avatar { display: inline-flex; flex: 0 0 auto; align-items: center; justify-content: center; overflow: hidden; border-radius: 25%; background: #eef2ff; color: #4f46e5; border: 1px solid #dce3ff; font-weight: 700; }
.avatar img { width: 100%; height: 100%; object-fit: cover; }
</style>
