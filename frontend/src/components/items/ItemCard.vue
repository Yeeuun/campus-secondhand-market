<template>
  <div
    class="group bg-white rounded-2xl border border-slate-200/70 overflow-hidden shadow-sm hover:shadow-xl hover:-translate-y-1 transition-all duration-300 cursor-pointer flex flex-col"
    @click="$emit('open', item.id)"
  >
    <div class="relative overflow-hidden bg-slate-50 aspect-[4/3]">
      <img
        v-if="item.coverUrl"
        :src="item.coverUrl"
        :alt="item.title"
        loading="lazy"
        class="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
      />
      <div v-else class="w-full h-full flex items-center justify-center text-slate-300 text-xs">暂无图片</div>

      <span class="absolute top-3 left-3 text-[11px] px-2.5 py-0.5 rounded-full bg-white/90 backdrop-blur text-slate-700 font-semibold shadow-sm">
        {{ conditionText(item.condition) }}
      </span>
      <span
        v-if="showStatus"
        class="absolute top-3 right-3 text-[11px] px-2 py-0.5 rounded-full font-semibold"
        :class="statusClass"
      >{{ statusText }}</span>
    </div>

    <div class="p-4 flex-1 flex flex-col justify-between">
      <h3 class="font-semibold text-sm text-slate-800 line-clamp-2 mb-3 group-hover:text-indigo-600 transition min-h-[40px]">
        {{ item.title }}
      </h3>
      <div class="flex items-end justify-between pt-3 border-t border-slate-100">
        <div class="text-rose-600 font-bold leading-none">
          <span class="text-xs">¥</span><span class="text-xl">{{ priceYuan }}</span><span class="text-xs">.{{ priceFen }}</span>
        </div>
        <span class="text-[11px] text-slate-400">{{ timeText }}</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { STATUS_TEXT, STATUS_CLASS, conditionText } from '../../utils/items.js'

const props = defineProps({
  item: { type: Object, required: true },
  showStatus: { type: Boolean, default: false }
})
defineEmits(['open'])

const statusText = computed(() => STATUS_TEXT[props.item.status] || props.item.status)
const statusClass = computed(() => STATUS_CLASS[props.item.status] || '')

const priceYuan = computed(() => Number(props.item.price || 0).toFixed(2).split('.')[0])
const priceFen = computed(() => Number(props.item.price || 0).toFixed(2).split('.')[1])
/** 列表卡片只展示月-日 时:分，完整时间在详情页 */
const timeText = computed(() => {
  const t = props.item.createdAt || ''
  return t.length >= 16 ? t.slice(5, 16) : t
})
</script>
