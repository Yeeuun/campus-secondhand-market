import { createRouter, createWebHistory } from 'vue-router'
import Placeholder from '../views/Placeholder.vue'

/**
 * 路由顺序要求：/items/publish 必须排在 /items/:id 之前，否则会被 :id 吞掉。
 * 其余 /orders、/messages、/reports、/login 属于 C/A/D 模块，预览时用占位页承接跳转。
 */
const routes = [
  { path: '/', redirect: '/items' },
  { path: '/items', component: () => import('../views/ItemList.vue') },
  { path: '/items/publish', component: () => import('../views/ItemPublish.vue') },
  { path: '/items/:id', component: () => import('../views/ItemDetail.vue') },
  { path: '/my/items', component: () => import('../views/MyItems.vue') },
  { path: '/my/favorites', component: () => import('../views/Favorites.vue') },
  {
    path: '/orders/new',
    component: Placeholder,
    props: { module: 'C', title: '确认下单页', desc: '该页面由 C 模块提供，B 模块仅在 URL 上携带 itemId 跳转。' }
  },
  {
    path: '/messages',
    component: Placeholder,
    props: { module: 'A', title: '会话页', desc: '该页面由 A 模块提供，B 模块仅在 URL 上携带 itemId 跳转。' }
  },
  {
    path: '/reports/new',
    component: Placeholder,
    props: { module: 'D', title: '举报页', desc: '该页面由 D 模块提供，B 模块仅在 URL 上携带 itemId 跳转。' }
  },
  {
    path: '/login',
    component: Placeholder,
    props: { module: 'A', title: '登录页', desc: '该页面由 A 模块提供，B 模块在未登录时携带 redirect 参数回跳。' }
  },
  { path: '/:pathMatch(.*)*', redirect: '/items' }
]

export default createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})
