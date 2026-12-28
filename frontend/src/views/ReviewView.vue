<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ReviewForm from '../components/ReviewForm.vue'
import { dClient } from '../api/d.js'
import AppIcon from '../components/AppIcon.vue'
const route = useRoute()
const orderId = computed(() => Number(route.params.orderId))
const valid = computed(() => Number.isSafeInteger(orderId.value) && orderId.value > 0)
</script>
<template>
  <main class="review-page">
    <nav class="review-breadcrumb" aria-label="当前位置">
      <RouterLink to="/orders"><span aria-hidden="true">←</span> 我的订单</RouterLink>
      <span class="breadcrumb-divider" aria-hidden="true">/</span><span aria-current="page">评价订单</span>
    </nav>
    <header class="review-page-heading">
      <div><h1>评价这次交易</h1><p>分享真实感受，为其他同学提供参考。</p></div>
      <span v-if="valid" class="review-order-tag"><AppIcon name="order" :size="16" />订单 <span>#{{ orderId }}</span></span>
    </header>
    <div class="review-layout">
      <ReviewForm v-if="valid" :client="dClient" :order-id="orderId" />
      <div v-else class="review-invalid" role="alert"><AppIcon name="info" :size="28" /><p>请选择有效的订单后再评价。</p><RouterLink to="/orders">返回我的订单</RouterLink></div>
      <aside class="review-guidance" aria-labelledby="review-guidance-title">
        <div class="guidance-heading"><span class="guidance-icon"><AppIcon name="book" :size="20" /></span><h2 id="review-guidance-title">评价小贴士</h2></div>
        <dl>
          <div><dt>什么时候可以评价？</dt><dd>订单完成后 7 天内，买卖双方各可评价一次。</dd></div>
          <div><dt>可以写些什么？</dt><dd>商品是否符合描述、沟通是否顺畅、面交是否准时，都值得分享。</dd></div>
          <div><dt>提交后还能修改吗？</dt><dd>评价提交后不可修改或追评，提交前记得检查一下。</dd></div>
        </dl>
        <div class="guidance-note"><AppIcon name="shield" :size="17" /><p>评价会公开展示，请勿填写手机号、微信号等个人信息。</p></div>
        <p class="guidance-timeout">超过评价期限仍未评价，系统将补默认好评。</p>
      </aside>
    </div>
  </main>
</template>

<style scoped>
.review-page { width:100%; max-width:1100px; margin:0 auto; padding:30px 28px 52px; flex:1; color:#17213b; }
.review-breadcrumb { display:flex; align-items:center; gap:12px; color:#738097; font-size:12px; line-height:24px; }
.review-breadcrumb a { display:inline-flex; align-items:center; gap:9px; color:#64748b; text-decoration:none; }
.review-breadcrumb a:hover { color:#4f46e5; }
.breadcrumb-divider { color:#c0c8d5; }
.review-page-heading { display:flex; align-items:center; justify-content:space-between; gap:20px; margin:23px 0 26px; }
.review-page-heading h1 { margin:0 0 9px; font-size:27px; font-weight:700; letter-spacing:-.7px; line-height:1.4; }
.review-page-heading p { margin:0; color:#738097; font-size:13px; line-height:1.8; }
.review-order-tag { display:flex; align-items:center; gap:8px; padding:10px 13px; flex-shrink:0; border:1px solid #e2e7f0; border-radius:9px; color:#64748b; background:#fff; font-size:12px; }
.review-order-tag > span { font-family:ui-monospace,SFMono-Regular,Consolas,monospace; font-size:12px; color:#35445e; }
.review-layout { display:grid; grid-template-columns:minmax(0,1fr) 264px; gap:24px; align-items:start; }
.review-guidance { padding:25px 23px 20px; border:1px solid #e3e8f1; border-radius:18px; background:#fff; }
.guidance-heading { display:flex; align-items:center; gap:11px; }
.guidance-icon { width:35px; height:35px; display:grid; place-items:center; color:#6360aa; background:#f0f0fb; border-radius:10px; }
.guidance-heading h2 { font-size:15px; font-weight:600; margin:0; }
.review-guidance dl { margin:23px 0 24px; }
.review-guidance dl > div + div { margin-top:22px; }
.review-guidance dt { color:#44516a; font-weight:600; font-size:12px; margin:0 0 7px; }
.review-guidance dd { margin:0; font-size:12px; line-height:1.9; color:#78849a; }
.guidance-note { display:flex; align-items:flex-start; gap:8px; padding:14px 12px; border-radius:10px; background:#f7f8fc; color:#697892; }
.guidance-note svg { flex-shrink:0; margin-top:2px; }
.guidance-note p { margin:0; font-size:11px; line-height:1.8; }
.guidance-timeout { margin:15px 0 0; color:#8490a3; font-size:11px; line-height:1.8; }
.review-invalid { padding:44px 24px; text-align:center; background:white; border:1px solid #e3e8f1; border-radius:18px; color:#64748b; font-size:14px; }
.review-invalid a { color:#4f46e5; font-size:13px; }
@media(max-width:850px) { .review-layout { grid-template-columns:minmax(0,1fr) 230px; gap:18px; }.review-guidance { padding:21px 18px; } }
@media(max-width:700px) { .review-page { padding:22px 18px 36px; }.review-layout { grid-template-columns:minmax(0,1fr); gap:18px; }.review-page-heading { align-items:flex-start; margin:18px 0 22px; }.review-page-heading h1 { font-size:23px; }.review-page-heading p { max-width:235px; font-size:12px; }.review-order-tag { margin-top:5px; padding:8px; gap:5px; font-size:11px; }.review-order-tag > span { font-size:11px; }.review-guidance { padding:22px; } }
@media(max-width:380px) { .review-page-heading { flex-wrap:wrap; gap:12px; }.review-order-tag { margin-top:0; } }
</style>
