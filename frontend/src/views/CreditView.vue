<script setup>
import { session } from '../state/session.js'
import { creditClient } from '../api/credit.js'
import CreditPanel from '../components/CreditPanel.vue'
import ProfileSidebar from '../components/ProfileSidebar.vue'
</script>
<template><main class="credit-page"><ProfileSidebar /><CreditPanel v-if="session.user" :client="creditClient" :user-id="session.user.userId" /></main></template>
<style scoped>.credit-page{max-width:1100px;margin:30px auto;display:grid;grid-template-columns:280px 1fr;gap:24px;padding:20px}.credit-page :deep(.d-credit-panel){padding:24px;background:white;border:1px solid #e3e8f1;border-radius:18px}@media(max-width:760px){.credit-page{grid-template-columns:1fr;padding:16px}}</style>
