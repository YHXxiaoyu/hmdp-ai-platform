<template>
  <div v-loading="loading">
    <el-button link type="primary" @click="router.back()">← 返回</el-button>

    <template v-if="blog">
      <div class="card" style="margin-top: 12px">
        <h1 style="margin: 0 0 8px; font-size: 22px">{{ blog.title }}</h1>
        <div class="muted">
          {{ blog.name || '匿名用户' }} · {{ formatTime(blog.createTime) }}
        </div>

        <div v-if="images.length" class="blog-images">
          <el-image
            v-for="(image, index) in images"
            :key="index"
            :src="image"
            :preview-src-list="images"
            :initial-index="index"
            fit="cover"
          />
        </div>

        <p style="white-space: pre-wrap; line-height: 1.9">{{ plainContent(blog.content) }}</p>

        <div style="display: flex; gap: 10px; margin-top: 12px">
          <el-button :type="blog.isLike ? 'danger' : 'default'" @click="like">
            👍 {{ blog.liked || 0 }}
          </el-button>
          <el-button :loading="summaryLoading" @click="aiSummary">AI 摘要</el-button>
        </div>

        <div v-if="summary" class="analysis-box">
          <strong>AI 摘要</strong>
          <p style="margin: 8px 0 0; line-height: 1.8">{{ summary }}</p>
        </div>
      </div>

      <h3 class="section-title">评价（{{ comments.length }}）</h3>
      <div class="card">
        <div style="display: flex; gap: 8px; margin-bottom: 16px">
          <el-input
            v-model="commentText"
            placeholder="说点什么..."
            maxlength="200"
            @keyup.enter="addComment"
          />
          <el-button type="primary" :loading="commentLoading" @click="addComment">
            发布
          </el-button>
        </div>

        <div v-for="comment in comments" :key="comment.id" style="padding: 10px 0; border-bottom: 1px solid #f0f0f0">
          <div style="display: flex; justify-content: space-between">
            <strong style="font-size: 14px">{{ comment.name || '用户' }}</strong>
            <span class="muted">{{ formatTime(comment.createTime) }}</span>
          </div>
          <div style="margin-top: 4px; line-height: 1.7">{{ comment.content }}</div>
          <div
            v-if="comment.reply"
            style="margin-top: 6px; background: #fff7f2; border-radius: 8px; padding: 8px 10px"
          >
            <span class="muted">商家回复：</span>{{ comment.reply.content }}
          </div>
        </div>
        <el-empty v-if="!comments.length" description="还没有评价" :image-size="60" />
      </div>
    </template>

    <el-empty v-else-if="!loading" description="笔记不存在" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getToken } from '../session'
import { assetUrl, formatTime, plainContent } from '../utils'
import type { Blog, Comment } from '../types'

const route = useRoute()
const router = useRouter()
const blog = ref<Blog | null>(null)
const comments = ref<Comment[]>([])
const loading = ref(false)
const summaryLoading = ref(false)
const summary = ref('')
const commentText = ref('')
const commentLoading = ref(false)

const images = computed(() =>
  (blog.value?.images || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
    .map(assetUrl),
)

async function load() {
  loading.value = true
  try {
    const id = String(route.params.id)
    blog.value = await userApi.blog(id)
    comments.value = await userApi.comments(id)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function like() {
  if (!getToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (!blog.value) return
  try {
    await userApi.likeBlog(blog.value.id)
    await load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function aiSummary() {
  if (!blog.value) return
  summaryLoading.value = true
  try {
    const result = await userApi.aiSummary(blog.value.id)
    const content = result.content as { summary?: string } | undefined
    summary.value = content?.summary || result.text || 'AI 暂时无法生成摘要'
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    summaryLoading.value = false
  }
}

async function addComment() {
  if (!getToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (!commentText.value.trim()) {
    ElMessage.warning('请输入评价内容')
    return
  }
  commentLoading.value = true
  try {
    await userApi.addComment(String(route.params.id), commentText.value.trim())
    commentText.value = ''
    comments.value = await userApi.comments(String(route.params.id))
    ElMessage.success('评价成功')
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    commentLoading.value = false
  }
}

onMounted(load)
</script>
