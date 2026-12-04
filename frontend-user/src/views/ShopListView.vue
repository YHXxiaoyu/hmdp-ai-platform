<template>
  <div class="near-page">
    <!-- 顶部：搜索 + 定位提示 -->
    <div class="near-sticky">
      <div class="near-head">
        <h1>{{ pageTitle }}</h1>
        <div class="near-head-right">
          <span v-if="nearby || sort === 'distance'" class="locate-hint">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0z" />
              <circle cx="12" cy="10" r="3" />
            </svg>
            {{ located ? '已按当前位置排序' : locating ? '正在定位...' : '杭州中心' }}
          </span>
          <button v-if="nearby" class="map-toggle" @click="toggleMap">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.8"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M9 20l-5.4-2.7a1 1 0 0 1-.6-.9V4.6a1 1 0 0 1 1.4-.9L9 6l6-3 5.4 2.7a1 1 0 0 1 .6.9v12.8a1 1 0 0 1-1.4.9L15 18l-6 2z" />
              <path d="M9 6v14M15 4v14" />
            </svg>
            {{ mapMode ? '列表' : '地图' }}
          </button>
        </div>
      </div>

      <div class="search-pill" style="margin: 0 14px 10px">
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
          placeholder="搜店铺名称"
          @keyup.enter="doSearch"
        />
        <button v-if="searchMode" class="clear-search" @click="clearSearch">
          取消
        </button>
      </div>

      <!-- 类型筛选 -->
      <div v-if="!searchMode" class="type-chips-row">
        <span
          v-for="type in types"
          :key="type.id"
          class="type-pill"
          :class="{ on: typeId === type.id }"
          @click="selectType(type.id)"
        >
          {{ type.name }}
        </span>
      </div>

      <!-- 分类页排序：智能 / 距离 / 好评 / 人均 -->
      <div v-if="!nearby && !searchMode" class="sort-bar">
        <span
          v-for="item in sorts"
          :key="item.key"
          class="sort-item"
          :class="{ on: sort === item.key }"
          @click="selectSort(item.key)"
        >
          {{ item.name }}
        </span>
      </div>
    </div>

    <!-- 地图模式：一次拿一批带坐标的店铺，点标记弹底部卡片 -->
    <div v-if="mapMode" class="near-map-wrap">
      <ShopMap
        :shops="mapShops"
        :center="coords"
        :located="located"
        :radius="nearby ? 5000 : 50000"
        @select="onMapSelect"
      />
      <div v-if="mapLoading" class="map-loading">正在加载附近店铺…</div>
      <div v-else-if="!mapShops.length" class="map-empty">
        <p>你附近没有演示店铺</p>
        <button class="btn-brand" @click="backToHangzhou">定位到杭州</button>
      </div>
    </div>

    <div v-if="mapMode && selectedShop" class="map-shop-card" @click="openShop(selectedShop)">
      <img
        v-if="shopImage(selectedShop)"
        :src="shopImage(selectedShop)"
        alt=""
        @error="hideBroken"
      />
      <div v-else class="map-shop-ph">🏪</div>
      <div class="map-shop-body">
        <h3>{{ selectedShop.name }}</h3>
        <div class="map-shop-meta">
          <b>{{ scoreText(selectedShop.score) }}</b> 分 · 人均 ¥{{ selectedShop.avgPrice || '-' }}
          <span v-if="selectedShop.distance !== undefined">
            · {{ distanceText(selectedShop.distance) }}
          </span>
        </div>
        <p>{{ selectedShop.area || '' }} {{ selectedShop.address || '' }}</p>
      </div>
      <span class="map-shop-arrow">›</span>
    </div>

    <div v-show="!mapMode" v-loading="loading" class="near-list">
      <article
        v-for="shop in shops"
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
            <span v-if="shop.distance !== undefined" class="distance">
              {{ distanceText(shop.distance) }}
            </span>
          </div>
          <div class="near-rating">
            <b>{{ scoreText(shop.score) }}</b>
            <span class="stars">★★★★★</span>
            <span class="near-meta">人均 ¥{{ shop.avgPrice || '-' }}</span>
          </div>
          <div class="near-addr">{{ shop.area || '' }} {{ shop.address || '' }}</div>
          <div class="near-meta">
            已售 {{ shop.sold || 0 }} · 评价 {{ shop.comments || 0 }}
          </div>
        </div>
      </article>

      <div v-if="!loading && !shops.length" class="empty-state">
        <div class="emoji">🧭</div>
        <p>{{ emptyText }}</p>
        <button v-if="nearby" class="btn-brand" @click="showCity">
          查看全城
        </button>
        <button v-if="nearby && located" class="btn-ghost" @click="backToHangzhou">
          定位到杭州
        </button>
        <button v-else-if="searchMode" class="btn-brand" @click="clearSearch">
          返回列表
        </button>
      </div>

      <div ref="sentinel" class="load-sentinel">
        <span v-if="loadingMore">加载中...</span>
        <span v-else-if="!hasMore && shops.length">没有更多了</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ShopMap from '../components/ShopMap.vue'
import { userApi } from '../api/user'
import { firstImage } from '../utils'
import type { Shop, ShopType } from '../types'

const route = useRoute()
const router = useRouter()

/** 定位失败时退回杭州中心，保证演示环境也能用 */
const HANGZHOU = { x: 120.155, y: 30.274 }

const types = ref<ShopType[]>([])
const shops = ref<Shop[]>([])
const typeId = ref(1)
const typeName = ref('')
const keyword = ref('')
const searchMode = ref(false)
/** 附近模式：只有从底部「附近」进入才定位并按距离排序 */
const nearby = ref(true)

/** 分类页排序：智能排序 / 距离最近 / 好评优先 / 人均最低 */
const sort = ref<'default' | 'distance' | 'score' | 'price'>('default')
const sorts = [
  { key: 'default' as const, name: '智能排序' },
  { key: 'distance' as const, name: '距离最近' },
  { key: 'score' as const, name: '好评优先' },
  { key: 'price' as const, name: '人均最低' },
]
const loading = ref(false)
const loadingMore = ref(false)
/** 地图模式：和列表模式共用定位与类型，但数据走 nearby-map 一次取一批 */
const mapMode = ref(false)
const mapShops = ref<Shop[]>([])
const mapLoading = ref(false)
const selectedShop = ref<Shop | null>(null)
const hasMore = ref(true)
const page = ref(1)
const coords = ref({ ...HANGZHOU })
const located = ref(false)
const locating = ref(false)
const sentinel = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | null = null

const pageTitle = computed(() => {
  if (nearby.value) return '附近'
  return typeName.value || '店铺列表'
})

const emptyText = computed(() => {
  if (searchMode.value) return '没有找到相关店铺'
  if (nearby.value) return '附近 5 公里内暂时没有这类店铺'
  return '这个分类下还没有店铺'
})

function shopImage(shop: Shop) {
  return firstImage(shop.images)
}

function scoreText(score?: number) {
  return score ? (score / 10).toFixed(1) : '暂无'
}

/** 米转成好读的距离 */
function distanceText(meters: number) {
  if (meters >= 1000) return `${(meters / 1000).toFixed(1)} 公里`
  return `${Math.round(meters)} 米`
}

function hideBroken(event: Event) {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

function selectType(id: number) {
  if (typeId.value === id) return
  typeId.value = id
  const matched = types.value.find((item) => item.id === id)
  if (matched) typeName.value = matched.name
  if (mapMode.value) {
    loadMap()
  } else {
    load(true)
  }
}

/** 列表 / 地图切换 */
function toggleMap() {
  mapMode.value = !mapMode.value
  selectedShop.value = null
  if (mapMode.value) {
    loadMap()
  }
}

/** 地图数据：一次取一批，不分页 */
async function loadMap() {
  mapLoading.value = true
  try {
    mapShops.value = await userApi.nearbyMap(
      typeId.value,
      coords.value.x,
      coords.value.y,
      nearby.value ? 5000 : 50000,
    )
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    mapLoading.value = false
  }
}

function onMapSelect(shop: Shop) {
  selectedShop.value = shop
}

function openShop(shop: Shop) {
  router.push(`/shop/${shop.id}`)
}

/** 演示店铺都在杭州拱墅区；人在外地时一键回到种子数据区域 */
function backToHangzhou() {
  coords.value = { ...HANGZHOU }
  located.value = false
  locating.value = false
  selectedShop.value = null
  if (mapMode.value) {
    loadMap()
  } else {
    load(true)
  }
}

/** 附近没结果时，退回不带定位的全城列表 */
function showCity() {
  nearby.value = false
  selectedShop.value = null
  if (mapMode.value) {
    loadMap()
  } else {
    load(true)
  }
}

/** 切排序；选「距离最近」时先拿定位，拿不到就用杭州中心兜底 */
function selectSort(next: 'default' | 'distance' | 'score' | 'price') {
  if (sort.value === next) return
  sort.value = next
  if (next === 'distance' && !located.value) {
    locate()
  } else {
    load(true)
  }
}

function doSearch() {
  searchMode.value = true
  load(true)
}

function clearSearch() {
  keyword.value = ''
  searchMode.value = false
  nearby.value = true
  // 回到不带参数的附近页，由路由监听重新定位
  if (route.query.name) {
    router.replace('/shops')
  } else {
    load(true)
  }
}

/** 分页加载：5 条一页，滚到底继续拉 */
async function load(reset: boolean) {
  if (!reset && (loading.value || !hasMore.value || loadingMore.value)) return

  if (reset) {
    loading.value = true
    page.value = 1
    hasMore.value = true
    shops.value = []
  } else {
    loadingMore.value = true
  }

  const current = page.value
  try {
    const useGeo = nearby.value || sort.value === 'distance'
    const list = searchMode.value
      ? await userApi.shopsByName(keyword.value, current)
      : await userApi.shopsByType(
          typeId.value,
          current,
          useGeo ? coords.value.x : undefined,
          useGeo ? coords.value.y : undefined,
          sort.value,
          useGeo ? (nearby.value ? 5000 : 50000) : undefined,
        )
    shops.value = reset ? list : [...shops.value, ...list]
    page.value = current + 1
    hasMore.value = list.length >= 5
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

/** 浏览器定位，3 秒拿不到就用杭州中心 */
function locate() {
  if (!navigator.geolocation) {
    load(true)
    return
  }
  locating.value = true
  navigator.geolocation.getCurrentPosition(
    (position) => {
      coords.value = {
        x: position.coords.longitude,
        y: position.coords.latitude,
      }
      located.value = true
      locating.value = false
      if (mapMode.value) {
        loadMap()
      } else {
        load(true)
      }
    },
    () => {
      locating.value = false
      if (mapMode.value) {
        loadMap()
      } else {
        load(true)
      }
    },
    { timeout: 3000, maximumAge: 60000 },
  )
}

watch(
  () => route.query,
  (query) => {
    const nextType = Number(query.typeId || 1)
    keyword.value = String(query.name || '')
    searchMode.value = !!query.name
    // 带 typeId / name 的是分类或搜索，不带才是「附近」
    nearby.value = !query.typeId && !query.name
    typeName.value = String(query.typeName || '')
    if (nextType !== typeId.value) {
      typeId.value = nextType
    }
    if (nearby.value) {
      locate()
    } else if (mapMode.value) {
      loadMap()
    } else {
      load(true)
    }
  },
)

onMounted(async () => {
  observer = new IntersectionObserver(
    (entries) => {
      if (entries[0]?.isIntersecting) load(false)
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

  typeId.value = Number(route.query.typeId || 1)
  typeName.value = String(route.query.typeName || '')
  keyword.value = String(route.query.name || '')
  searchMode.value = !!route.query.name
  nearby.value = !route.query.typeId && !route.query.name

  // 分类/搜索直接查列表；只有「附近」才定位
  if (nearby.value) {
    locate()
  } else {
    load(true)
  }
})

onUnmounted(() => {
  observer?.disconnect()
  window.removeEventListener('scroll', onScroll)
})
</script>
