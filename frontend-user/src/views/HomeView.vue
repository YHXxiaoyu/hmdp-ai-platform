<template>
  <div class="home">
    <!-- 顶部：城市 + 搜索 + AI 入口 + 消息，整块吸顶 -->
    <div class="home-sticky">
      <div class="home-header">
        <div class="header-row">
          <div class="city" @click="router.push('/city')">
            杭州
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
            >
              <path d="m6 9 6 6 6-6" />
            </svg>
          </div>

          <div class="search-pill">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
            >
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.5-3.5" />
            </svg>
            <input
              v-model="keyword"
              placeholder="搜商家、菜品、评价"
              @keyup.enter="search"
            />
            <button class="ai-chip" @click="router.push('/ai')">AI 问</button>
          </div>

          <button class="bell-btn" @click="router.push('/notices')">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
            >
              <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
              <path d="M13.7 21a2 2 0 0 1-3.4 0" />
            </svg>
            <i v-if="unread > 0" class="dot" />
          </button>
        </div>
      </div>

      <!-- 频道：关注 / 推荐 + 各店铺类型 -->
      <div class="channel-tabs">
        <span
          class="channel-tab"
          :class="{ active: channel === 'follow' }"
          @click="switchChannel('follow')"
        >
          关注
        </span>
        <span
          class="channel-tab"
          :class="{ active: channel === 'recommend' }"
          @click="switchChannel('recommend')"
        >
          推荐
        </span>
        <span
          v-for="type in types"
          :key="type.id"
          class="channel-tab"
          @click="goType(type)"
        >
          {{ type.name }}
        </span>
      </div>
    </div>

    <!-- 金刚区：两行五列 -->
    <div class="quick-grid">
      <div
        v-for="type in types"
        :key="type.id"
        class="quick-item"
        @click="goType(type)"
      >
        <span class="ico">
          <img v-if="type.icon" :src="assetUrl(type.icon)" alt="" />
          <span v-else class="emoji">🏷️</span>
        </span>
        <span>{{ type.name }}</span>
      </div>
    </div>

    <!-- AI 推荐入口：不抢视觉，但一直可见 -->
    <div class="ai-banner" @click="router.push('/ai')">
      <span class="spark">✦</span>
      <div class="txt">
        <h4>不知道吃什么？让 AI 帮你挑</h4>
        <p>说一句「附近适合请客的火锅」，直接给你推荐</p>
      </div>
      <button class="go">问问 AI</button>
    </div>

    <!-- 瀑布流：热门探店 / 关注动态 -->
    <section class="feed">
      <div class="feed-head">
        <h2>{{ channel === 'follow' ? '关注动态' : '热门探店' }}</h2>
        <router-link v-if="logged" to="/blog/edit" class="action">
          + 写笔记
        </router-link>
      </div>

      <div v-if="loading" class="masonry">
        <div v-for="i in 6" :key="i" class="skel-card">
          <div class="skel-cover" :style="{ height: i % 3 === 0 ? '150px' : '200px' }" />
          <div class="skel-body">
            <div class="skel-line" />
            <div class="skel-line short" />
          </div>
        </div>
      </div>

      <div v-else class="masonry">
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
              <span class="note-author">
                <span class="avatar-dot">{{ initial(blog.name) }}</span>
                <span>{{ displayName(blog.name) }}</span>
              </span>
              <span class="like-count">
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <path
                    d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.6l-1-1a5.5 5.5 0 0 0-7.8 7.8l1 1L12 21l7.8-7.6 1-1a5.5 5.5 0 0 0 0-7.8z"
                  />
                </svg>
                {{ blog.liked || 0 }}
              </span>
            </div>
          </div>
        </article>
      </div>

      <div v-if="!loading && !blogs.length" class="empty-state">
        <div class="emoji">{{ channel === 'follow' ? '👀' : '🍜' }}</div>
        <p v-if="channel === 'follow'">
          {{ logged ? '关注几个探店达人，这里会出现他们的新笔记' : '登录后查看关注动态' }}
        </p>
        <p v-else>还没有探店笔记</p>
        <button
          v-if="channel === 'follow'"
          class="btn-brand"
          @click="switchChannel('recommend')"
        >
          去发现好店
        </button>
        <router-link v-else-if="logged" to="/blog/edit" class="btn-brand">
          去写第一篇
        </router-link>
      </div>

      <!-- 滚到底自动加载下一页 -->
      <div ref="sentinel" class="load-sentinel">
        <span v-if="loadingMore">加载中...</span>
        <span v-else-if="!hasMore && blogs.length">没有更多了</span>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getToken } from '../session'
import { assetUrl, firstImage } from '../utils'
import type { Blog, ShopType } from '../types'

type Channel = 'recommend' | 'follow'

const router = useRouter()

const types = ref<ShopType[]>([])
const blogs = ref<Blog[]>([])
const keyword = ref('')
const unread = ref(0)
const logged = !!getToken()

const channel = ref<Channel>('recommend')
const loading = ref(false)
const loadingMore = ref(false)
const hasMore = ref(true)
const page = ref(1)
/** 关注流游标：lastId + offset */
const cursor = ref({ lastId: Date.now(), offset: 0 })
const sentinel = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | null = null

function blogImage(blog: Blog) {
  return firstImage(blog.images) || assetUrl(blog.icon)
}

/** 演示数据里昵称是 user_xxx，统一换成产品化的占位名 */
function displayName(name?: string) {
  if (!name) return '拾味用户'
  return name.startsWith('user_') ? '拾味用户' : name
}

/** 头像占位只取昵称第一个字 */
function initial(name?: string) {
  return displayName(name).slice(0, 1)
}

/** 图片加载失败时隐藏，露出底下的渐变占位 */
function hideBroken(event: Event) {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

function search() {
  const q = keyword.value.trim()
  if (!q) return
  router.push({ path: '/search', query: { q } })
}

function goType(type: ShopType) {
  router.push({ path: '/shops', query: { typeId: type.id, typeName: type.name } })
}

/** 热门笔记分页：每页 10 条 */
async function loadRecommend(reset: boolean) {
  if (!reset && (loading.value || !hasMore.value || loadingMore.value)) return

  if (reset) {
    loading.value = true
    page.value = 1
    hasMore.value = true
  } else {
    loadingMore.value = true
  }

  const nextPage = page.value
  try {
    const list = await userApi.hotBlogs(nextPage)
    blogs.value = reset ? list : [...blogs.value, ...list]
    page.value = nextPage + 1
    hasMore.value = list.length >= 10
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

/** 关注动态：游标分页，minTime + offset */
async function loadFollow(reset: boolean) {
  if (!logged) return
  if (!reset && (loading.value || !hasMore.value || loadingMore.value)) return

  if (reset) {
    loading.value = true
    cursor.value = { lastId: Date.now(), offset: 0 }
    hasMore.value = true
  } else {
    loadingMore.value = true
  }

  try {
    const res = await userApi.followFeed(cursor.value.lastId, cursor.value.offset)
    const list = res.list || []
    blogs.value = reset ? list : [...blogs.value, ...list]
    cursor.value = { lastId: res.minTime, offset: res.offset }
    hasMore.value = list.length > 0
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

function loadFeed(reset: boolean) {
  if (channel.value === 'follow') {
    return loadFollow(reset)
  }
  return loadRecommend(reset)
}

/** 滚动兜底：部分环境 IntersectionObserver 不回调，这里再判一次位置 */
function onScroll() {
  const el = sentinel.value
  if (!el) return
  if (el.getBoundingClientRect().top <= window.innerHeight + 200) {
    loadFeed(false)
  }
}

function switchChannel(next: Channel) {
  if (next === 'follow' && !logged) {
    router.push({ path: '/login', query: { redirect: '/' } })
    return
  }
  if (channel.value === next) return
  channel.value = next
  blogs.value = []
  loadFeed(true)
}

onMounted(async () => {
  observer = new IntersectionObserver(
    (entries) => {
      if (entries[0]?.isIntersecting) loadFeed(false)
    },
    { rootMargin: '300px' },
  )
  if (sentinel.value) observer.observe(sentinel.value)
  window.addEventListener('scroll', onScroll, { passive: true })

  try {
    types.value = await userApi.shopTypes()
  } catch (e) {
    ElMessage.error((e as Error).message)
  }

  await loadRecommend(true)

  if (logged) {
    try {
      const res = await userApi.unread()
      unread.value = res.total
    } catch {
      // 首页不因消息接口失败而报错
    }
  }
})

onUnmounted(() => {
  observer?.disconnect()
  window.removeEventListener('scroll', onScroll)
})
</script>
