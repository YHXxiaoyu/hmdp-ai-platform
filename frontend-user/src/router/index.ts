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
      component: () => import('../layouts/UserLayout.vue'),
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('../views/HomeView.vue'),
        },
        {
          path: 'shops',
          name: 'shops',
          component: () => import('../views/ShopListView.vue'),
        },
        {
          path: 'shop/:id',
          name: 'shop-detail',
          component: () => import('../views/ShopDetailView.vue'),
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
          meta: { auth: true },
        },
        {
          path: 'pay/:orderId',
          name: 'pay',
          component: () => import('../views/PaymentView.vue'),
          meta: { auth: true },
        },
        {
          path: 'orders',
          name: 'orders',
          component: () => import('../views/OrdersView.vue'),
          meta: { auth: true },
        },
        {
          path: 'notices',
          name: 'notices',
          component: () => import('../views/NoticesView.vue'),
          meta: { auth: true },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('../views/ProfileView.vue'),
          meta: { auth: true },
        },
        {
          path: 'ai',
          name: 'ai',
          component: () => import('../views/AiChatView.vue'),
          meta: { auth: true },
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
