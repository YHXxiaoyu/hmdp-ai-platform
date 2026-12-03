<template>
  <div>
    <header class="user-header">
      <div class="user-header-inner">
        <router-link to="/" class="brand">黑马点评</router-link>
        <router-link to="/" class="nav-link">首页</router-link>
        <router-link to="/orders" class="nav-link">我的订单</router-link>
        <router-link to="/notices" class="nav-link">
          站内信
          <el-badge v-if="unread > 0" :value="unread" :max="99" />
        </router-link>
        <router-link to="/ai" class="nav-link">AI 客服</router-link>
        <router-link to="/profile" class="nav-link">我的</router-link>
        <span style="flex: 1" />
        <template v-if="user">
          <span class="muted">{{ user.nickName }}</span>
          <el-button link type="primary" @click="logout">退出</el-button>
        </template>
        <el-button v-else link type="primary" @click="router.push('/login')">
          登录
        </el-button>
      </div>
    </header>

    <main class="container">
      <router-view />
    </main>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { userApi } from '../api/user'
import { clearSession, getToken, getUser, setUser } from '../session'
import type { UserInfo } from '../types'

const router = useRouter()
const user = ref<UserInfo | null>(getUser())
const unread = ref(0)

onMounted(async () => {
  if (!getToken()) return
  try {
    const me = await userApi.me()
    user.value = me
    setUser(me)
    const count = await userApi.unread()
    unread.value = count.total
  } catch {
    // 登录态失效由拦截器处理
  }
})

function logout() {
  clearSession()
  user.value = null
  unread.value = 0
  router.push('/login')
}
</script>
