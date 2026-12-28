<template>
  <div class="max-w-xl mx-auto bg-white rounded-3xl border border-slate-200/70 shadow-sm p-8 text-center">
    <span class="inline-block text-[11px] font-semibold text-indigo-600 bg-indigo-50 border border-indigo-100 rounded-full px-3 py-1">{{ module }} 模块页面</span>
    <h1 class="text-xl font-bold text-slate-900 mt-4 mb-2">{{ title }}</h1>
    <p class="text-sm text-slate-500 leading-relaxed">{{ desc }}</p>
    <p v-if="itemId" class="mt-3 text-xs text-slate-600">
      当前携带参数：<code class="bg-slate-100 rounded px-1.5 py-0.5">{{ 'itemId = ' + itemId }}</code>
    </p>
    <RouterLink
      to="/items"
      class="inline-block mt-6 px-5 py-2.5 rounded-xl bg-gradient-to-r from-indigo-600 to-blue-600 text-white text-sm font-semibold shadow-md shadow-indigo-500/20 hover:from-indigo-700 hover:to-blue-700 transition"
    >返回商品列表</RouterLink>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

defineProps({
  module: { type: String, default: '' },
  title: { type: String, default: '外部模块页面' },
  desc: { type: String, default: '' }
})

const route = useRoute()
const itemId = computed(() => route.query.itemId || '')
</script>
