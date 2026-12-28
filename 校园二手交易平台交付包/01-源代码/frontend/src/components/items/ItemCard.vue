<template>
  <div class="b-card" @click="$emit('open', item.id)">
    <div class="b-cover">
      <img
        v-if="item.coverUrl && !imageFailed"
        :src="item.coverUrl"
        :alt="item.title"
        loading="lazy"
        class="b-img"
        @error="imageFailed = true"
      />
      <div v-else class="b-noimg">{{ item.coverUrl ? '图片加载失败' : '暂无图片' }}</div>

      <span class="b-cond">{{ conditionText(item.condition) }}</span>
      <span v-if="showStatus" class="b-badge" :class="statusClass">{{ statusText }}</span>
    </div>

    <div class="b-body">
      <h3 class="b-title">{{ item.title }}</h3>
      <div class="b-foot">
        <div class="b-price">
          <span class="b-yuan">¥</span><span class="b-yuan-num">{{ priceYuan }}</span><span class="b-yuan">.{{ priceFen }}</span>
        </div>
        <span class="b-time">{{ timeText }}</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { STATUS_TEXT, STATUS_CLASS, conditionText } from '../../utils/items.js'

const props = defineProps({
  item: { type: Object, required: true },
  showStatus: { type: Boolean, default: false }
})
defineEmits(['open'])

/** 图片 404 或跨域失败时不留白，退回「图片加载失败」占位 */
const imageFailed = ref(false)
watch(() => props.item.coverUrl, () => { imageFailed.value = false })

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

<style scoped>
.b-card {
  --b-primary: #4f46e5;
  --b-danger: #e11d48;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  cursor: pointer;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.75);
  border-radius: 18px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.05);
  transition: box-shadow 0.25s, transform 0.25s;
}

.b-card:hover {
  box-shadow: 0 14px 30px rgba(15, 23, 42, 0.1);
  transform: translateY(-3px);
}

.b-cover {
  position: relative;
  overflow: hidden;
  background: #f8fafc;
  aspect-ratio: 4 / 3;
}

.b-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.3s;
}

.b-card:hover .b-img {
  transform: scale(1.04);
}

.b-noimg {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  font-size: 12px;
  color: #94a3b8;
  background: repeating-linear-gradient(45deg, #f8fafc, #f8fafc 10px, #f1f5f9 10px, #f1f5f9 20px);
}

.b-cond {
  position: absolute;
  top: 12px;
  left: 12px;
  padding: 2px 10px;
  font-size: 11px;
  font-weight: 600;
  color: #334155;
  background: rgba(255, 255, 255, 0.92);
  border-radius: 999px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
}

.b-badge {
  position: absolute;
  top: 12px;
  right: 12px;
  padding: 2px 9px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 999px;
}

.badge-on-sale {
  color: #047857;
  background: #ecfdf5;
}

.badge-sold {
  color: #1d4ed8;
  background: #eff6ff;
}

.badge-off-shelf {
  color: #475569;
  background: #f1f5f9;
}

.b-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  justify-content: space-between;
  padding: 14px;
}

.b-title {
  display: -webkit-box;
  min-height: 40px;
  margin: 0 0 12px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.45;
  color: #1e293b;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.b-card:hover .b-title {
  color: var(--b-primary);
}

.b-foot {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid #f1f5f9;
}

.b-price {
  font-weight: 700;
  line-height: 1;
  color: var(--b-danger);
}

.b-yuan {
  font-size: 12px;
}

.b-yuan-num {
  font-size: 20px;
}

.b-time {
  font-size: 11px;
  color: #94a3b8;
}
</style>
