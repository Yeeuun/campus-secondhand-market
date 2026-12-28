<script setup>
import { useRouter } from 'vue-router'

// 个人中心各子页统一的返回键：默认回到个人主页 /me。
// 若上一页恰好就是目标页（例如从个人主页点进子页），走 history 回退，避免历史里堆积重复的 /me。
const props = defineProps({
  to: { type: [String, Object], default: '/me' },
  label: { type: String, default: '← 返回个人主页' },
})
const router = useRouter()
function goBack() {
  if (typeof props.to === 'string' && window.history.state?.back === props.to) router.back()
  else router.push(props.to)
}
</script>

<template>
  <button type="button" class="profile-back-link" @click="goBack">{{ label }}</button>
</template>

<style scoped>
/* 与 M04 订单页返回键保持同一套圆角白底样式，全站个人中心子页复用 */
.profile-back-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 46px;
  margin: 0 0 18px;
  padding: 0 16px;
  border: 1px solid #d5dfeb;
  border-radius: 16px;
  background: #fff;
  color: #24466e;
  font-family: inherit;
  font-size: 16px;
  font-weight: 600;
  line-height: 1.2;
  cursor: pointer;
  box-shadow: 0 2px 5px #253b6408;
  transition: background .18s, border-color .18s, color .18s;
}
.profile-back-link:hover { color: #3730a3; background: #f5f7ff; border-color: #b8c5df; }
.profile-back-link:focus-visible { outline: 2px solid #6366f1; outline-offset: 3px; }
</style>
