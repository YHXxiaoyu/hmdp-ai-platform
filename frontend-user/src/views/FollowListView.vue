<template>
  <div class="follow-page" v-loading="loading">
    <div class="edit-head">
      <button class="back-btn" @click="router.back()">
        <svg
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M15 18l-6-6 6-6" />
        </svg>
      </button>
      <h1>{{ isFollowers ? '粉丝' : '关注' }}</h1>
      <span style="width: 34px" />
    </div>

    <div class="people-list">
      <div v-for="user in users" :key="user.id" class="people-row">
        <img v-if="user.icon" class="people-avatar" :src="assetUrl(user.icon)" alt="" />
        <div v-else class="people-avatar avatar-ph">
          {{ displayName(user.nickName).slice(0, 1) }}
        </div>
        <div class="people-main">
          <strong>{{ displayName(user.nickName) }}</strong>
        </div>
      </div>

      <div v-if="!loading && !users.length" class="empty-state">
        <div class="emoji">👥</div>
        <p>{{ isFollowers ? '还没有粉丝，多写几篇探店笔记吧' : '还没有关注任何人' }}</p>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getUser } from '../session'
import { assetUrl } from '../utils'
import type { UserInfo } from '../types'

const route = useRoute()
const router = useRouter()

const users = ref<UserInfo[]>([])
const loading = ref(false)
const isFollowers = computed(() => route.params.type === 'followers')

function displayName(name?: string) {
  if (!name) return '拾味用户'
  return name.startsWith('user_') ? '拾味用户' : name
}

onMounted(async () => {
  const me = getUser()
  const userId = route.query.userId || me?.id
  if (!userId) {
    router.replace('/login')
    return
  }

  loading.value = true
  try {
    users.value = await userApi.followList(
      String(userId),
      isFollowers.value ? 'followers' : 'following',
    )
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
})
</script>
