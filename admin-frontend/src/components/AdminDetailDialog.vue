<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { adminApi } from '../api/adminApi.js'

const props = defineProps({ kind: String, row: Object, focus: String })
const emit = defineEmits(['close', 'review', 'error'])
const loading = ref(true)
const error = ref('')
const productError = ref('')
const product = ref(null)
const detail = ref(null)
const aiRecords = ref([])
const aiError = ref('')
const closeButton = ref(null)
const previousFocus = document.activeElement
let active = true
const labels = { on_sale: '在售', sold: '已售', off_shelf: '已下架', pending: '待审核', approved: '已通过', rejected: '已驳回', upheld: '已成立', active: '正常', banned: '已封禁', pending_confirm: '待卖家确认', pending_trade: '待交易', completed: '已完成', cancelled: '已取消' }
const reasonLabels = { false_information: '虚假信息', prohibited_item: '违禁物品', harassment: '骚扰', trade_dispute: '交易纠纷', other: '其他', no_show: '恶意爽约', offsite_fraud: '站外引流 / 诈骗风险' }
const label = (value) => labels[value] || value || '—'
const resolutionActions = { force_off_shelf_item: '已强制下架商品', suspend_user: '已封禁用户', cancel_order: '已取消违规订单' }
function formatResolution(value) {
  if (!value) return ''
  const match = /^([a-z_]+)[；;]\s*(.*)$/.exec(value)
  return match && resolutionActions[match[1]] ? `${resolutionActions[match[1]]}；${match[2]}` : value
}

async function load() {
  loading.value = true
  error.value = ''
  productError.value = ''
  product.value = null
  detail.value = null
  aiRecords.value = []
  aiError.value = ''
  try {
    const targetType = props.kind === 'product' ? 'item' : 'report'
    const aiRequest = (adminApi.getAiAuditHistory ? adminApi.getAiAuditHistory(targetType, props.row.id) : Promise.resolve([])).then((rows) => {
      if (active) aiRecords.value = rows
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt) || b.id - a.id)
    }).catch((failure) => {
      if (active) aiError.value = failure.message || 'AI 记录加载失败'
    })
    if (props.kind === 'product') {
      const result = await adminApi.getProductDetail(props.row.id)
      if (active) product.value = result
    } else {
      const result = await adminApi.getReportDetail(props.row.id)
      if (!active) return
      detail.value = result
      const itemId = result.report.targetType === 'item' ? result.report.targetId : result.linkedOrder?.itemId
      if (itemId) {
        try {
          const item = await adminApi.getProductDetail(itemId)
          if (active) product.value = item
        } catch (failure) {
          if (active) {
            productError.value = failure.message || '关联商品加载失败'
            if (failure.status === 401 || failure.status === 403) emit('error', failure)
          }
        }
      }
    }
    await aiRequest
  } catch (failure) {
    if (active) {
      error.value = failure.message || '详情加载失败'
      if (failure.status === 401 || failure.status === 403) emit('error', failure)
    }
  } finally {
    if (active) loading.value = false
  }
}
function onKeydown(event) {
  if (event.key === 'Escape') emit('close')
  if (event.key !== 'Tab') return
  const controls = [...event.currentTarget.querySelectorAll('button:not(:disabled), a[href]')]
  const first = controls[0], last = controls.at(-1)
  if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus() }
  else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus() }
}
onMounted(() => { closeButton.value.focus(); load() })
onUnmounted(() => { active = false; previousFocus?.focus() })
</script>

<template>
  <div class="modal-backdrop" @click.self="emit('close')" @keydown="onKeydown">
    <section class="modal-card detail-card" role="dialog" aria-modal="true" aria-labelledby="detail-title" :aria-busy="loading">
      <div class="modal-heading"><div><span class="modal-eyebrow">{{ kind === 'product' ? '商品审核' : '举报处置' }}</span><h3 id="detail-title">{{ kind === 'product' ? '商品详情' : focus === 'resolution' ? '处理详情' : '举报详情' }} #{{ row.id }}</h3></div><button ref="closeButton" class="modal-close" aria-label="关闭详情" @click="emit('close')">×</button></div>
      <p v-if="loading" role="status">正在加载详情…</p>
      <div v-else-if="error" role="alert"><p>{{ error }}</p><button class="button button-quiet" @click="load">重新加载</button></div>
      <template v-else>
        <div v-if="focus === 'resolution' && detail?.report.resolution" class="decision-context">
          <strong>处置结果 <span class="status" :class="detail.report.status === 'rejected' ? 'status-rejected' : 'status-approved'">{{ detail.report.status === 'rejected' ? '举报不成立' : '已成立并处置' }}</span></strong>
          <p>{{ formatResolution(detail.report.resolution) }}</p>
        </div>
        <p v-if="detail" class="form-hint">关联对象显示当前信息，可能与举报提交时不同；当前举报记录没有独立证据图片。</p>
        <div class="decision-context">
          <strong>AI 审核记录{{ aiRecords.length ? `（${aiRecords.length}）` : '' }}</strong>
          <p v-if="aiError" role="alert">{{ aiError }}</p>
          <p v-else-if="!aiRecords.length">暂无 AI 审核记录；由管理员人工核查。</p>
          <template v-for="(record, index) in aiRecords" :key="record.id">
            <p>{{ index === 0 ? '最近一次' : '历史' }} · {{ record.createdAt.replace('T', ' ').slice(0, 19) }} · {{ record.status === 'pending' ? '预审中' : record.status === 'degraded' ? '失败，待人工复核' : ({ low: '低风险', medium: '中风险', high: '高风险' })[record.riskLevel] || '待人工复核' }}</p>
            <p v-if="record.riskPoints">风险点：{{ record.riskPoints }}</p>
            <p v-if="record.summary">摘要：{{ record.summary }}</p>
            <p v-if="record.suggestion">建议：{{ ({ approve_item: '建议通过', manual_review: '人工复核', review_report: '核查举报' })[record.suggestion] || record.suggestion }}</p>
          </template>
          <p v-if="aiRecords.length">AI 结果仅供参考，最终处置由管理员确认；记录未与当前商品图文版本核对。</p>
        </div>
        <template v-if="detail">
          <dl class="detail-fields">
            <dt>举报对象</dt><dd>{{ detail.report.target }}</dd>
            <dt>举报人</dt><dd>{{ detail.report.reporter }}</dd>
            <dt>举报原因</dt><dd>{{ reasonLabels[detail.report.reason] || detail.report.reason }}</dd>
            <dt>完整说明</dt><dd>{{ detail.report.description || '未填写说明' }}</dd>
            <dt>提交时间</dt><dd>{{ detail.report.createdAt }}</dd>
            <dt>处理状态</dt><dd>{{ detail.report.status === 'pending' ? '待处理' : label(detail.report.status) }}</dd>
            <dt>处置结果</dt><dd>{{ formatResolution(detail.report.resolution) || '尚未处置' }}</dd>
            <dt>关联订单</dt><dd>{{ detail.report.linkedOrderId ? `#${detail.report.linkedOrderId}` : '无' }}</dd>
          </dl>
          <div v-if="detail.report.targetType === 'user'" class="decision-context">
            <strong>被举报用户 #{{ detail.report.targetId }}</strong>
            <template v-if="detail.targetUser"><img v-if="detail.targetUser.avatarUrl" class="detail-user-avatar" :src="detail.targetUser.avatarUrl" alt="被举报用户头像" /><p>{{ detail.targetUser.nickname || detail.targetUser.name }} · {{ label(detail.targetUser.status) }}</p></template><p v-else>该用户记录不存在或暂不可用。</p>
          </div>
          <div v-if="detail.linkedOrder" class="decision-context">
            <strong>关联订单 #{{ detail.linkedOrder.orderId }}</strong>
            <p>状态：{{ label(detail.linkedOrder.status?.toLowerCase()) }} · 商品 #{{ detail.linkedOrder.itemId }}</p>
            <p>买家 #{{ detail.linkedOrder.buyerId }} · 卖家 #{{ detail.linkedOrder.sellerId }}</p>
            <p v-if="detail.linkedOrder.completedAt">完成时间：{{ detail.linkedOrder.completedAt }}</p>
            <template v-if="detail.orderEvidence">
              <p>订单商品快照：{{ detail.orderEvidence.itemTitleSnapshot || '—' }} · ¥{{ Number(detail.orderEvidence.itemPriceSnapshot).toFixed(2) }}</p>
              <p v-if="detail.orderEvidence.appointTime">约定时间：{{ detail.orderEvidence.appointTime }}</p>
              <p v-if="detail.orderEvidence.appointPlace">约定地点：{{ detail.orderEvidence.appointPlace }}</p>
              <a v-if="detail.orderEvidence.itemCoverSnapshot" :href="detail.orderEvidence.itemCoverSnapshot" target="_blank" rel="noopener noreferrer">查看订单商品封面快照</a>
            </template>
          </div>
          <p v-else-if="detail.report.linkedOrderId || detail.report.targetType === 'order'" class="form-hint">关联订单记录不存在或订单服务暂不可用。</p>
          <p v-if="productError" role="alert" class="form-hint">关联商品：{{ productError }}</p>
        </template>
        <template v-if="product">
          <h4>{{ kind === 'report' ? '关联商品：' : '' }}{{ product.title }}</h4>
          <dl class="detail-fields">
            <dt>发布者</dt><dd>{{ product.seller?.nickname || (typeof product.seller === 'string' ? product.seller : '') || `用户 #${product.sellerId}` }}</dd>
            <dt>分类</dt><dd>{{ product.categoryName || '—' }}</dd>
            <dt>价格</dt><dd>¥{{ Number(product.price).toFixed(2) }}</dd>
            <dt>成色</dt><dd>{{ ({ 1: '全新', 2: '几乎全新', 3: '轻微使用痕迹', 4: '明显使用痕迹' })[product.condition] || '—' }}</dd>
            <dt>商品状态</dt><dd>{{ label(product.status) }}</dd>
            <dt>审核状态</dt><dd>{{ label(product.auditStatus) }}</dd>
            <dt>发布时间</dt><dd>{{ product.createdAt }}</dd>
            <dt>完整描述</dt><dd>{{ product.description || '未填写描述' }}</dd>
            <template v-if="product.rejectReason"><dt>下架 / 驳回理由</dt><dd>{{ product.rejectReason }}</dd></template>
          </dl>
          <div class="detail-images"><a v-for="(url, index) in product.images" :key="url" :href="url" target="_blank" rel="noopener noreferrer"><img :src="url" :alt="`商品图片 ${index + 1}，点击查看原图`" /></a></div>
          <p v-if="!product.images?.length" class="form-hint">暂无商品图片。</p>
          <p v-if="kind === 'product'" class="form-hint">商品保持先发后审；更新当前最新审核状态。</p>
        </template>
        <div class="modal-actions">
          <button class="button button-quiet" @click="emit('close')">关闭</button>
          <template v-if="kind === 'product' && (product?.auditStatus === 'pending' || (product?.auditStatus === 'approved' && product?.status === 'on_sale'))">
            <button v-if="product.auditStatus === 'pending'" class="button button-quiet" @click="emit('review', 'product', { ...row, ...product, seller: product.seller?.nickname || row.seller }, 'approve')">通过</button>
            <button class="button button-danger-light" @click="emit('review', 'product', { ...row, ...product, seller: product.seller?.nickname || row.seller }, 'remove')">强制下架</button>
          </template>
          <template v-if="detail?.report.status === 'pending'">
            <button class="button button-quiet" @click="emit('review', 'report', detail.report, 'reject')">驳回</button>
            <button class="button button-danger-light" @click="emit('review', 'report', detail.report, 'uphold')">成立并处置</button>
          </template>
        </div>
      </template>
    </section>
  </div>
</template>
