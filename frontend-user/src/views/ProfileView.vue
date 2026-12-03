<template>
  <div v-loading="loading">
    <div class="card" style="display: flex; align-items: center; gap: 16px">
      <el-avatar :size="64" :src="assetUrl(user?.icon)" />
      <div style="flex: 1">
        <h2 style="margin: 0 0 6px">{{ user?.nickName || '未登录' }}</h2>
        <div class="muted">用户 ID：{{ user?.id }}</div>
      </div>
      <el-button type="danger" plain @click="logout">退出登录</el-button>
    </div>

    <div class="card" style="margin-top: 16px; display: flex; gap: 12px; flex-wrap: wrap">
      <el-button @click="router.push('/orders')">我的订单</el-button>
      <el-button @click="router.push('/notices')">站内信</el-button>
      <el-button type="primary" @click="router.push('/blog/edit')">写探店笔记</el-button>
    </div>

    <h3 class="section-title">我的笔记</h3>
    <div class="card">
      <div
        v-for="blog in blogs"
        :key="blog.id"
        class="blog-card"
        @click="router.push(`/blog/${blog.id}`)"
      >
        <img v-if="blogImage(blog)" :src="blogImage(blog)" alt="" />
        <div style="flex: 1; min-width: 0">
          <h3>{{ blog.title }}</h3>
          <p>{{ plainContent(blog.content) }}</p>
          <div class="muted" style="margin-top: 6px">
            👍 {{ blog.liked || 0 }} · 💬 {{ blog.comments || 0 }} ·
            {{ formatTime(blog.createTime) }}
          </div>
        </div>
      </div>
      <el-empty v-if="!blogs.length && !loading" description="还没有写过笔记" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { clearSession } from '../session'
import { assetUrl, firstImage, formatTime, plainContent } from '../utils'
import type { Blog, UserInfo } from '../types'

const router = useRouter()
const user = ref<UserInfo | null>(null)
const blogs = ref<Blog[]>([])
const loading = ref(false)

function blogImage(blog: Blog) {
  return firstImage(blog.images) || assetUrl(blog.icon)
}

function logout() {
  clearSession()
  router.push('/login')
}

onMounted(async () => {
  loading.value = true
  try {
    user.value = await userApi.me()
    blogs.value = await userApi.myBlogs(1)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
})
</script>
