<template>
  <div class="b-page">
    <button class="b-back" type="button" @click="router.back()">
      <span class="b-back-arrow" aria-hidden="true">←</span> 返回商品列表
    </button>

    <div v-if="loading" class="b-state">加载中…</div>
    <div v-else-if="error" class="b-state is-error">{{ error }}</div>

    <template v-else-if="item">
      <div class="b-detail">
        <!-- 图片区 -->
        <div>
          <button
            v-if="activeImage && !mainImageFailed"
            type="button"
            class="b-main-img-btn"
            title="点击查看大图"
            aria-label="点击查看商品大图"
            @click="openPreview"
          >
            <img
              :src="activeImage"
              :alt="item.title"
              class="b-main-img"
              @error="mainImageFailed = true"
            />
            <span class="b-zoom-tip" aria-hidden="true">点击查看大图</span>
          </button>
          <div v-else class="b-main-img b-img-fallback">
            {{ activeImage ? '图片加载失败' : '卖家未上传商品图' }}
          </div>
          <div v-if="item.images.length > 1" class="b-thumbs">
            <img
              v-for="(url, i) in item.images"
              v-show="!thumbFailed[i]"
              :key="url"
              :src="url"
              class="b-thumb"
              :class="{ 'is-active': i === imageIndex }"
              @click="imageIndex = i"
              @error="thumbFailed[i] = true"
            />
          </div>
        </div>

        <!-- 信息区 -->
        <div class="b-info">
          <div>
            <div class="b-badges">
              <span class="b-badge" :class="statusClass">{{ statusText }}</span>
              <span class="b-badge b-badge--muted">{{ item.categoryName || '未分类' }}</span>
              <span class="b-badge b-badge--condition">{{ conditionText(item.condition) }}</span>
            </div>

            <h1 class="b-title">{{ item.title }}</h1>
            <div class="b-price">¥{{ Number(item.price).toFixed(2) }}</div>
            <p v-if="!item.restricted" class="b-desc">{{ item.description || '卖家未填写描述' }}</p>

            <RouterLink v-if="!item.restricted" :to="`/profiles/${item.sellerId}`" class="b-seller b-seller-link">
              <img v-if="item.seller && item.seller.avatarUrl" :src="item.seller.avatarUrl" class="b-avatar" />
              <div v-else class="b-avatar b-avatar--fallback">{{ sellerInitial }}</div>
              <div class="b-seller-meta">
                <div class="b-seller-name">卖家：{{ sellerName }}</div>
                <div class="b-seller-sub">发布于 {{ item.createdAt }} · 仅限校内当面交易</div>
              </div>
            </RouterLink>
            <CreditBadge v-if="!item.restricted" :client="creditClient" :user-id="Number(item.sellerId)" />

            <p v-if="item.restricted" class="b-notice">
              该商品已由卖家下架，仅可查看基础信息。
            </p>
            <p v-else-if="item.status !== 'on_sale'" class="b-notice">
              该商品当前{{ statusText }}，不可下单；历史会话与评价仍可查看。
            </p>
          </div>

          <div v-if="!item.restricted" class="b-actions">
            <!-- 买家视角：本人是自己的商品时，收藏、咨询、下单、举报都不出现 -->
            <template v-if="!isOwner">
              <button class="b-btn b-btn--ghost" @click="toggleFavorite">
                {{ item.favorited ? '★ 已收藏' : '☆ 收藏' }}
              </button>

              <button class="b-btn b-btn--consult" :disabled="item.status !== 'on_sale'" @click="consult">站内咨询</button>
              <button v-if="aiVisible" class="b-btn b-btn--consult" @click="aiOpen = true">AI 智能客服</button>

              <template v-if="item.status === 'on_sale'">
                <button class="b-btn b-btn--primary" :disabled="!canOrder" @click="order">确认下单</button>
                <span v-if="needConsult" class="b-hint">请先点击「站内咨询」与卖家沟通，约定时间地点后再下单</span>
                <span v-else-if="!eligibility" class="b-hint">下单资格暂不可用，请稍后刷新</span>
              </template>
              <span v-else class="b-hint">当前状态不可下单</span>

              <button class="b-btn b-btn--plain-danger" @click="report">举报</button>
            </template>

            <!-- 卖家视角：只保留有效的卖家操作 -->
            <template v-else>
              <button v-if="item.status !== 'sold'" class="b-btn b-btn--ghost" @click="edit">编辑</button>
              <button v-if="item.status === 'on_sale'" class="b-btn b-btn--danger" @click="offShelf">下架</button>
              <span v-if="item.status === 'sold'" class="b-hint">该商品已售出</span>
            </template>
          </div>
          <p v-if="actionError" class="b-error">{{ actionError }}</p>
        </div>
      </div>

      <AiCustomerDialog v-model="aiOpen" :item-id="item.id" :usable="aiUsable"
        :limited="aiKind === 'user-limited'" :retry-after-seconds="aiRemaining" @consult="aiOpen = false; consult()" @degraded="aiDegraded" />

      <!-- 评价区 -->
      <div v-if="!item.restricted" class="b-reviews">
        <h3 class="b-reviews-title">商品已买评价</h3>
        <p v-if="!item.reviewsAvailable" class="b-review-empty">评价服务暂不可用，稍后再试</p>
        <p v-else-if="!item.reviews.length" class="b-review-empty">暂无已买评价（订单完成后 7 天内可评，超 7 天默认好评）</p>
        <div v-else>
          <div v-for="(r, i) in item.reviews" :key="i" class="b-review">
            <div class="b-review-head">
              <span class="b-review-name">
                {{ r.reviewerNickname || '匿名用户' }}
                <span class="b-level">{{ r.level }}</span>
                <span v-if="r.autoDefault" class="b-auto">系统默认好评</span>
              </span>
              <span class="b-review-time">{{ r.createdAt }}</span>
            </div>
            <p class="b-review-body">{{ r.content || '（无文字评价）' }}</p>
            <div v-if="reviewImages(r.images).length" class="b-review-images">
              <a v-for="(url, index) in reviewImages(r.images)" :key="url" :href="url" target="_blank" rel="noopener noreferrer">
                <img :src="url" :alt="`${r.reviewerNickname || '买家'}的评价返图 ${index + 1}`" loading="lazy" />
              </a>
            </div>
          </div>
        </div>
      </div>

      <!-- M11 相关推荐：同分类在售商品，后端已按拉黑关系过滤，无结果时不展示 -->
      <section v-if="!item.restricted && related.length" class="b-related">
        <h3 class="b-related-title">相关推荐</h3>
        <div class="b-related-grid">
          <RouterLink v-for="card in related" :key="card.id" :to="`/items/${card.id}`" class="b-related-card">
            <div class="b-related-cover">
              <img
                v-if="card.coverUrl && !relatedImageFailed[card.id]"
                :src="card.coverUrl"
                :alt="card.title"
                @error="relatedImageFailed[card.id] = true"
              />
              <span v-else>暂无图片</span>
            </div>
            <div class="b-related-name">{{ card.title }}</div>
            <div class="b-related-meta">
              <span class="b-related-price">¥{{ Number(card.price).toFixed(2) }}</span>
              <span class="b-related-condition">{{ conditionText(card.condition) }}</span>
            </div>
          </RouterLink>
        </div>
      </section>
    </template>

    <!-- 大图预览：遮罩层挂到 body，避免被详情网格的 overflow 裁切 -->
    <Teleport to="body">
      <div
        v-if="previewOpen"
        class="b-preview"
        role="dialog"
        aria-modal="true"
        aria-label="商品大图预览"
        @click.self="closePreview"
      >
        <button class="b-preview-close" type="button" aria-label="关闭大图" @click="closePreview">×</button>
        <button
          v-if="previewTotal > 1"
          class="b-preview-nav is-prev"
          type="button"
          aria-label="上一张"
          @click.stop="stepPreview(-1)"
        >‹</button>
        <img
          v-if="activeImage"
          :src="activeImage"
          :alt="item.title"
          class="b-preview-img"
          @click.stop
        />
        <button
          v-if="previewTotal > 1"
          class="b-preview-nav is-next"
          type="button"
          aria-label="下一张"
          @click.stop="stepPreview(1)"
        >›</button>
        <p class="b-preview-hint">{{ previewHintText }}</p>
      </div>
    </Teleport>
  </div>
</template>

<script setup>
import { creditClient } from '../../api/credit.js'
import CreditBadge from '../../components/CreditBadge.vue'
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getItem, addFavorite, removeFavorite, changeItemStatus, getConversationEligibility, listRelatedItems } from '../../api/m02/index.js'
import { getMe } from '../../api/m01/index.js'
import { STATUS_TEXT, STATUS_CLASS, conditionText } from '../../utils/items.js'
import { canPreviewImage, stepImageIndex, resolvePreviewKey, previewHint } from '../../utils/itemImagePreview.js'
import { rememberViewedItem } from '../../utils/recommendationPrefs.js'
import AiCustomerDialog from '../../components/m14/AiCustomerDialog.vue'
import { useAiAvailability } from '../../composables/useAiAvailability.js'
import { reviewImages } from '../../utils/publicProfile.js'

const route = useRoute()
const router = useRouter()
const item = ref(null)
const aiOpen = ref(false)
const { canShow: aiVisible, canUse: aiUsable, kind: aiKind, remaining: aiRemaining, degraded: aiDegraded } =
  useAiAvailability(() => ({ key: item.value && !item.value.restricted && item.value.status === 'on_sale' ? item.value.id : null }))
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const imageIndex = ref(0)
const me = ref(null)
/** A 的会话资格结果：{ itemId, hasConversation, canOrder }；null 表示未取到 */
const eligibility = ref(null)

const activeImage = computed(() => {
  if (!item.value) return ''
  return item.value.images[imageIndex.value] || item.value.images[0] || ''
})
/** M11 相关推荐结果；接口失败或为空时整块隐藏 */
const related = ref([])
const relatedImageFailed = ref({})
/** 防竞态：点击相关推荐切换商品时只采用最后一次请求的结果 */
let itemLoad = 0
/** 图片兜底：主图或缩略图 404 时展示占位，不再留白 */
const mainImageFailed = ref(false)
const thumbFailed = ref({})
watch(activeImage, () => { mainImageFailed.value = false })

/** 大图预览：点击主图打开遮罩层，Esc 或点空白关闭，多图可左右切换 */
const previewOpen = ref(false)
const previewTotal = computed(() => {
  const images = item.value?.images
  return Array.isArray(images) ? images.length : 0
})
const previewHintText = computed(() => previewHint(imageIndex.value, previewTotal.value))

function openPreview() {
  if (!canPreviewImage(activeImage.value)) return
  previewOpen.value = true
}

function closePreview() {
  previewOpen.value = false
}

function stepPreview(delta) {
  imageIndex.value = stepImageIndex(imageIndex.value, delta, previewTotal.value)
}

function onPreviewKey(event) {
  const action = resolvePreviewKey(event.key)
  if (!action) return
  event.preventDefault()
  if (action === 'close') closePreview()
  else stepPreview(action === 'next' ? 1 : -1)
}

watch(previewOpen, (open) => {
  if (typeof document === 'undefined') return
  document.body.style.overflow = open ? 'hidden' : ''
  if (open) window.addEventListener('keydown', onPreviewKey)
  else window.removeEventListener('keydown', onPreviewKey)
})
const statusText = computed(() => STATUS_TEXT[item.value.status] || item.value.status)
const statusClass = computed(() => STATUS_CLASS[item.value.status] || '')
const myId = computed(() => (me.value && (me.value.userId ?? me.value.id)) || null)
const isOwner = computed(() => !!myId.value && !!item.value && myId.value === item.value.sellerId)
const sellerName = computed(() => {
  if (!item.value) return ''
  return (item.value.seller && item.value.seller.nickname) || ('用户 ' + item.value.sellerId)
})
const sellerInitial = computed(() => (sellerName.value || '用').slice(0, 1))

/** V1.4 强制先聊后买：资格查询失败时关闭入口；C 后端仍须独立校验。 */
const canOrder = computed(() => {
  if (!item.value || item.value.status !== 'on_sale') return false
  return Boolean(eligibility.value?.canOrder)
})
const needConsult = computed(() => Boolean(
  item.value && item.value.status === 'on_sale' && eligibility.value && !eligibility.value.hasConversation
))

async function loadEligibility(selected) {
  eligibility.value = null
  if (!item.value || item.value.restricted || item.value.status !== 'on_sale') return
  try {
    const result = await getConversationEligibility(item.value.id)
    if (selected === itemLoad) eligibility.value = result
  } catch (e) {
    if (selected === itemLoad) eligibility.value = null
  }
}

async function loadRelated(id, seq) {
  related.value = []
  relatedImageFailed.value = {}
  try {
    const list = await listRelatedItems(id, 4)
    if (seq === itemLoad && Array.isArray(list)) {
      related.value = list
    }
  } catch (e) {
    // 相关推荐是附加信息，失败时静默隐藏，不影响详情与交易流程
    if (seq === itemLoad) related.value = []
  }
}

async function load() {
const selected = ++itemLoad
  loading.value = true
  error.value = ''
  item.value = null
  eligibility.value = null
  try {
    const result = await getItem(route.params.id)
    if (selected !== itemLoad) return
    item.value = result
    if (!result?.restricted) rememberViewedItem(result.id)
    imageIndex.value = 0
    related.value = []
    relatedImageFailed.value = {}
    await loadEligibility(selected)
    if (selected === itemLoad) loadRelated(result.id, selected)
  } catch (e) {
    if (selected === itemLoad) error.value = e.message
  } finally {
    if (selected === itemLoad) loading.value = false
  }
}

async function toggleFavorite() {
  actionError.value = ''
  try {
    if (item.value.favorited) {
      await removeFavorite(item.value.id)
      item.value.favorited = false
    } else {
      await addFavorite(item.value.id)
      item.value.favorited = true
    }
  } catch (e) {
    actionError.value = e.message
  }
}

function order() {
  if (!canOrder.value) return
  router.push({ path: '/orders', query: { itemId: item.value.id } })
}

function consult() {
  router.push({ path: '/messages', query: { itemId: item.value.id } })
}

/** 跳转 D 模块举报表单，携带商品 ID（FR-P1-07-01）。 */
function report() {
  // 与 D 的举报页约定一致：/reports/new?targetType=item&targetId=商品ID；returnTo 供举报页返回时落回本页
  router.push({ path: '/reports/new', query: { targetType: 'item', targetId: item.value.id, returnTo: route.fullPath } })
}

function edit() {
  router.push({ path: '/items/publish', query: { id: item.value.id } })
}

async function offShelf() {
  if (!window.confirm('确认下架该商品？下架后相关会话将转为只读。')) return
  actionError.value = ''
  try {
    await changeItemStatus(item.value.id, 'off_shelf')
    await load()
  } catch (e) {
    actionError.value = e.message
  }
}

onMounted(async () => {
  load()
  try {
    me.value = await getMe({ silent: true })
  } catch (e) {
    me.value = null
  }
})

/** 离开详情页时释放预览层的键盘监听与滚动锁，避免影响其他页面 */
onUnmounted(() => {
  if (typeof document !== 'undefined') {
    window.removeEventListener('keydown', onPreviewKey)
    document.body.style.overflow = ''
  }
})

/** 从“相关推荐”跳转到另一件商品时复用同一组件，需要按新 ID 重新加载 */
watch(() => route.params.id, (id, previous) => {
  if (id && String(id) !== String(previous)) {
    aiOpen.value = false
    load()
  }
})
</script>

<style scoped>
.b-review-images { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
.b-review-images img { display: block; width: 80px; height: 80px; border-radius: 8px; object-fit: cover; }
.b-review-images a:focus-visible { outline: 2px solid #475569; outline-offset: 3px; border-radius: 8px; }
</style>

<style scoped>
.b-page {
  --b-primary: #4f46e5;
  --b-text: #0f172a;
  --b-muted: #64748b;
  --b-line: #e2e8f0;
  --b-danger: #e11d48;
  /* 与顶部导航同一内容宽度（1180 / 28），保证左右留白一致 */
  width: 100%;
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px 28px 48px;
  color: var(--b-text);
}

.b-back {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 38px;
  margin-bottom: 16px;
  padding: 8px 16px 8px 14px;
  font-size: 13px;
  font-weight: 600;
  color: #475569;
  background: #fff;
  border: 1px solid #dce2ec;
  border-radius: 12px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
  cursor: pointer;
  transition: background 0.18s, border-color 0.18s, color 0.18s;
}

.b-back:hover {
  color: var(--b-primary);
  background: #f1f5ff;
  border-color: #bec9ef;
}

.b-back-arrow {
  font-size: 14px;
  line-height: 1;
}

.b-img-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: #94a3b8;
  background: repeating-linear-gradient(45deg, #f8fafc, #f8fafc 12px, #f1f5f9 12px, #f1f5f9 24px);
}

.b-state {
  padding: 78px 16px;
  font-size: 14px;
  color: #94a3b8;
  text-align: center;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 22px;
}

.b-state.is-error {
  color: var(--b-danger);
}

.b-detail {
  display: grid;
  grid-template-columns: 1fr;
  gap: 28px;
  padding: 22px;
  margin-bottom: 22px;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 22px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.b-main-img-btn {
  position: relative;
  display: block;
  width: 100%;
  padding: 0;
  border: 0;
  background: none;
  cursor: zoom-in;
}

.b-zoom-tip {
  position: absolute;
  right: 10px;
  bottom: 10px;
  padding: 4px 10px;
  font-size: 12px;
  color: #fff;
  background: rgba(15, 23, 42, 0.55);
  border-radius: 999px;
  pointer-events: none;
}

.b-main-img {
  width: 100%;
  height: 300px;
  object-fit: cover;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 16px;
}

.b-preview {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px;
  background: rgba(2, 6, 23, 0.86);
}

.b-preview-img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
  border-radius: 12px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.45);
  cursor: default;
}

.b-preview-close {
  position: absolute;
  top: 18px;
  right: 22px;
  width: 40px;
  height: 40px;
  font-size: 24px;
  line-height: 1;
  color: #fff;
  background: rgba(255, 255, 255, 0.14);
  border: 0;
  border-radius: 50%;
  cursor: pointer;
}

.b-preview-close:hover {
  background: rgba(255, 255, 255, 0.26);
}

.b-preview-nav {
  position: absolute;
  top: 50%;
  width: 44px;
  height: 44px;
  margin-top: -22px;
  font-size: 26px;
  line-height: 1;
  color: #fff;
  background: rgba(255, 255, 255, 0.14);
  border: 0;
  border-radius: 50%;
  cursor: pointer;
}

.b-preview-nav:hover {
  background: rgba(255, 255, 255, 0.26);
}

.b-preview-nav.is-prev {
  left: 22px;
}

.b-preview-nav.is-next {
  right: 22px;
}

.b-preview-hint {
  position: absolute;
  bottom: 22px;
  left: 50%;
  margin: 0;
  padding: 6px 14px;
  font-size: 12px;
  color: rgba(248, 250, 252, 0.86);
  background: rgba(15, 23, 42, 0.5);
  border-radius: 999px;
  transform: translateX(-50%);
}

.b-thumbs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.b-thumb {
  width: 62px;
  height: 62px;
  object-fit: cover;
  border: 2px solid transparent;
  border-radius: 12px;
  cursor: pointer;
}

.b-thumb:hover {
  border-color: #cbd5e1;
}

.b-thumb.is-active {
  border-color: var(--b-primary);
}

.b-info {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}

.b-badges {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.b-badge {
  padding: 3px 10px;
  font-size: 12px;
  font-weight: 600;
  border-radius: 999px;
}

.b-badge--muted {
  color: #475569;
  background: #f1f5f9;
}

.b-badge--condition {
  color: #4f46e5;
  background: #eef2ff;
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

.b-title {
  margin: 0 0 8px;
  font-size: 23px;
  font-weight: 700;
  line-height: 1.35;
}

.b-price {
  margin-bottom: 16px;
  font-size: 28px;
  font-weight: 700;
  color: var(--b-danger);
}

.b-desc {
  margin: 0 0 20px;
  font-size: 14px;
  line-height: 1.7;
  color: #475569;
  white-space: pre-wrap;
}

.b-seller {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 16px;
}

.b-seller-link {
  color: inherit;
  text-decoration: none;
}

.b-avatar {
  width: 40px;
  height: 40px;
  object-fit: cover;
  border-radius: 50%;
}

.b-avatar--fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  color: #fff;
  background: linear-gradient(135deg, #4f46e5, #06b6d4);
}

.b-seller-name {
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
}

.b-seller-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #94a3b8;
}

.b-notice {
  padding: 10px 14px;
  margin: 16px 0 0;
  font-size: 12px;
  color: #92400e;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 12px;
}

.b-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  padding-top: 18px;
  margin-top: 18px;
  border-top: 1px solid #f1f5f9;
}

.b-btn {
  padding: 9px 16px;
  font-size: 14px;
  font-weight: 500;
  background: #fff;
  border: 1px solid var(--b-line);
  border-radius: 12px;
  cursor: pointer;
}

.b-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.b-btn--ghost:hover:not(:disabled) {
  background: #f8fafc;
}

.b-btn--consult {
  font-weight: 600;
  color: var(--b-primary);
  background: #eef2ff;
  border-color: #c7d2fe;
}

.b-btn--consult:hover:not(:disabled) {
  background: #e0e7ff;
}

.b-btn--primary {
  flex: 1;
  min-width: 140px;
  padding: 10px 20px;
  font-weight: 600;
  color: #fff;
  background: linear-gradient(90deg, #4f46e5, #2563eb);
  border: none;
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.22);
}

.b-btn--primary:hover:not(:disabled) {
  background: linear-gradient(90deg, #4338ca, #1d4ed8);
}

.b-btn--primary:disabled {
  box-shadow: none;
}

.b-btn--plain-danger {
  padding: 9px 12px;
  font-size: 12px;
  color: var(--b-danger);
  border: none;
}

.b-btn--plain-danger:hover {
  background: #fff1f2;
}

.b-btn--danger {
  color: var(--b-danger);
  border-color: #fecdd3;
}

.b-btn--danger:hover {
  background: #fff1f2;
}

.b-hint {
  align-self: center;
  font-size: 12px;
  color: #94a3b8;
}

.b-error {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--b-danger);
}

.b-reviews {
  padding: 22px;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 22px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.b-reviews-title {
  margin: 0 0 12px;
  font-size: 16px;
  font-weight: 700;
}

.b-review-empty {
  padding: 24px 0;
  margin: 0;
  font-size: 12px;
  color: #94a3b8;
  text-align: center;
}

.b-review {
  padding: 14px 0;
  border-top: 1px solid #f1f5f9;
}

.b-review-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.b-review-name {
  font-size: 14px;
  font-weight: 600;
  color: #1e293b;
}

.b-level {
  padding: 2px 8px;
  margin-left: 8px;
  font-size: 11px;
  font-weight: 500;
  color: #047857;
  background: #ecfdf5;
  border-radius: 999px;
}

.b-auto {
  padding: 2px 8px;
  margin-left: 6px;
  font-size: 11px;
  font-weight: 500;
  color: #4f46e5;
  background: #eef2ff;
  border-radius: 999px;
}

.b-review-time {
  font-size: 12px;
  color: #94a3b8;
}

.b-review-body {
  margin: 0;
  font-size: 13px;
  color: #475569;
}

/* M11 相关推荐 */
.b-related {
  padding: 22px;
  margin-top: 22px;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 22px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.b-related-title {
  margin: 0 0 14px;
  font-size: 16px;
  font-weight: 700;
}

.b-related-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.b-related-card {
  display: flex;
  flex-direction: column;
  padding: 10px;
  color: inherit;
  text-decoration: none;
  background: #fff;
  border: 1px solid #eef2f7;
  border-radius: 16px;
  transition: border-color 0.18s, box-shadow 0.18s;
}

.b-related-card:hover {
  border-color: #c7d2fe;
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.1);
}

.b-related-cover {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 120px;
  overflow: hidden;
  font-size: 12px;
  color: #94a3b8;
  background: #f8fafc;
  border-radius: 12px;
}

.b-related-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.b-related-name {
  margin: 10px 0 6px;
  overflow: hidden;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.b-related-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.b-related-price {
  font-size: 14px;
  font-weight: 700;
  color: var(--b-danger);
}

.b-related-condition {
  font-size: 11px;
  color: #64748b;
}

@media (min-width: 768px) {
  .b-detail {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .b-related-grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .b-page {
    padding: 18px 16px 36px;
  }
}
</style>
