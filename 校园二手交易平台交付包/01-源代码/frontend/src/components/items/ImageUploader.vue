<template>
  <div class="b-uploader">
    <div class="b-grid">
      <div v-for="(url, idx) in urls" :key="url" class="b-tile">
        <img :src="url" alt="商品图" class="b-tile-img" />
        <span v-if="idx === 0" class="b-cover-tag">封面</span>
        <button type="button" class="b-remove" @click="remove(idx)">×</button>
      </div>

      <label v-if="urls.length < max" class="b-add" :class="{ 'is-uploading': uploading }">
        <input type="file" accept="image/jpeg,image/png" multiple :disabled="uploading" class="b-hidden" @change="onPick" />
        <template v-if="!uploading">
          <span class="b-plus">＋</span>
          <span class="b-count">{{ urls.length }}/{{ max }}</span>
        </template>
        <span v-else class="b-uploading">上传中…</span>
      </label>
    </div>

    <p v-if="error" class="b-error">{{ error }}</p>
    <p class="b-hint">支持 JPG / PNG，单张不超过 5MB，最多 {{ max }} 张，第一张为封面</p>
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

<style scoped>
.b-uploader {
  --b-primary: #4f46e5;
  --b-line: #e2e8f0;
  --b-danger: #e11d48;
}

.b-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, 96px);
  gap: 12px;
}

.b-tile {
  position: relative;
  width: 96px;
  height: 96px;
  overflow: hidden;
  background: #f8fafc;
  border: 1px solid var(--b-line);
  border-radius: 14px;
}

.b-tile-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.b-cover-tag {
  position: absolute;
  bottom: 4px;
  left: 4px;
  padding: 1px 6px;
  font-size: 10px;
  color: #fff;
  background: rgba(15, 23, 42, 0.7);
  border-radius: 6px;
}

.b-remove {
  position: absolute;
  top: 4px;
  right: 4px;
  width: 20px;
  height: 20px;
  font-size: 13px;
  line-height: 1;
  color: #fff;
  cursor: pointer;
  background: rgba(0, 0, 0, 0.55);
  border: none;
  border-radius: 50%;
  opacity: 0;
  transition: opacity 0.2s;
}

.b-tile:hover .b-remove {
  opacity: 1;
}

.b-add {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 96px;
  height: 96px;
  color: var(--b-primary);
  cursor: pointer;
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 14px;
  transition: border-color 0.2s, background 0.2s;
}

.b-add:hover {
  background: #eef2ff;
  border-color: #a5b4fc;
}

.b-add.is-uploading {
  opacity: 0.6;
  pointer-events: none;
}

.b-plus {
  font-size: 20px;
  line-height: 1;
}

.b-count {
  margin-top: 4px;
  font-size: 11px;
  color: #94a3b8;
}

.b-uploading {
  font-size: 11px;
}

.b-hidden {
  display: none;
}

.b-error {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--b-danger);
}

.b-hint {
  margin: 8px 0 0;
  font-size: 11px;
  color: #94a3b8;
}
</style>
