<template>
  <div>
    <div class="page-title">{{ title }}</div>

    <div class="card" style="margin-bottom: 16px">
      <div style="display: flex; gap: 8px">
        <el-input v-model="keyword" placeholder="搜店铺名称" @keyup.enter="search" />
        <el-button type="primary" @click="search">搜索</el-button>
      </div>
    </div>

    <div v-loading="loading">
      <div
        v-for="shop in shops"
        :key="shop.id"
        class="card shop-card"
        @click="router.push(`/shop/${shop.id}`)"
      >
        <img v-if="shopImage(shop)" :src="shopImage(shop)" alt="" />
        <div style="flex: 1; min-width: 0">
          <h3>{{ shop.name }}</h3>
          <div class="muted">
            评分 {{ shop.score ? (shop.score / 10).toFixed(1) : '-' }} ·
            人均 ￥{{ shop.avgPrice || '-' }}
          </div>
          <div class="muted" style="margin-top: 4px">{{ shop.address }}</div>
          <div class="muted" style="margin-top: 4px">
            营业时间：{{ shop.openHours || '-' }}
          </div>
        </div>
      </div>
      <el-empty v-if="!shops.length && !loading" description="没有找到店铺" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { firstImage } from '../utils'
import type { Shop } from '../types'

const route = useRoute()
const router = useRouter()
const shops = ref<Shop[]>([])
const loading = ref(false)
const keyword = ref(String(route.query.name || ''))
const typeName = ref(String(route.query.typeName || ''))

const title = computed(() => {
  if (route.query.name) return `搜索：${route.query.name}`
  if (route.query.typeId) return typeName.value || '店铺列表'
  return '全部店铺'
})

function shopImage(shop: Shop) {
  return firstImage(shop.images)
}

async function load() {
  loading.value = true
  try {
    const query = route.query
    if (query.typeId) {
      shops.value = await userApi.shopsByType(String(query.typeId), 1)
    } else {
      shops.value = await userApi.shopsByName(String(query.name || ''), 1)
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function search() {
  router.push({ path: '/shops', query: { name: keyword.value || undefined } })
}

watch(
  () => route.query,
  () => {
    keyword.value = String(route.query.name || '')
    typeName.value = String(route.query.typeName || '')
    load()
  },
)

onMounted(load)
</script>
