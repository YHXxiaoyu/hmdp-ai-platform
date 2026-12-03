<template>
  <div>
    <div style="display: flex; align-items: center; justify-content: space-between">
      <div class="page-title" style="margin-bottom: 0">
        站内信
        <el-badge v-if="unread" :value="unread" :max="99" style="margin-left: 8px" />
      </div>
      <el-button link type="primary" @click="markAll">全部已读</el-button>
    </div>

    <el-tabs v-model="tab" style="margin-top: 8px" @tab-change="load">
      <el-tab-pane label="全部" name="all" />
      <el-tab-pane label="订单" name="order" />
      <el-tab-pane label="预约" name="booking" />
      <el-tab-pane label="评价" name="reply" />
    </el-tabs>

    <div v-loading="loading">
      <div
        v-for="notice in notices"
        :key="notice.id"
        class="card"
        style="margin-bottom: 10px; cursor: pointer"
        @click="read(notice)"
      >
        <div class="order-head" style="margin-bottom: 6px">
          <strong>
            <span v-if="!notice.isRead" style="color: #ff6633; margin-right: 6px">●</span>
            {{ notice.title }}
          </strong>
          <span class="muted">{{ formatTime(notice.createTime) }}</span>
        </div>
        <div class="muted" style="line-height: 1.7">{{ notice.content }}</div>
      </div>
      <el-empty v-if="!notices.length && !loading" description="还没有站内信" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { formatTime } from '../utils'
import type { Notice } from '../types'

const notices = ref<Notice[]>([])
const loading = ref(false)
const tab = ref('all')
const unread = ref(0)

async function load() {
  loading.value = true
  try {
    const type = tab.value === 'all' ? undefined : tab.value
    const res = await userApi.notices(1, type)
    notices.value = res.list
    const count = await userApi.unread()
    unread.value = count.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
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
    await load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

onMounted(load)
</script>
