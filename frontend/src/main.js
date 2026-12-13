import { createApp } from 'vue'
import { ElButton, ElDialog, ElPagination, ElSkeleton } from 'element-plus'
import 'element-plus/dist/index.css'
import './styles/theme.css'
import './styles/base.css'
import App from './App.vue'
import router from './router/index.js'

createApp(App).use(router).use(ElButton).use(ElDialog).use(ElPagination).use(ElSkeleton).mount('#app')
