<script setup>
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ensureCsrf, sendCode } from '../api/m01/index.js'
import { session, clearNotice, signIn } from '../state/session.js'
import { getCodeDeadline, startCodeCooldown } from '../state/codeCooldown.js'
import { canonicalEmail, emailError, remainingSeconds, safeRedirect } from '../utils/m01.js'
import AppIcon from '../components/AppIcon.vue'
import StatusMessage from '../components/StatusMessage.vue'

const router = useRouter()
const route = useRoute()
const email = ref('')
const code = ref('')
const sending = ref(false)
const submitting = ref(false)
const initializing = ref(true)
const ready = ref(false)
const error = ref('')
const success = ref('')
const emailTouched = ref(false)
const codeTouched = ref(false)
const emailInput = ref(null)
const now = ref(Date.now())
const DevMailboxHelp = import.meta.env.DEV ? defineAsyncComponent(() => import('../components/DevMailboxHelp.vue')) : null
const domains = (import.meta.env.VITE_CAMPUS_EMAIL_DOMAINS || 'mail.szpu.edu.cn').split(',').map(item => item.trim().toLowerCase())
const emailIssue = computed(() => emailError(email.value, domains))
const codeIssue = computed(() => /^[0-9]{6}$/.test(code.value) ? '' : '请输入收到的 6 位数字验证码。')
const cooldown = computed(() => remainingSeconds(getCodeDeadline(email.value), now.value))
const busy = computed(() => sending.value || submitting.value)
let timer

watch(email, () => { code.value = ''; codeTouched.value = false; success.value = ''; error.value = '' })

async function initialize() {
  initializing.value = true
  error.value = ''
  try { await ensureCsrf(); ready.value = true }
  catch (failure) { ready.value = false; error.value = failure.message }
  finally { initializing.value = false }
}

async function requestCode() {
  if (busy.value || !ready.value || cooldown.value) return
  emailTouched.value = true
  error.value = ''; success.value = ''
  if (emailIssue.value) return
  clearNotice()
  sending.value = true
  const recipient = canonicalEmail(email.value)
  try {
    const result = await sendCode(recipient)
    startCodeCooldown(recipient, result.retryAfter || 60)
    now.value = Date.now()
    success.value = '验证码已发送，请查收邮件并在 10 分钟内完成验证。'
  } catch (failure) {
    if (failure.code === 'CODE_COOLDOWN') { startCodeCooldown(recipient); now.value = Date.now() }
    error.value = failure.message
  } finally { sending.value = false }
}

async function submit() {
  if (busy.value || !ready.value) return
  emailTouched.value = true; codeTouched.value = true
  error.value = ''; success.value = ''
  if (emailIssue.value || codeIssue.value) return
  clearNotice()
  submitting.value = true
  try {
    await signIn(canonicalEmail(email.value), code.value)
    code.value = ''
    if (session.user?.role === 'admin' && import.meta.env.VITE_ADMIN_FRONTEND_URL) {
      window.location.assign(import.meta.env.VITE_ADMIN_FRONTEND_URL)
      return
    }
    await router.replace(safeRedirect(route.query.redirect))
  } catch (failure) { error.value = failure.message }
  finally { submitting.value = false }
}

onMounted(() => {
  initialize()
  nextTick(() => emailInput.value?.focus())
  timer = setInterval(() => { now.value = Date.now() }, 1000)
})
onUnmounted(() => clearInterval(timer))
</script>

<template>
  <main class="login-page" @keydown.esc.prevent.stop>
    <div class="intro"><span class="eyebrow">YOUR CAMPUS, CONNECTED</span><p>校园里的好物，从一次信任开始。</p></div>
    <section class="login-card" role="dialog" aria-modal="true" aria-labelledby="login-title">
      <div class="card-banner">
        <div class="banner-top"><span class="verified"><AppIcon name="shield" :size="13" /> Campus Verified</span><span>仅限本校师生</span></div>
        <h1 id="login-title">登录校园集市</h1>
        <p>校园邮箱验证码登录，发现身边的闲置好物。</p>
        <div class="banner-orbit" aria-hidden="true"></div>
      </div>
      <form class="login-form" novalidate :aria-busy="busy || initializing" @submit.prevent="submit">
        <StatusMessage v-if="session.notice">{{ session.notice }}</StatusMessage>
        <StatusMessage v-if="error" kind="error">{{ error }}</StatusMessage>
        <StatusMessage v-if="success" kind="success">{{ success }}</StatusMessage>
        <div class="field">
          <label for="login-email">校园邮箱</label>
          <div class="email-input"><AppIcon name="mail" :size="18" /><input id="login-email" ref="emailInput" v-model="email" class="m01-input" type="email" autocomplete="email" maxlength="254" placeholder="学号@mail.szpu.edu.cn" :disabled="busy" :aria-invalid="emailTouched && !!emailIssue" aria-describedby="email-help email-error" @blur="emailTouched = true" /></div>
          <p id="email-help" class="helper">使用学校分配的校园邮箱完成身份验证。</p>
          <p v-if="emailTouched && emailIssue" id="email-error" class="field-error">{{ emailIssue }}</p>
        </div>
        <div class="field">
          <label for="login-code">6 位验证码</label>
          <div class="code-row">
            <input id="login-code" :value="code" class="m01-input code-input" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="请输入验证码" :disabled="busy" :aria-invalid="codeTouched && !!codeIssue" aria-describedby="code-error" @input="code = $event.target.value.replace(/\D/g, '').slice(0, 6)" @blur="codeTouched = true" />
            <button class="send-button" type="button" :disabled="!ready || busy || cooldown > 0" @click="requestCode">
              <span v-if="sending" class="m01-spinner"></span>{{ sending ? '发送中' : cooldown ? `${cooldown} 秒后重发` : '获取验证码' }}
            </button>
          </div>
          <p v-if="codeTouched && codeIssue" id="code-error" class="field-error">{{ codeIssue }}</p>
        </div>
        <button class="m01-button primary login-button" type="submit" :disabled="!ready || busy">
          <span v-if="submitting || initializing" class="m01-spinner"></span>
          {{ initializing ? '正在准备安全验证' : submitting ? '正在验证登录' : '验证并进入平台' }}
          <AppIcon v-if="!submitting && !initializing" name="arrow" :size="18" />
        </button>
        <button v-if="!ready && !initializing" class="retry-button" type="button" @click="initialize">重试安全验证</button>
        <p class="signup-note">首次验证将自动创建账号</p>
        <DevMailboxHelp v-if="DevMailboxHelp" />
      </form>
    </section>
    <p class="secure-note"><AppIcon name="shield" :size="14" /> 校园邮箱认证 · 安全连接你我</p>
  </main>
</template>

<style scoped>
.login-page { position: fixed; inset: 0; z-index: 100; display: flex; flex-direction: column; align-items: center; justify-content: safe center; overflow-y: auto; padding: 44px 20px 20px; background: radial-gradient(ellipse at 25% 35%, #5f6a9ab8, transparent 55%), #17243ccc; backdrop-filter: blur(6px); }
.intro { text-align: center; margin-bottom: 26px; }
.eyebrow { color: #dce6ff; font-size: 10px; letter-spacing: .22em; font-weight: 600; }
.intro p { margin: 10px 0 0; color: white; font-size: 16px; letter-spacing: .06em; }
.login-card { width: 100%; max-width: 452px; border: 1px solid #e8edf5; background: white; border-radius: 26px; overflow: hidden; box-shadow: 0 18px 55px #344c8c0f, 0 3px 12px #344c8c05; }
.card-banner { position: relative; overflow: hidden; background: linear-gradient(112deg,#4f46e5 0%,#2563eb 58%,#06b6d4 110%); color: white; padding: 26px 30px 28px; }
.banner-top { position: relative; z-index: 1; display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 11px; color: #e0edff; }
.verified { display: inline-flex; align-items: center; gap: 5px; padding: 5px 9px; border-radius: 20px; background: #ffffff24; color: white; font-size: 10px; letter-spacing: .04em; }
.card-banner h1 { position: relative; z-index: 1; font-size: 26px; letter-spacing: .04em; margin: 20px 0 8px; }
.card-banner p { position: relative; z-index: 1; font-size: 12px; margin: 0; color: #e1edff; line-height: 1.7; }
.banner-orbit { position: absolute; height: 220px; width: 220px; border: 1px solid #ffffff1f; border-radius: 50%; right: -100px; bottom: -140px; box-shadow: 0 0 0 30px #ffffff06,0 0 0 60px #ffffff05; }
.login-form { display: flex; flex-direction: column; gap: 21px; padding: 30px; }
.field label { display: block; font-size: 13px; color: #334155; font-weight: 600; margin-bottom: 9px; }
.email-input { position: relative; }
.email-input svg { position: absolute; left: 14px; top: 50%; transform: translateY(-50%); pointer-events: none; color: #718198; }
.email-input input.m01-input { padding-left: 44px; line-height: 1.5; }
.helper { color: #64748b; font-size: 11px; line-height: 1.6; margin: 8px 0 0; }
.field-error { font-size: 12px; margin: 7px 0 0; color: #b42335; line-height: 1.5; }
.code-row { display: flex; gap: 10px; }
.code-input { flex: 1; }
.send-button { flex: 0 0 118px; border: 1px solid #e2e7fc; background: #eef2ff; color: #4338ca; font-size: 12px; font-weight: 600; border-radius: 12px; padding: 8px 6px; display: flex; align-items: center; justify-content: center; gap: 5px; transition: background .18s; }
.send-button:hover:not(:disabled) { background: #e0e7ff; }
.send-button:disabled { color: #64748b; background: #f1f4f8; border-color: #e7ebf1; }
.login-button { margin-top: 3px; min-height: 49px !important; width: 100%; }
.login-button:hover:not(:disabled) { background: linear-gradient(100deg, #4338ca, #1d4ed8); }
.signup-note { text-align: center; color: #64748b; line-height: 1.8; font-size: 11px; margin: -2px 0 0; }
.secure-note { color: #e1e9ff; font-size: 11px; display: flex; align-items: center; gap: 6px; margin: 24px 0 0; }
.retry-button { border: 0; background: none; color: #4338ca; font-size: 13px; text-decoration: underline; padding: 8px; }
@media (max-width: 480px) { .login-page { padding: 28px 16px 12px; } .intro { margin-bottom: 22px; } .intro p { font-size: 14px; } .card-banner { padding: 23px 24px; } .card-banner h1 { font-size: 24px; } .login-form { padding: 26px 22px; gap: 19px; } .send-button { flex-basis: 108px; } }
@media (max-width: 360px) { .login-form { padding: 24px 18px; } .send-button { flex-basis: 100px; font-size: 11px; } .code-row { gap: 7px; } .card-banner { padding: 22px 20px; } }
</style>
