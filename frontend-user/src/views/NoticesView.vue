<template>
  <div class="msg-page">
    <div class="msg-head">
      <h1>
        消息
        <span v-if="unread" class="unread-count">{{ unread }}</span>
      </h1>
      <button class="link-btn" :disabled="!unread" @click="markAll">全部已读</button>
    </div>

    <!-- 消息分类：互动 / 交易 / 系统 -->
    <div class="msg-tabs">
      <span
        v-for="item in tabs"
        :key="item.key"
        class="msg-tab"
        :class="{ on: tab === item.key }"
        @click="switchTab(item.key)"
      >
        {{ item.name }}
      </span>
    </div>

    <div class="msg-list">
      <article
        v-for="notice in notices"
        :key="notice.id"
        class="notice-item"
        @click="read(notice)"
      >
        <span class="notice-icon" :class="iconClass(notice.type)">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path :d="iconPath(notice.type)" />
          </svg>
        </span>

        <div class="notice-body">
          <div class="notice-title">
            <span>
              <i v-if="!notice.isRead" class="unread-dot" />
              {{ notice.title }}
            </span>
            <span class="notice-time">{{ shortTime(notice.createTime) }}</span>
          </div>
          <p class="notice-content">{{ notice.content }}</p>
        </div>
      </article>

      <div v-if="!loading && !notices.length" class="empty-state">
        <div class="emoji">📭</div>
        <p>{{ tab === 'all' ? '暂时没有消息' : '这个分类下还没有消息' }}</p>
      </div>

      <div ref="sentinel" class="load-sentinel">
        <span v-if="loadingMore">加载中...</span>
        <span v-else-if="!hasMore && notices.length">没有更多了</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { formatTime } from '../utils'
import type { Notice } from '../types'

type TabKey = 'all' | 'interaction' | 'trade' | 'system'

const tabs: Array<{ key: TabKey; name: string }> = [
  { key: 'all', name: '全部' },
  { key: 'interaction', name: '互动' },
  { key: 'trade', name: '订单' },
  { key: 'system', name: '通知' },
]

const tab = ref<TabKey>('all')
const notices = ref<Notice[]>([])
const unread = ref(0)
const loading = ref(false)
const loadingMore = ref(false)
const hasMore = ref(true)
const page = ref(1)
const sentinel = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | null = null

/** 分类和后端 type 的映射：交易同时包含订单与预约 */
function typeParam(): string | undefined {
  if (tab.value === 'interaction') return 'reply'
  if (tab.value === 'trade') return 'order,booking'
  if (tab.value === 'system') return 'system'
  return undefined
}

function shortTime(value?: string) {
  const full = formatTime(value)
  return full === '-' ? '' : full.slice(5, 16)
}

function iconPath(type: string) {
  if (type === 'system') {
    return 'M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0'
  }
  if (type === 'order' || type === 'booking') {
    return 'M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4zM3 6h18M16 10a4 4 0 0 1-8 0'
  }
  return 'M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z'
}

function iconClass(type: string) {
  if (type === 'system') return 'sys'
  if (type === 'order' || type === 'booking') return 'trade'
  return 'reply'
}

async function load(reset: boolean) {
  if (!reset && (loading.value || !hasMore.value || loadingMore.value)) return

  if (reset) {
    loading.value = true
    page.value = 1
    hasMore.value = true
    notices.value = []
  } else {
    loadingMore.value = true
  }

  const current = page.value
  try {
    const res = await userApi.notices(current, typeParam())
    notices.value = reset ? res.list : [...notices.value, ...res.list]
    page.value = current + 1
    hasMore.value = notices.value.length < (res.total || 0)

    const count = await userApi.unread()
    unread.value = count.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

/** 滚动兜底：部分环境 IntersectionObserver 不回调，这里再判一次位置 */
function onScroll() {
  const el = sentinel.value
  if (!el) return
  if (el.getBoundingClientRect().top <= window.innerHeight + 200) {
    load(false)
  }
}

function switchTab(next: TabKey) {
  if (tab.value === next) return
  tab.value = next
  load(true)
}

async function read(notice: Notice) {
  if (notice.isRead) return
  try {
    await userApi.markRead(notice.id)
    notice.isRead = true
    unread.value = Math.max(0, unread.value - 1)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function markAll() {
  try {
    await userApi.markAllRead()
    ElMessage.success('已全部标记为已读')
    await load(true)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

onMounted(() => {
  observer = new IntersectionObserver(
    (entries) => {
      if (entries[0]?.isIntersecting) load(false)
    },
    { rootMargin: '300px' },
  )
  if (sentinel.value) observer.observe(sentinel.value)
  window.addEventListener('scroll', onScroll, { passive: true })

  load(true)
})

onUnmounted(() => {
  observer?.disconnect()
  window.removeEventListener('scroll', onScroll)
})
</script>
