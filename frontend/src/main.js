import { createApp } from 'vue'
import App from './App.vue'
import { ElButton, ElDialog, ElPagination, ElSkeleton } from 'element-plus'
import 'element-plus/dist/index.css'
import './styles.css'
import './styles/m13-actions.css'
import './styles/theme.css'
import './styles/base.css'
import './styles/page-layout.css'
import { router } from './router/index.js'
import { onSessionInvalid } from './api/m01/http.js'

onSessionInvalid(({ silent }) => {
  const current = router.currentRoute.value
  if (!silent && current.meta.requiresAuth) {
    router.replace({ name: 'login', query: { redirect: current.fullPath } })
  }
})

createApp(App).use(router).use(ElButton).use(ElDialog).use(ElPagination).use(ElSkeleton).mount('#app')
