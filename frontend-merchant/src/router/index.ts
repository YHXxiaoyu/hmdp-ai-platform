import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '../session'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
    },
    {
      path: '/',
      component: () => import('../layouts/ConsoleLayout.vue'),
      redirect: '/dashboard',
      children: [
        {
          path: 'dashboard',
          name: 'dashboard',
          component: () => import('../views/DashboardView.vue'),
          meta: { title: '经营看板' },
        },
        {
          path: 'stats',
          name: 'stats',
          component: () => import('../views/StatsView.vue'),
          meta: { title: '数据分析' },
        },
        {
          path: 'orders',
          name: 'orders',
          component: () => import('../views/OrdersView.vue'),
          meta: { title: '订单与核销' },
        },
        {
          path: 'vouchers',
          name: 'vouchers',
          component: () => import('../views/VouchersView.vue'),
          meta: { title: '优惠券' },
        },
        {
          path: 'bookings',
          name: 'bookings',
          component: () => import('../views/BookingsView.vue'),
          meta: { title: '预约管理' },
        },
        {
          path: 'reviews',
          name: 'reviews',
          component: () => import('../views/ReviewsView.vue'),
          meta: { title: '评价回复' },
        },
        {
          path: 'shop',
          name: 'shop',
          component: () => import('../views/ShopView.vue'),
          meta: { title: '店铺设置' },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach((to) => {
  const token = getToken()
  if (to.path !== '/login' && !token) {
    return { path: '/login' }
  }
  if (to.path === '/login' && token) {
    return { path: '/' }
  }
  return true
})

export default router
