import { createRouter, createWebHistory } from 'vue-router'
import { restoreSession, session } from '../state/session.js'
import LoginView from '../views/LoginView.vue'
import CreditView from '../views/CreditView.vue'
import ProfileView from '../views/ProfileView.vue'
import BlocksView from '../views/BlocksView.vue'
import PublicProfileView from '../views/PublicProfileView.vue'
import OrdersView from '../views/orders/OrdersView.vue'
import MessagesView from '../views/MessagesView.vue'
import ItemList from '../views/items/ItemList.vue'
import ItemDetail from '../views/items/ItemDetail.vue'
import ItemPublish from '../views/items/ItemPublish.vue'
import MyItems from '../views/items/MyItems.vue'
import Favorites from '../views/items/Favorites.vue'
import ReviewView from '../views/ReviewView.vue'
import ReportView from '../views/ReportView.vue'
import WantedView from '../views/wanted/WantedView.vue'
import SubscriptionView from '../views/SubscriptionView.vue'
import { createAuthGuard } from './authGuard.js'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/items' },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/items', name: 'items', component: ItemList, meta: { requiresAuth: true } },
    { path: '/items/publish', name: 'item-publish', component: ItemPublish, meta: { requiresAuth: true } },
    { path: '/items/:id(\\d+)', name: 'item-detail', component: ItemDetail, meta: { requiresAuth: true } },
    { path: '/my/items', name: 'my-items', component: MyItems, meta: { requiresAuth: true } },
    { path: '/my/favorites', name: 'favorites', component: Favorites, meta: { requiresAuth: true } },
    { path: '/wanted', name: 'wanted', component: WantedView, meta: { requiresAuth: true } },
    { path: '/my/wanted', name: 'my-wanted', component: WantedView, meta: { requiresAuth: true } },
    { path: '/me/credit', name: 'my-credit', component: CreditView, meta: { requiresAuth: true } },
    { path: '/me', name: 'me', component: ProfileView, meta: { requiresAuth: true } },
    { path: '/me/blocks', name: 'blocks', component: BlocksView, meta: { requiresAuth: true } },
    { path: '/me/subscriptions', name: 'subscriptions', component: SubscriptionView, meta: { requiresAuth: true } },
    { path: '/orders', name: 'orders', component: OrdersView, meta: { requiresAuth: true } },
    { path: '/orders/:orderId(\\d+)/review', name: 'review', component: ReviewView, meta: { requiresAuth: true } },
    { path: '/messages', name: 'messages', component: MessagesView, meta: { requiresAuth: true } },
    { path: '/profiles/:id(\\d+)', name: 'public-profile', component: PublicProfileView, meta: { requiresAuth: true } },
    { path: '/reports/new', name: 'report-not-integrated', component: ReportView, meta: { requiresAuth: true } },
    { path: '/:pathMatch(.*)*', redirect: '/items' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(createAuthGuard(restoreSession, session))
