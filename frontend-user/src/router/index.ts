import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '../session'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
    },
    {
      path: '/',
      component: () => import('../layouts/UserLayout.vue'),
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('../views/HomeView.vue'),
          meta: { fullBleed: true },
        },
        {
          path: 'shops',
          name: 'shops',
          component: () => import('../views/ShopListView.vue'),
          meta: { fullBleed: true },
        },
        {
          path: 'city',
          name: 'city',
          component: () => import('../views/CityView.vue'),
          meta: { fullBleed: true, hideTab: true },
        },
        {
          path: 'bookings',
          name: 'bookings',
          component: () => import('../views/BookingsView.vue'),
          meta: { auth: true, fullBleed: true, hideTab: true },
        },
        {
          path: 'search',
          name: 'ai-search',
          component: () => import('../views/AiSearchView.vue'),
          meta: { fullBleed: true, hideTab: true },
        },
        {
          path: 'shop/:id',
          name: 'shop-detail',
          component: () => import('../views/ShopDetailView.vue'),
          // 详情页有自己的底部操作栏，不显示 TabBar
          meta: { fullBleed: true, hideTab: true },
        },
        {
          path: 'blog/:id',
          name: 'blog-detail',
          component: () => import('../views/BlogDetailView.vue'),
        },
        {
          path: 'blog/edit',
          name: 'blog-edit',
          component: () => import('../views/BlogEditView.vue'),
          meta: { auth: true, fullBleed: true, hideTab: true },
        },
        {
          path: 'pay/:orderId',
          name: 'pay',
          component: () => import('../views/PaymentView.vue'),
          meta: { auth: true, fullBleed: true, hideTab: true },
        },
        {
          path: 'orders',
          name: 'orders',
          component: () => import('../views/OrdersView.vue'),
          meta: { auth: true, fullBleed: true },
        },
        {
          path: 'notices',
          name: 'notices',
          component: () => import('../views/NoticesView.vue'),
          meta: { auth: true, fullBleed: true },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('../views/ProfileView.vue'),
          meta: { auth: true, fullBleed: true },
        },
        {
          path: 'profile/edit',
          name: 'profile-edit',
          component: () => import('../views/ProfileEditView.vue'),
          meta: { auth: true, fullBleed: true, hideTab: true },
        },
        {
          path: 'follow/:type',
          name: 'follow-list',
          component: () => import('../views/FollowListView.vue'),
          meta: { auth: true, hideTab: true },
        },
        {
          path: 'ai',
          name: 'ai',
          component: () => import('../views/AiChatView.vue'),
          meta: { auth: true, fullBleed: true, hideTab: true },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach((to) => {
  if (to.meta.auth && !getToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && getToken()) {
    return { path: '/' }
  }
  return true
})

export default router
