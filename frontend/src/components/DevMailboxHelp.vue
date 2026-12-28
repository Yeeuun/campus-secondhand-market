<template>
  <details class="dev-help">
    <summary>本地联调收件说明</summary>
    <p>当前如使用后端测试 Mock，请在本机打开 <code>backend/target/test-mailbox/</code> 最新收件文件，核对收件地址后输入验证码。MySQL dev 模式使用 <code>target/m01-mailbox/</code>。页面不会显示验证码。</p>
  </details>
</template>

<style scoped>
.dev-help { border-top: 1px solid #edf0f5; padding-top: 14px; color: #64748b; font-size: 11px; line-height: 1.7; margin-top: -4px; }
.dev-help summary { cursor: pointer; }
.dev-help p { margin: 9px 0 0; }
.dev-help code { overflow-wrap: anywhere; font-size: 10px; }
</style>
