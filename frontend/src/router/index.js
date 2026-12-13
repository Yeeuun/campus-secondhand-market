import { createRouter, createWebHistory } from 'vue-router'
import MarketLayout from '../layouts/MarketLayout.vue'
import OrdersView from '../views/orders/OrdersView.vue'

export default createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/orders' },
    { path: '/orders', component: MarketLayout, children: [
      { path: '', name: 'orders', component: OrdersView },
    ] },
  ],
})
