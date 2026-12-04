<template>
  <div class="shop-map">
    <div ref="container" class="shop-map-canvas"></div>
    <div v-if="error" class="map-error">
      <p>{{ error }}</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Shop } from '../types'

/**
 * 腾讯地图 GL JS 封装。
 *
 * 只做三件事：画底图、按坐标打点、点标记时把店铺抛给父组件。
 * 不在这里处理业务，父组件负责加载店铺和弹卡片。
 */

declare global {
  interface Window {
    TMap: any
  }
}

const props = defineProps<{
  /** 店铺列表，坐标用 shop.x / shop.y */
  shops: Shop[]
  /** 地图中心（浏览器定位结果是 WGS84） */
  center: { x: number; y: number }
  /** 定位成功才需要把 WGS84 转成 GCJ-02；杭州兜底坐标按 GCJ-02 处理 */
  located?: boolean
  /** 蓝色范围圈半径，单位米 */
  radius?: number
}>()

const emit = defineEmits<{ select: [shop: Shop] }>()

const container = ref<HTMLElement>()
const error = ref('')

let map: any = null
let markerLayer: any = null
let meLayer: any = null
let TMap: any = null

let loadPromise: Promise<any> | null = null

/** 只加载一次腾讯地图脚本；Key 从 .env.local 读取 */
function loadTMap(): Promise<any> {
  if (window.TMap) return Promise.resolve(window.TMap)
  if (loadPromise) return loadPromise

  const key = import.meta.env.VITE_TMAP_KEY
  if (!key) {
    return Promise.reject(new Error('缺少地图 Key：请在 .env.local 配置 VITE_TMAP_KEY'))
  }

  loadPromise = new Promise((resolve, reject) => {
    const script = document.createElement('script')
    script.src = `https://map.qq.com/api/gljs?v=1.exp&key=${key}`
    script.async = true
    script.onload = () => resolve(window.TMap)
    script.onerror = () => {
      loadPromise = null
      reject(new Error('腾讯地图脚本加载失败，请检查网络或 Key 授权域名'))
    }
    document.head.appendChild(script)
  })
  return loadPromise
}

/** WGS84 → GCJ-02：浏览器定位是 WGS84，腾讯地图底图是 GCJ-02 */
function wgs84ToGcj02(lng: number, lat: number) {
  const a = 6378245.0
  const ee = 0.00669342162296594323
  const pi = Math.PI

  const outOfChina = lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271
  if (outOfChina) return { lng, lat }

  const transformLat = (x: number, y: number) => {
    let ret = -100 + 2 * x + 3 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x))
    ret += ((20 * Math.sin(6 * x * pi) + 20 * Math.sin(2 * x * pi)) * 2) / 3
    ret += ((20 * Math.sin(y * pi) + 40 * Math.sin((y / 3) * pi)) * 2) / 3
    ret += ((160 * Math.sin((y / 12) * pi) + 320 * Math.sin((y * pi) / 30)) * 2) / 3
    return ret
  }
  const transformLng = (x: number, y: number) => {
    let ret = 300 + x + 2 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x))
    ret += ((20 * Math.sin(6 * x * pi) + 20 * Math.sin(2 * x * pi)) * 2) / 3
    ret += ((20 * Math.sin(x * pi) + 40 * Math.sin((x / 3) * pi)) * 2) / 3
    ret += ((150 * Math.sin((x / 12) * pi) + 300 * Math.sin((x / 30) * pi)) * 2) / 3
    return ret
  }

  let dLat = transformLat(lng - 105.0, lat - 35.0)
  let dLng = transformLng(lng - 105.0, lat - 35.0)
  const radLat = (lat / 180.0) * pi
  let magic = Math.sin(radLat)
  magic = 1 - ee * magic * magic
  const sqrtMagic = Math.sqrt(magic)
  dLat = (dLat * 180.0) / (((a * (1 - ee)) / (magic * sqrtMagic)) * pi)
  dLng = (dLng * 180.0) / ((a / sqrtMagic) * Math.cos(radLat) * pi)
  return { lng: lng + dLng, lat: lat + dLat }
}

/** 当前地图中心：定位过才转换 */
function centerLatLng() {
  const { x, y } = props.center
  const point = props.located ? wgs84ToGcj02(x, y) : { lng: x, lat: y }
  return { lng: point.lng, lat: point.lat }
}

/** 价格气泡图标：把金额直接画在 SVG 里，不依赖外部图片 */
function priceIcon(shop: Shop) {
  const text = shop.avgPrice ? `¥${shop.avgPrice}` : '店'
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="66" height="38" viewBox="0 0 66 38">
    <rect x="1" y="1" width="64" height="28" rx="8" fill="#FF6633" stroke="#ffffff" stroke-width="2"/>
    <text x="33" y="20" text-anchor="middle" font-family="Arial, sans-serif" font-size="13" font-weight="700" fill="#ffffff">${text}</text>
    <path d="M33 30 L27.5 38 L38.5 38 Z" fill="#FF6633"/>
  </svg>`
  return `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`
}

/** 我的位置：蓝点 + 白边 */
function meIcon() {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24">
    <circle cx="12" cy="12" r="10" fill="rgba(59,130,246,0.25)"/>
    <circle cx="12" cy="12" r="5" fill="#3B82F6" stroke="#ffffff" stroke-width="2.5"/>
  </svg>`
  return `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`
}

/** 重画店铺标记；样式按店铺 id 生成，方便以后做选中态 */
function renderMarkers() {
  if (!map || !TMap) return
  const styles: Record<string, any> = {}
  const geometries: any[] = []

  props.shops
    .filter((shop) => typeof shop.x === 'number' && typeof shop.y === 'number')
    .forEach((shop) => {
      const styleId = `s${shop.id}`
      styles[styleId] = new TMap.MarkerStyle({
        width: 66,
        height: 38,
        anchor: { x: 33, y: 38 },
        src: priceIcon(shop),
      })
      geometries.push({
        id: String(shop.id),
        styleId,
        position: new TMap.LatLng(shop.y, shop.x),
      })
    })

  if (!markerLayer) {
    markerLayer = new TMap.MultiMarker({ map, styles, geometries })
    markerLayer.on('click', (event: any) => {
      const id = String(event.geometry?.id || '')
      const shop = props.shops.find((item) => String(item.id) === id)
      if (shop) emit('select', shop)
    })
    if (import.meta.env.DEV) {
      ;(window as any).__shopMarkers = markerLayer
    }
  } else {
    markerLayer.setStyles(styles)
    markerLayer.setGeometries(geometries)
  }

  fitView()
}

/** 我的位置：一个蓝点 */
function renderMe() {
  if (!map || !TMap) return
  const point = centerLatLng()

  if (!meLayer) {
    meLayer = new TMap.MultiMarker({
      map,
      styles: {
        me: new TMap.MarkerStyle({
          width: 24,
          height: 24,
          anchor: { x: 12, y: 12 },
          src: meIcon(),
        }),
      },
      geometries: [{ id: 'me', styleId: 'me', position: new TMap.LatLng(point.lat, point.lng) }],
    })
  } else {
    meLayer.setGeometries([
      { id: 'me', styleId: 'me', position: new TMap.LatLng(point.lat, point.lng) },
    ])
  }

  // 范围圈在腾讯 GL 里会把整张底图染色，暂时不画，只保留蓝点
}

/** 让所有点都进视野；没有店铺就回到用户位置 */
function fitView() {
  if (!map || !TMap) return
  const points = props.shops.filter(
    (shop) => typeof shop.x === 'number' && typeof shop.y === 'number',
  )
  if (!points.length) {
    const center = centerLatLng()
    map.setCenter(new TMap.LatLng(center.lat, center.lng))
    map.setZoom(14)
    return
  }

  const center = centerLatLng()
  try {
    const bounds = new TMap.LatLngBounds()
    bounds.extend(new TMap.LatLng(center.lat, center.lng))
    points.forEach((shop) => bounds.extend(new TMap.LatLng(shop.y, shop.x)))
    map.fitBounds(bounds, { padding: 60 })
  } catch {
    // 个别版本 fitBounds 参数不兼容，退回固定缩放
    map.setCenter(new TMap.LatLng(center.lat, center.lng))
    map.setZoom(13)
  }
}

async function init() {
  try {
    TMap = await loadTMap()
  } catch (e) {
    error.value = (e as Error).message
    return
  }
  if (!container.value) return

  const center = centerLatLng()
  map = new TMap.Map(container.value, {
    center: new TMap.LatLng(center.lat, center.lng),
    zoom: 14,
    pitch: 0,
    viewMode: '2D',
  })

  // 开发环境把地图实例挂到 window，方便在浏览器控制台调试
  if (import.meta.env.DEV) {
    ;(window as any).__shopMap = map
  }

  renderMe()
  renderMarkers()
}

watch(
  () => props.shops,
  () => renderMarkers(),
)

watch(
  () => props.center,
  () => {
    renderMe()
    fitView()
  },
  { deep: true },
)

watch(
  () => props.located,
  () => {
    renderMe()
    fitView()
  },
)

onMounted(init)

onBeforeUnmount(() => {
  markerLayer?.destroy?.()
  meLayer?.destroy?.()
  map?.destroy?.()
  markerLayer = meLayer = map = null
})
</script>
