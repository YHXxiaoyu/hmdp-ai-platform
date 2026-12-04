<template>
  <div class="search-page">
    <!-- 顶部搜索栏 -->
    <div class="search-sticky">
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

      <div class="search-input">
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
          placeholder="试试：附近适合请客的火锅"
          @keyup.enter="submit"
        />
      </div>

      <button class="search-submit" @click="submit">AI 搜索</button>
    </div>

    <!-- 加载 -->
    <div v-if="loading" class="search-loading">
      <div class="ai-orb">✦</div>
      <p>AI 正在理解你的需求…</p>
    </div>

    <!-- 结果 -->
    <template v-else-if="result">
      <div class="ai-intent">
        <div class="ai-intent-head">
          <span class="ai-intent-badge">AI</span>
          <strong>我理解你在找</strong>
        </div>
        <p>{{ result.explain || '按你的需求筛选了这些店' }}</p>
        <div v-if="chips.length" class="intent-chips">
          <span v-for="chip in chips" :key="chip" class="intent-chip">{{ chip }}</span>
        </div>
      </div>

      <div class="search-result">
        <h2>
          找到 {{ result.shops.length }} 家店
          <span v-if="result.degraded" class="muted">（AI 降级为关键词搜索）</span>
          <span v-else-if="result.relaxed" class="muted">（已放宽关键词）</span>
        </h2>

        <article
          v-for="shop in result.shops"
          :key="shop.id"
          class="near-card"
          @click="router.push(`/shop/${shop.id}`)"
        >
          <img
            v-if="shopImage(shop)"
            :src="shopImage(shop)"
            alt=""
            @error="hideBroken"
          />
          <div v-else class="near-photo ph">🏪</div>

          <div class="near-body">
            <div class="near-title">
              <h3>{{ shop.name }}</h3>
            </div>
            <div class="near-rating">
              <b>{{ scoreText(shop.score) }}</b>
              <span class="stars">★★★★★</span>
              <span class="near-meta">人均 ¥{{ shop.avgPrice || '-' }}</span>
            </div>
            <div class="near-addr">{{ shop.area || '' }} {{ shop.address || '' }}</div>
            <div class="near-meta">已售 {{ shop.sold || 0 }} · 评价 {{ shop.comments || 0 }}</div>
          </div>
        </article>

        <div v-if="!result.shops.length" class="empty-state">
          <div class="emoji">🔍</div>
          <p>没有找到合适的店，换个说法试试</p>
        </div>
      </div>
    </template>

    <!-- 初始空状态 -->
    <div v-else class="empty-state" style="padding-top: 56px">
      <div class="emoji">✨</div>
      <p>直接用一句话描述你想找的店</p>
      <div class="suggestion-chips">
        <button v-for="item in suggestions" :key="item" @click="useSuggestion(item)">
          {{ item }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { firstImage } from '../utils'
import type { AiSearchResult, Shop } from '../types'

const route = useRoute()
const router = useRouter()

const keyword = ref(String(route.query.q || ''))
const loading = ref(false)
const result = ref<AiSearchResult | null>(null)

const suggestions = [
  '附近适合请客的火锅',
  '人均 50 以内的茶餐厅',
  '评分 4.5 以上的烤肉',
  '适合带娃的亲子餐厅',
]

const chips = computed(() => {
  const filters = result.value?.filters
  if (!filters) return []
  const list: string[] = []
  if (filters.typeName) list.push(filters.typeName)
  if (filters.keyword) list.push(`关键词：${filters.keyword}`)
  if (filters.maxAvgPrice != null) list.push(`人均 ≤ ¥${filters.maxAvgPrice}`)
  if (filters.minScore != null) list.push(`评分 ≥ ${filters.minScore}`)
  return list
})

function shopImage(shop: Shop) {
  return firstImage(shop.images)
}

function scoreText(score?: number) {
  return score ? (score / 10).toFixed(1) : '暂无'
}

function hideBroken(event: Event) {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

async function search() {
  const q = keyword.value.trim()
  if (!q) return
  loading.value = true
  result.value = null
  try {
    result.value = await userApi.aiSearch(q)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function submit() {
  const q = keyword.value.trim()
  if (!q) {
    ElMessage.warning('先说说你想找什么')
    return
  }
  if (q === String(route.query.q || '')) {
    search()
    return
  }
  router.replace({ path: '/search', query: { q } })
}

function useSuggestion(text: string) {
  keyword.value = text
  submit()
}

watch(
  () => route.query.q,
  (q) => {
    if (typeof q === 'string' && q) {
      keyword.value = q
      search()
    }
  },
)

onMounted(() => {
  if (keyword.value) search()
})
</script>
