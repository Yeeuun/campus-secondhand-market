<script setup>
import { computed, onUnmounted, ref, watch } from 'vue'
import { session, reloadUser } from '../state/session.js'
import { patchMe, uploadAvatar } from '../api/m01/index.js'
import { avatarError, formatDate, nicknameError } from '../utils/m01.js'
import AppIcon from '../components/AppIcon.vue'
import UserAvatar from '../components/UserAvatar.vue'
import StatusMessage from '../components/StatusMessage.vue'
import ProfileSidebar from '../components/ProfileSidebar.vue'

const nickname = ref('')
const bio = ref('')
const stagedAvatar = ref(null)
const preview = ref('')
const uploading = ref(false)
const saving = ref(false)
const error = ref('')
const success = ref('')
const uploadError = ref('')
const selectedName = ref('')
const touched = ref(false)
const input = ref(null)
let fileGeneration = 0
const nicknameIssue = computed(() => nicknameError(nickname.value))
const bioTooLong = computed(() => [...bio.value].length > 100)
const busy = computed(() => uploading.value || saving.value)
const changed = computed(() => session.user && (nickname.value.trim() !== session.user.nickname || stagedAvatar.value !== session.user.avatarUrl || bio.value !== (session.user.bio || '')))

function revokePreview() {
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = ''
}

function resetDraft() {
  fileGeneration++
  nickname.value = session.user?.nickname || ''
  bio.value = session.user?.bio || ''
  stagedAvatar.value = session.user?.avatarUrl || null
  revokePreview()
  selectedName.value = ''
  touched.value = false
  if (input.value) input.value.value = ''
}

watch(() => session.user, resetDraft, { immediate: true })

function cancel() {
  if (busy.value) return
  resetDraft(); error.value = ''; uploadError.value = ''; success.value = '已取消修改，恢复为已保存的资料。'
}

async function chooseAvatar(event) {
  const file = event.target.files?.[0]
  if (!file || busy.value) return
  uploadError.value = ''; error.value = ''; success.value = ''
  const invalid = avatarError(file)
  if (invalid) { uploadError.value = invalid; event.target.value = ''; return }
  const generation = ++fileGeneration
  revokePreview()
  preview.value = URL.createObjectURL(file)
  selectedName.value = file.name
  uploading.value = true
  try {
    // Preview is local. Only the successfully uploaded server URL can be saved.
    const result = await uploadAvatar(file)
    if (generation === fileGeneration) stagedAvatar.value = result.url
  } catch (failure) {
    if (generation === fileGeneration) {
      uploadError.value = `头像上传失败：${failure.message}`
      revokePreview(); selectedName.value = ''; event.target.value = ''
    }
  } finally { uploading.value = false }
}

async function save() {
  if (busy.value || !changed.value) return
  touched.value = true; error.value = ''; success.value = ''
  if (nicknameIssue.value || bioTooLong.value) return
  saving.value = true
  try {
    const fields = {}
    if (nickname.value.trim() !== session.user.nickname) fields.nickname = nickname.value.trim()
    if (bio.value !== (session.user.bio || '')) fields.bio = bio.value
    if (stagedAvatar.value !== session.user.avatarUrl) fields.avatarUrl = stagedAvatar.value
    await patchMe(fields)
    await reloadUser()
    success.value = '资料保存成功，最新信息已同步。'
  } catch (failure) { error.value = failure.message }
  finally { saving.value = false }
}

onUnmounted(() => { fileGeneration++; revokePreview() })
</script>

<template>
  <main v-if="session.user" class="profile-page">
    <div class="breadcrumb">个人中心 <span>/</span> <strong>个人资料</strong></div>
    <div class="profile-layout">
      <ProfileSidebar />
      <section class="profile-card" aria-labelledby="profile-title">
        <div class="section-heading"><span class="section-icon"><AppIcon name="user" :size="21" /></span><div><h1 id="profile-title">个人资料</h1><p>完善你的校园名片，让每一次交流更亲近。</p></div></div>
        <form novalidate :aria-busy="busy" @submit.prevent="save">
          <div class="messages"><StatusMessage v-if="error" kind="error">{{ error }}</StatusMessage><StatusMessage v-if="success" kind="success">{{ success }}</StatusMessage></div>
          <div class="avatar-field">
            <div class="avatar-preview"><UserAvatar :url="preview || stagedAvatar" :nickname="nickname || session.user.nickname" :size="88" /><span v-if="uploading" class="avatar-loading"><span class="m01-spinner"></span></span></div>
            <div class="avatar-options">
              <strong>个人头像</strong>
              <p>选择一张图片，作为你的校园名片。</p>
              <input id="avatar-file" ref="input" class="file-input" type="file" accept="image/jpeg,image/png,.jpg,.jpeg,.png" :disabled="busy" aria-describedby="avatar-help avatar-error" @change="chooseAvatar" />
              <button class="m01-button upload-button" type="button" :disabled="busy" @click="input?.click()"><span v-if="uploading" class="m01-spinner"></span><AppIcon v-else name="upload" :size="15" />{{ uploading ? '正在上传' : '上传头像' }}</button>
              <p id="avatar-help" class="avatar-help">支持 JPEG、PNG，大小不超过 2 MiB。</p>
              <p v-if="selectedName" class="selected-file">{{ selectedName }} · {{ uploading ? '正在上传' : '已上传，保存后生效' }}</p>
              <p v-if="uploadError" id="avatar-error" class="field-error" role="alert">{{ uploadError }}</p>
            </div>
          </div>
          <div class="form-fields">
            <div class="field">
              <label for="nickname">昵称 <span>必填</span></label>
              <input id="nickname" v-model="nickname" class="m01-input" type="text" autocomplete="nickname" :disabled="busy" :aria-invalid="touched && !!nicknameIssue" aria-describedby="nickname-help nickname-error" @blur="touched = true" @input="success = ''; error = ''" />
              <div id="nickname-help" class="field-meta"><span>你在校园集市展示的名字，1–64 个字符。</span><span :class="{ 'too-long': [...nickname.trim()].length > 64 }">{{ [...nickname.trim()].length }}/64</span></div>
              <p v-if="touched && nicknameIssue" id="nickname-error" class="field-error">{{ nicknameIssue }}</p>
            </div>
            <div class="field"><label for="bio">个人简介 <span>选填</span></label><textarea id="bio" v-model="bio" class="m01-input bio-input" :disabled="busy" aria-describedby="bio-help bio-error"></textarea><div id="bio-help" class="field-meta"><span>公开展示，可留空。</span><span :class="{ 'too-long': bioTooLong }">{{ [...bio].length }}/100</span></div><p v-if="bioTooLong" id="bio-error" class="field-error" role="alert">个人简介不能超过100字</p></div>
            <div v-if="session.user.email" class="field"><label>校园邮箱</label><div class="read-only">{{ session.user.email }}</div></div>
            <div class="field"><label>注册时间</label><div class="read-only"><AppIcon name="book" :size="16" /><time :datetime="session.user.registeredAt">{{ formatDate(session.user.registeredAt) }}</time><span class="readonly-label">不可修改</span></div></div>
          </div>
          <div class="privacy-note"><AppIcon name="shield" :size="17" /><p>昵称、头像和简介将展示在你的公开主页中。校园邮箱及账号安全信息不会公开。</p></div>
          <div class="form-actions"><button class="m01-button primary" type="submit" :disabled="busy || !changed"><span v-if="saving" class="m01-spinner"></span><AppIcon v-else name="check" :size="17" />{{ saving ? '正在保存' : '保存修改' }}</button><button class="m01-button" type="button" :disabled="busy" @click="cancel">取消</button><span v-if="!changed" class="saved-status">资料已同步</span></div>
        </form>
      </section>
    </div>
  </main>
</template>

<style scoped>
.profile-page { width: 100%; max-width: 1180px; margin: 0 auto; padding: 30px 28px 38px; flex: 1; }
.breadcrumb { font-size: 12px; color: #64748b; margin: 2px 0 24px; }
.breadcrumb span { margin: 0 11px; color: #bac3d2; }
.breadcrumb strong { color: #4c5b76; font-weight: 500; }
.profile-layout { display: grid; grid-template-columns: 255px minmax(0,1fr); gap: 26px; align-items: start; }
.profile-card { background: white; border: 1px solid #e3e8f1; border-radius: 23px; padding: 30px 34px; box-shadow: 0 3px 10px #253b6404; min-width: 0; }
.section-heading { display: flex; align-items: center; gap: 13px; border-bottom: 1px solid #edf0f5; padding-bottom: 24px; }
.section-icon { background: #eef2ff; color: #4f46e5; width: 42px; height: 42px; border-radius: 13px; display: grid; place-items: center; }
.section-heading h1 { font-size: 20px; margin: 0 0 6px; letter-spacing: .025em; }
.section-heading p { font-size: 12px; margin: 0; color: #64748b; line-height: 1.6; }
.messages { display: flex; flex-direction: column; gap: 10px; }
.messages:not(:empty) { margin-top: 22px; }
.avatar-field { display: flex; align-items: center; gap: 24px; padding: 30px 0; border-bottom: 1px solid #edf0f5; }
.avatar-preview { position: relative; align-self: flex-start; padding-top: 2px; }
.avatar-loading { position: absolute; inset: 2px 0 0; display: grid; place-items: center; border-radius: 25%; color: white; background: #1e293b66; }
.avatar-options { min-width: 0; }
.avatar-options strong { display: block; font-size: 13px; color: #334155; }
.avatar-options > p { color: #64748b; font-size: 11px; line-height: 1.6; margin: 7px 0 12px; }
.upload-button { padding: 7px 12px !important; min-height: 36px !important; font-size: 12px !important; }
.file-input { display: none; }
.avatar-options .avatar-help { margin: 10px 0 0; }
.selected-file { overflow-wrap: anywhere; color: #047857 !important; }
.form-fields { max-width: 510px; display: flex; flex-direction: column; gap: 25px; padding: 28px 0; }
.bio-input { width:100%; min-height:90px; resize:vertical; }
.field label { display: block; font-size: 13px; font-weight: 600; color: #334155; margin-bottom: 10px; }
.field label > span { color: #64748b; font-size: 10px; font-weight: 400; margin-left: 6px; }
.field-meta { display: flex; justify-content: space-between; gap: 10px; color: #64748b; font-size: 10px; margin-top: 9px; line-height: 1.7; }
.field-meta > span:last-child { flex-shrink: 0; }
.too-long, .field-error { color: #b42335 !important; }
.field-error { font-size: 12px !important; line-height: 1.7; margin: 7px 0 0 !important; }
.read-only { min-height: 45px; border-radius: 11px; padding: 12px 14px; background: #f7f9fc; display: flex; align-items: center; gap: 9px; color: #53637d; font-size: 13px; overflow-wrap: anywhere; }
.readonly-label { margin-left: auto; color: #64748b; font-size: 10px; }
.privacy-note { border-radius: 12px; background: #f6f8ff; display: flex; align-items: center; gap: 10px; padding: 13px 16px; color: #5b6b8b; }
.privacy-note svg { flex-shrink: 0; color: #6479bd; }
.privacy-note p { font-size: 11px; line-height: 1.8; margin: 0; }
.form-actions { display: flex; align-items: center; gap: 12px; padding-top: 26px; margin-top: 25px; border-top: 1px solid #edf0f5; }
.saved-status { color: #64748b; margin-left: auto; font-size: 11px; }
@media (max-width: 980px) { .profile-layout { grid-template-columns: 220px minmax(0,1fr); gap: 20px; } .profile-card { padding: 28px; } }
@media (max-width: 760px) { .profile-page { padding: 24px 18px; } .profile-layout { grid-template-columns: minmax(0,1fr); } .breadcrumb { margin-bottom: 20px; } .profile-card { padding: 25px 22px; } }
@media (max-width: 400px) { .avatar-field { gap: 16px; } .avatar-preview :deep(.avatar) { width: 70px !important; height: 70px !important; font-size: 24px !important; } .profile-card { padding: 24px 18px; } .section-heading p { font-size: 11px; } .saved-status { display: none; } .form-actions .m01-button { padding-left: 16px; padding-right: 16px; } .field-meta { font-size: 10px; } }
</style>
