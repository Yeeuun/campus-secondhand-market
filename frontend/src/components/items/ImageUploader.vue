<template>
  <div>
    <div class="grid grid-cols-[repeat(auto-fill,96px)] gap-3">
      <div v-for="(url, idx) in urls" :key="url" class="relative w-24 h-24 rounded-xl overflow-hidden border border-slate-200 bg-slate-50 group">
        <img :src="url" alt="商品图" class="w-full h-full object-cover" />
        <span v-if="idx === 0" class="absolute left-1 bottom-1 text-[10px] px-1.5 py-0.5 rounded-md bg-slate-900/70 text-white">封面</span>
        <button
          type="button"
          class="absolute right-1 top-1 w-5 h-5 rounded-full bg-black/55 text-white text-xs leading-none opacity-0 group-hover:opacity-100 transition"
          @click="remove(idx)"
        >×</button>
      </div>

      <label
        v-if="urls.length < max"
        class="w-24 h-24 rounded-xl border border-dashed border-slate-300 bg-slate-50 flex flex-col items-center justify-center cursor-pointer text-indigo-600 hover:border-indigo-400 hover:bg-indigo-50/50 transition"
        :class="{ 'opacity-60 pointer-events-none': uploading }"
      >
        <input type="file" accept="image/jpeg,image/png" multiple :disabled="uploading" class="hidden" @change="onPick" />
        <span v-if="!uploading" class="text-xl leading-none">＋</span>
        <span v-if="!uploading" class="text-[11px] text-slate-400 mt-1">{{ urls.length }}/{{ max }}</span>
        <span v-else class="text-[11px]">上传中…</span>
      </label>
    </div>

    <p v-if="error" class="mt-2 text-xs text-rose-600">{{ error }}</p>
    <p class="mt-2 text-[11px] text-slate-400">支持 JPG / PNG，单张不超过 5MB，最多 {{ max }} 张，第一张为封面</p>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'
import { uploadImage } from '../../api/m02/index.js'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  max: { type: Number, default: 9 }
})
const emit = defineEmits(['update:modelValue'])

const urls = ref([...props.modelValue])
const uploading = ref(false)
const error = ref('')

// 编辑模式异步回填时同步外部值
watch(
  () => props.modelValue,
  (val) => {
    if (JSON.stringify(val) !== JSON.stringify(urls.value)) {
      urls.value = [...val]
    }
  },
  { deep: true }
)

function sync() {
  emit('update:modelValue', [...urls.value])
}

async function onPick(e) {
  error.value = ''
  const files = Array.from(e.target.files || [])
  e.target.value = ''
  const room = props.max - urls.value.length
  if (room <= 0) {
    error.value = `最多上传 ${props.max} 张图片`
    return
  }
  const picked = files.slice(0, room)
  for (const file of picked) {
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      error.value = '仅支持 JPG / PNG 图片'
      continue
    }
    if (file.size > 5 * 1024 * 1024) {
      error.value = `${file.name} 超过 5MB`
      continue
    }
    uploading.value = true
    try {
      const url = await uploadImage(file, 'item')
      urls.value.push(url)
      sync()
    } catch (err) {
      error.value = err.message || '上传失败，请重试'
    } finally {
      uploading.value = false
    }
  }
}

function remove(idx) {
  urls.value.splice(idx, 1)
  sync()
}
</script>
