<script setup>
import { ref, watch, onUnmounted } from 'vue'
const props = defineProps({ client: { type: Object, required: true }, itemId: { type: Number, default: undefined }, userId: { type: Number, default: undefined }, refreshKey: { type: Number, default: 0 } })
const emit = defineEmits(['error'])
const items = ref([]), total = ref(0), page = ref(1), loading = ref(false), error = ref('')
let generation = 0
const labels = { good: '好评', medium: '中评', bad: '差评' }
async function load() {
  const token = ++generation; loading.value = true; error.value = ''
  try {
    const result = await props.client.reviews({ itemId: props.itemId, userId: props.userId, page: page.value, pageSize: 10 })
    if (token === generation) { items.value = result.items; total.value = result.total }
  } catch (e) { if (token === generation) { error.value = e.message; emit('error', e) } }
  finally { if (token === generation) loading.value = false }
}
watch(() => [props.itemId, props.userId, props.refreshKey], () => { page.value = 1; items.value = []; total.value = 0; load() }, { immediate: true })
onUnmounted(() => { generation++ })
function turn(delta) { page.value += delta; load() }
</script>

<template>
  <section class="d-review-list" :aria-busy="loading">
    <p v-if="loading" role="status">正在加载评价…</p>
    <div v-else-if="error" role="alert"><p class="d-error">{{ error }}</p><button type="button" @click="load">重新加载</button></div>
    <template v-else>
      <p v-if="!items.length" class="d-notice">暂无评价。交易完成后，双方的评价会展示在这里。</p>
      <ol v-else class="d-reviews"><li v-for="review in items" :key="review.id">
        <div class="d-review-meta"><strong class="d-badge" :data-level="review.level">{{ labels[review.level] }}</strong><span>同学 #{{ review.fromUserId }}</span><time :datetime="review.createdAt">{{ review.createdAt?.replace('T',' ').slice(0,16) }}</time></div>
        <p v-if="review.isAutoGood" class="d-help">超时未评价 · 系统默认好评</p>
        <p v-if="review.content" class="d-review-content">{{ review.content }}</p>
        <div class="d-review-images"><a v-for="(url,index) in review.images" :key="url" :href="url" target="_blank" rel="noopener"><img :src="url" :alt="`交易返图 ${index+1}`" loading="lazy"></a></div>
      </li></ol>
      <nav v-if="total>10" aria-label="评价分页" class="d-pagination"><button :disabled="page===1" @click="turn(-1)">上一页</button><span>第 {{ page }} 页，共 {{ total }} 条</span><button :disabled="page*10>=total" @click="turn(1)">下一页</button></nav>
    </template>
  </section>
</template>
