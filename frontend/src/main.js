import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router/index.js'
import { onSessionInvalid } from './api/m01/http.js'

onSessionInvalid(({ silent }) => {
  const current = router.currentRoute.value
  if (!silent && current.meta.requiresAuth) {
    router.replace({ name: 'login', query: { redirect: current.fullPath } })
  }
})

createApp(App).use(router).mount('#app')
