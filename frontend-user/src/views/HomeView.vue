<template>
  <div>
    <div class="hero">
      <h1>发现好店，记录生活</h1>
      <p>杭州吃喝玩乐，看点评、抢好券、写探店笔记</p>
      <div style="display: flex; gap: 8px; margin-top: 14px; max-width: 520px">
        <el-input v-model="keyword" placeholder="搜店铺名称" @keyup.enter="search" />
        <el-button type="primary" @click="search">搜索</el-button>
      </div>
    </div>

    <div class="type-grid">
      <div v-for="item in types" :key="item.id" class="type-item" @click="goType(item)">
        <img v-if="item.icon" :src="assetUrl(item.icon)" alt="" />
        <span>{{ item.name }}</span>
      </div>
    </div>

    <div style="display: flex; align-items: center; justify-content: space-between">
      <h3 class="section-title">热门探店</h3>
      <el-button v-if="logged" link type="primary" @click="router.push('/blog/edit')">
        写笔记
      </el-button>
    </div>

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
          <div class="muted" style="margin-top: 8px">
            👍 {{ blog.liked || 0 }} · 💬 {{ blog.comments || 0 }} ·
            {{ blog.name || '匿名用户' }}
          </div>
        </div>
      </div>
      <el-empty v-if="!blogs.length && !loading" description="还没有探店笔记" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getToken } from '../session'
import { assetUrl, firstImage, plainContent } from '../utils'
import type { Blog, ShopType } from '../types'

const router = useRouter()
const types = ref<ShopType[]>([])
const blogs = ref<Blog[]>([])
const keyword = ref('')
const loading = ref(false)
const logged = !!getToken()

function blogImage(blog: Blog) {
  return firstImage(blog.images) || assetUrl(blog.icon)
}

function search() {
  router.push({ path: '/shops', query: { name: keyword.value || undefined } })
}

function goType(type: ShopType) {
  router.push({ path: '/shops', query: { typeId: type.id, typeName: type.name } })
}

onMounted(async () => {
  loading.value = true
  try {
    const [typeList, hotList] = await Promise.all([
      userApi.shopTypes(),
      userApi.hotBlogs(1),
    ])
    types.value = typeList
    blogs.value = hotList
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
})
</script>
