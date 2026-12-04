<template>
  <nav class="tabbar">
    <router-link
      v-for="tab in tabs"
      :key="tab.to"
      :to="tab.to"
      class="tab-item"
      :class="{ active: tab.match(route.path) }"
    >
      <span v-html="tab.icon" />
      <span>{{ tab.name }}</span>
      <i v-if="tab.key === 'bell' && unread > 0" class="tab-badge">
        {{ unread > 99 ? '99+' : unread }}
      </i>
    </router-link>
  </nav>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { userApi } from '../api/user'
import { getToken } from '../session'

const route = useRoute()
const unread = ref(0)

/**
 * 图标直接内置 SVG（lucide 风格线性图标），
 * 不额外引图标库，打包体积小、颜色跟随文字
 */
const stroke = 'fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"'

const tabs = [
  {
    name: '首页',
    to: '/',
    key: 'home',
    icon: `<svg viewBox="0 0 24 24" ${stroke}><path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/></svg>`,
    match: (path: string) => path === '/',
  },
  {
    name: '附近',
    to: '/shops',
    key: 'near',
    icon: `<svg viewBox="0 0 24 24" ${stroke}><circle cx="12" cy="12" r="9"/><path d="m16.2 7.8-2.1 6.3-6.3 2.1 2.1-6.3z"/></svg>`,
    match: (path: string) => path.startsWith('/shops') || path.startsWith('/shop/'),
  },
  {
    name: '订单',
    to: '/orders',
    key: 'order',
    icon: `<svg viewBox="0 0 24 24" ${stroke}><path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z"/><path d="M3 6h18"/><path d="M16 10a4 4 0 0 1-8 0"/></svg>`,
    match: (path: string) => path.startsWith('/orders') || path.startsWith('/pay'),
  },
  {
    name: '消息',
    to: '/notices',
    key: 'bell',
    icon: `<svg viewBox="0 0 24 24" ${stroke}><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.7 21a2 2 0 0 1-3.4 0"/></svg>`,
    match: (path: string) => path.startsWith('/notices'),
  },
  {
    name: '我的',
    to: '/profile',
    key: 'user',
    icon: `<svg viewBox="0 0 24 24" ${stroke}><path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/></svg>`,
    match: (path: string) => path.startsWith('/profile'),
  },
]

/** 未读数：进页面、切路由时刷新（读完消息回来徽标要消失） */
async function refreshUnread() {
  if (!getToken()) {
    unread.value = 0
    return
  }
  try {
    const res = await userApi.unread()
    unread.value = res.total
  } catch {
    // 未登录或接口异常都不影响导航
  }
}

watch(() => route.fullPath, refreshUnread, { immediate: true })
</script>
