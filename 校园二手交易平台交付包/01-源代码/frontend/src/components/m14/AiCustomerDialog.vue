<script setup>
import AiCustomerPanel from './AiCustomerPanel.vue'

defineProps({
  modelValue: Boolean,
  itemId: { type: [Number, String], default: null },
  conversationId: { type: [Number, String], default: null },
  scene: { type: String, default: null },
  wantedAvailable: { type: Boolean, default: false },
  canConsult: { type: Boolean, default: true },
  usable: { type: Boolean, default: true },
  limited: { type: Boolean, default: false },
  retryAfterSeconds: { type: Number, default: null }
})
const emit = defineEmits(['update:modelValue', 'consult', 'degraded', 'search', 'wanted'])
</script>

<template>
  <el-dialog :model-value="modelValue" class="m14-chat-dialog" title="AI 智能客服"
    width="min(600px, calc(100vw - 32px))" align-center destroy-on-close
    @update:model-value="emit('update:modelValue', $event)">
    <AiCustomerPanel v-if="modelValue" :item-id="itemId" :conversation-id="conversationId"
      :scene="scene" :wanted-available="wantedAvailable" :can-consult="canConsult" :usable="usable" :limited="limited" :retry-after-seconds="retryAfterSeconds" @consult="canConsult && emit('consult')"
      @search="emit('search')" @wanted="emit('wanted')" @degraded="(reason, seconds) => emit('degraded', reason, seconds)" />
  </el-dialog>
</template>

<style>
/* Dialog is teleported to body. Scope these rules to the M14 dialog class. */
.m14-chat-dialog.el-dialog {
  display:flex;
  flex-direction:column;
  box-sizing:border-box;
  height:min(640px, calc(100vh - 32px));
  height:min(640px, calc(100dvh - 32px));
  max-height:calc(100vh - 32px);
  max-height:calc(100dvh - 32px);
  margin:auto !important;
  padding:0;
  overflow:hidden;
  border:1px solid #e3e8f1;
  border-radius:23px;
  box-shadow:0 3px 10px #253b6404;
}
.m14-chat-dialog .el-dialog__header {
  flex:none;
  margin:0;
  padding:20px 50px 20px 24px;
  background:#fff;
  border-bottom:1px solid #edf0f5;
}
.m14-chat-dialog .el-dialog__title { color:#1e293b; font-weight:600; font-size:20px; }
.m14-chat-dialog .el-dialog__headerbtn { top:8px; right:8px; }
.m14-chat-dialog .el-dialog__headerbtn:hover .el-dialog__close { color:#4338ca; }
.m14-chat-dialog .el-dialog__body {
  flex:1;
  min-height:0;
  padding:0;
  overflow:hidden;
  background:#f6f7fb;
}
@media (max-width:480px) {
  .m14-chat-dialog .el-dialog__header { padding:16px 44px 16px 16px; }
}
</style>
