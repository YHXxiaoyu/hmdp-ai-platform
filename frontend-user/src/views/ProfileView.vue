<template>
  <div class="profile-page" v-loading="loading">
    <!-- 个人资料卡 -->
    <div class="profile-card">
      <img
        v-if="user?.icon"
        class="avatar"
        :src="assetUrl(user.icon)"
        alt=""
      />
      <div v-else class="avatar avatar-ph">{{ initial(user?.nickName) }}</div>

      <div class="profile-main">
        <h1>{{ user?.nickName || '未登录' }}</h1>
        <p class="profile-sub">
          {{ info?.city || '杭州' }} · ID {{ user?.id || '-' }}
        </p>
        <p v-if="info?.introduce" class="profile-intro">{{ info.introduce }}</p>
      </div>

      <button class="edit-btn" @click="router.push('/profile/edit')">
        编辑资料
      </button>
    </div>

    <!-- 关注 / 粉丝 / 笔记 -->
    <div class="profile-stats">
      <div @click="goFollow('following')">
        <b>{{ counts.following }}</b>
        <span>关注</span>
      </div>
      <div @click="goFollow('followers')">
        <b>{{ counts.followers }}</b>
        <span>粉丝</span>
      </div>
      <div>
        <b>{{ blogs.length }}</b>
        <span>笔记</span>
      </div>
    </div>

    <!-- 快捷入口 -->
    <div class="profile-menu">
      <router-link to="/orders" class="menu-row">
        <span class="menu-ico">🧾</span>
        <span class="menu-name">我的订单</span>
        <span class="chevron">›</span>
      </router-link>
      <router-link to="/bookings" class="menu-row">
        <span class="menu-ico">📅</span>
        <span class="menu-name">我的预约</span>
        <span class="chevron">›</span>
      </router-link>
      <router-link to="/notices" class="menu-row">
        <span class="menu-ico">🔔</span>
        <span class="menu-name">消息</span>
        <span class="chevron">›</span>
      </router-link>
      <router-link to="/blog/edit" class="menu-row">
        <span class="menu-ico">✏️</span>
        <span class="menu-name">写探店笔记</span>
        <span class="chevron">›</span>
      </router-link>
      <!-- 只有名下有店铺的账号才显示 -->
      <a
        v-if="isMerchant"
        :href="merchantUrl"
        target="_blank"
        rel="noopener"
        class="menu-row"
      >
        <span class="menu-ico">🏪</span>
        <span class="menu-name">商家中心</span>
        <span class="chevron">›</span>
      </a>
    </div>

    <!-- 我的笔记 -->
    <div class="profile-blogs">
      <div class="feed-head">
        <h2>我的笔记</h2>
      </div>

      <div v-if="blogs.length" class="masonry">
        <article
          v-for="(blog, index) in blogs"
          :key="blog.id"
          class="note-card"
          @click="router.push(`/blog/${blog.id}`)"
        >
          <div class="note-cover" :class="{ short: index % 4 === 0 }">
            <img
              v-if="blogImage(blog)"
              :src="blogImage(blog)"
              alt=""
              @error="hideBroken"
            />
            <span v-else class="ph">🍜</span>
          </div>
          <div class="note-body">
            <h3>{{ blog.title }}</h3>
            <div class="note-meta">
              <span class="like-count">♥ {{ blog.liked || 0 }}</span>
              <span class="muted">{{ shortTime(blog.createTime) }}</span>
            </div>
          </div>
        </article>
      </div>

      <div v-else-if="!loading" class="empty-state">
        <div class="emoji">📝</div>
        <p>还没有写过笔记</p>
        <router-link to="/blog/edit" class="btn-brand">去写第一篇</router-link>
      </div>
    </div>

    <button class="logout-btn" @click="logout">退出登录</button>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { clearSession } from '../session'
import { assetUrl, firstImage, formatTime } from '../utils'
import type { Blog, FollowCounts, UserInfo, UserProfile } from '../types'

const router = useRouter()

const user = ref<UserInfo | null>(null)
const info = ref<UserProfile | null>(null)
const counts = ref<FollowCounts>({ following: 0, followers: 0 })
const blogs = ref<Blog[]>([])
const loading = ref(false)
const isMerchant = ref(false)
const merchantUrl =
  import.meta.env.VITE_MERCHANT_URL || 'http://localhost:5173'

function initial(name?: string) {
  return (name || '拾').slice(0, 1)
}

function shortTime(value?: string) {
  const full = formatTime(value)
  return full === '-' ? '' : full.slice(0, 10)
}

function blogImage(blog: Blog) {
  return firstImage(blog.images) || assetUrl(blog.icon)
}

function hideBroken(event: Event) {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

function goFollow(type: 'following' | 'followers') {
  if (!user.value) return
  router.push({
    path: `/follow/${type}`,
    query: { userId: user.value.id },
  })
}

function logout() {
  clearSession()
  router.push('/login')
}

onMounted(async () => {
  loading.value = true
  try {
    const me = await userApi.me()
    user.value = me

    const [blogList, count, profile, shops] = await Promise.all([
      userApi.myBlogs(1),
      userApi.followCounts(me.id),
      userApi.userInfo(me.id).catch(() => null),
      userApi.myShops().catch(() => []),
    ])
    blogs.value = blogList
    counts.value = count
    info.value = profile
    isMerchant.value = shops.length > 0
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
})
</script>
