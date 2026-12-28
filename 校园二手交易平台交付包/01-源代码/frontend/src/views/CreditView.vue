<script setup>
import { session } from '../state/session.js'
import { creditClient } from '../api/credit.js'
import CreditPanel from '../components/CreditPanel.vue'
import ProfileSidebar from '../components/ProfileSidebar.vue'
import ProfileBackLink from '../components/ProfileBackLink.vue'
</script>
<template>
  <main class="credit-page ui-page">
    <div class="back-row"><ProfileBackLink /></div>
    <div class="ui-profile-layout">
      <ProfileSidebar />
      <CreditPanel v-if="session.user" :client="creditClient" :user-id="session.user.userId" />
    </div>
  </main>
</template>
