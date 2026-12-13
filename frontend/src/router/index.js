import { createRouter, createWebHistory } from 'vue-router'
import { restoreSession, session } from '../state/session.js'
import LoginView from '../views/LoginView.vue'
import ProfileView from '../views/ProfileView.vue'
import PublicProfileView from '../views/PublicProfileView.vue'
import OrdersView from '../views/orders/OrdersView.vue'
import MessagesView from '../views/MessagesView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/me' },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/me', name: 'me', component: ProfileView, meta: { requiresAuth: true } },
    { path: '/orders', name: 'orders', component: OrdersView, meta: { requiresAuth: true } },
    { path: '/messages', name: 'messages', component: MessagesView, meta: { requiresAuth: true } },
    { path: '/profiles/:id(\\d+)', name: 'public-profile', component: PublicProfileView, meta: { requiresAuth: true } },
    { path: '/:pathMatch(.*)*', redirect: '/me' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(async to => {
  await restoreSession()
  if (session.phase === 'error') return true
  if (to.meta.requiresAuth && !session.user) return { name: 'login', query: { redirect: to.fullPath } }
  if (to.name === 'login' && session.user) return { name: 'me' }
})
