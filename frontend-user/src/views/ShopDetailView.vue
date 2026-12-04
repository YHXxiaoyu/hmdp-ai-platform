<template>
  <div v-loading="loading" class="shop-page">
    <template v-if="shop">
      <!-- 头图轮播：左右滑，右下角计数 + 圆点 -->
      <div ref="galleryEl" class="gallery" @scroll.passive="onScroll">
        <img
          v-for="(img, index) in images"
          :key="index"
          :src="img"
          alt=""
          @error="hideBroken"
        />
        <div v-if="!images.length" class="gallery-ph">商家暂未上传图片</div>

        <button class="round-btn back" @click="router.back()">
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
        <button class="round-btn fav" :class="{ on: fav }" @click="toggleFav">
          <svg
            viewBox="0 0 24 24"
            :fill="fav ? 'currentColor' : 'none'"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path
              d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.6l-1-1a5.5 5.5 0 0 0-7.8 7.8l1 1L12 21l7.8-7.6 1-1a5.5 5.5 0 0 0 0-7.8z"
            />
          </svg>
        </button>

        <span v-if="images.length > 1" class="gallery-count">
          {{ current + 1 }}/{{ images.length }}
        </span>
        <div v-if="images.length > 1" class="gallery-dots">
          <i
            v-for="(_, index) in images"
            :key="index"
            :class="{ on: index === current }"
          />
        </div>
      </div>

      <!-- 店铺信息 -->
      <section class="shop-block">
        <div class="shop-title-row">
          <h1>{{ shop.name }}</h1>
          <div class="score-badge">
            <b>{{ scoreText }}</b><span> 分</span>
          </div>
        </div>

        <div class="shop-sub">
          <span>人均 <b>¥{{ shop.avgPrice || '-' }}</b></span>
          <span>已售 <b>{{ shop.sold || 0 }}</b></span>
          <span>评价 <b>{{ shop.comments || 0 }}</b></span>
        </div>

        <div class="shop-line">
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
          {{ shop.address || '地址待完善' }}
        </div>
        <div class="shop-line">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <circle cx="12" cy="12" r="9" />
            <path d="M12 7v5l3 2" />
          </svg>
          营业时间：{{ shop.openHours || '待完善' }}
        </div>
      </section>

      <!-- 代金券 -->
      <section ref="voucherSection" class="shop-block">
        <div class="block-head">
          <h2>代金券</h2>
          <span class="muted">{{ vouchers.length }} 张可抢</span>
        </div>

        <div v-for="voucher in vouchers" :key="voucher.id" class="coupon">
          <div class="coupon-left">
            <div class="coupon-price">
              <i>¥</i>{{ yuan(voucher.payValue) }}
            </div>
            <div class="coupon-label">
              {{ voucher.type === 1 ? '限时秒杀' : '代金券' }}
            </div>
          </div>

          <div class="coupon-mid">
            <h3>{{ voucher.title }}</h3>
            <p>{{ voucher.subTitle || voucher.rules || '到店可用' }}</p>
            <p v-if="voucher.type === 1">
              剩余 {{ voucher.stock ?? 0 }} 张 ·
              {{ dateOnly(voucher.beginTime) }} 开抢
            </p>
            <p v-else>抵用 ¥{{ yuan(voucher.actualValue) }}</p>
          </div>

          <div class="coupon-right">
            <button
              v-if="voucher.type === 1"
              class="buy-btn"
              :disabled="!canSeckill(voucher) || buyingId === voucher.id"
              @click="buy(voucher)"
            >
              {{ buyingId === voucher.id ? '抢购中' : seckillLabel(voucher) }}
            </button>
            <button v-else class="buy-btn" disabled>到店购</button>
          </div>
        </div>

        <div
          v-if="!vouchers.length"
          class="empty-state"
          style="padding: 16px 0 8px"
        >
          <p>这家店还没有上架代金券</p>
        </div>
      </section>

      <!-- 底部固定操作栏 -->
      <div class="bottom-bar">
        <button class="bar-item" :class="{ on: fav }" @click="toggleFav">
          <svg
            viewBox="0 0 24 24"
            :fill="fav ? 'currentColor' : 'none'"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path
              d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.6l-1-1a5.5 5.5 0 0 0-7.8 7.8l1 1L12 21l7.8-7.6 1-1a5.5 5.5 0 0 0 0-7.8z"
            />
          </svg>
          收藏
        </button>
        <button class="bar-item" @click="openBooking">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <rect x="3" y="5" width="18" height="16" rx="2" />
            <path d="M16 3v4M8 3v4M3 11h18M8 16h3M13 16h3" />
          </svg>
          预约
        </button>
        <button class="bar-item ai" @click="goAi">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1" />
            <circle cx="12" cy="12" r="3.2" />
          </svg>
          AI 问
        </button>
        <button class="bar-cta" @click="scrollToVoucher">抢代金券</button>
      </div>

      <!-- 预约到店弹层 -->
      <div v-if="bookingOpen" class="booking-mask" @click.self="bookingOpen = false">
        <div class="booking-sheet">
          <div class="booking-head">
            <h3>预约到店</h3>
            <button class="booking-close" @click="bookingOpen = false">×</button>
          </div>
          <p class="booking-shop">{{ shop?.name }}</p>

          <label class="booking-field">
            <span>日期</span>
            <input v-model="form.bookingDate" type="date" :min="today" />
          </label>

          <div class="booking-field">
            <span>时段</span>
            <div class="slot-grid">
              <button
                v-for="slot in timeSlots"
                :key="slot"
                :class="{ on: form.timeSlot === slot }"
                @click="form.timeSlot = slot"
              >
                {{ slot }}
              </button>
            </div>
          </div>

          <div class="booking-field">
            <span>人数</span>
            <div class="people-stepper">
              <button @click="form.people = Math.max(1, form.people - 1)">−</button>
              <b>{{ form.people }} 人</b>
              <button @click="form.people = Math.min(20, form.people + 1)">＋</button>
            </div>
          </div>

          <label class="booking-field">
            <span>联系人</span>
            <input v-model="form.contactName" maxlength="32" placeholder="怎么称呼" />
          </label>
          <label class="booking-field">
            <span>手机号</span>
            <input
              v-model="form.contactPhone"
              maxlength="11"
              inputmode="numeric"
              placeholder="方便店家联系你"
            />
          </label>
          <label class="booking-field">
            <span>备注</span>
            <input v-model="form.remark" maxlength="255" placeholder="包间、忌口等（选填）" />
          </label>

          <button class="booking-submit" :disabled="submittingBooking" @click="submitBooking">
            {{ submittingBooking ? '提交中…' : '提交预约' }}
          </button>
          <p class="booking-tip">提交后等待商家确认，可在「我的预约」查看</p>
        </div>
      </div>
    </template>

    <div v-else-if="!loading" class="empty-state" style="padding-top: 90px">
      <div class="emoji">🏪</div>
      <p>店铺不存在或已停业</p>
      <button class="btn-brand" @click="router.push('/shops')">去逛逛</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getToken, getUser } from '../session'
import { assetUrl } from '../utils'
import type { Shop, Voucher } from '../types'

const route = useRoute()
const router = useRouter()

const shop = ref<Shop | null>(null)
const vouchers = ref<Voucher[]>([])
const loading = ref(false)
const buyingId = ref<number | null>(null)

const galleryEl = ref<HTMLElement | null>(null)
const voucherSection = ref<HTMLElement | null>(null)
const current = ref(0)
const fav = ref(false)

/** 预约弹层 */
const bookingOpen = ref(false)
const submittingBooking = ref(false)
const today = new Date().toISOString().slice(0, 10)
const timeSlots = [
  '11:00', '11:30', '12:00', '12:30',
  '17:30', '18:00', '18:30', '19:00', '19:30', '20:00',
]
const form = ref({
  bookingDate: today,
  timeSlot: '18:00',
  people: 2,
  contactName: '',
  contactPhone: '',
  remark: '',
})

function openBooking() {
  if (!getToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (shop.value?.status === 2) {
    ElMessage.warning('店铺暂停营业，暂不能预约')
    return
  }
  form.value = {
    bookingDate: today,
    timeSlot: '18:00',
    people: 2,
    contactName: getUser()?.nickName || '',
    contactPhone: '',
    remark: '',
  }
  bookingOpen.value = true
}

async function submitBooking() {
  if (!shop.value) return
  const f = form.value
  if (!f.bookingDate) {
    ElMessage.warning('请选择日期')
    return
  }
  if (!f.contactName.trim()) {
    ElMessage.warning('请填写联系人')
    return
  }
  if (!/^1[3-9]\d{9}$/.test(f.contactPhone)) {
    ElMessage.warning('手机号格式不正确')
    return
  }
  submittingBooking.value = true
  try {
    await userApi.createBooking({
      shopId: shop.value.id,
      bookingDate: f.bookingDate,
      timeSlot: f.timeSlot,
      people: f.people,
      contactName: f.contactName.trim(),
      contactPhone: f.contactPhone,
      remark: f.remark.trim() || undefined,
    })
    bookingOpen.value = false
    ElMessage.success('预约已提交，等待商家确认')
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    submittingBooking.value = false
  }
}

/** 后端 images 是逗号分隔的多个地址 */
const images = computed(() =>
  (shop.value?.images || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
    .map(assetUrl),
)

const scoreText = computed(() => {
  const score = shop.value?.score
  return score ? (score / 10).toFixed(1) : '暂无'
})

/** 分转成元，整数不显示小数 */
function yuan(cents?: number) {
  const value = (cents || 0) / 100
  return Number.isInteger(value) ? String(value) : value.toFixed(2)
}

/** 券的开始时间只需要日期，完整时间太长 */
function dateOnly(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 10) : '-'
}

/** 图片加载失败时隐藏，避免出现破图图标 */
function hideBroken(event: Event) {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

function onScroll() {
  const el = galleryEl.value
  if (!el || !el.clientWidth) return
  current.value = Math.round(el.scrollLeft / el.clientWidth)
}

function toggleFav() {
  fav.value = !fav.value
  const key = `fav:shop:${route.params.id}`
  if (fav.value) localStorage.setItem(key, '1')
  else localStorage.removeItem(key)
  ElMessage({
    message: fav.value ? '已收藏（演示）' : '已取消收藏',
    type: 'success',
    duration: 1200,
  })
}

function seckillOpen(voucher: Voucher): boolean {
  const now = Date.now()
  if (voucher.beginTime && new Date(voucher.beginTime).getTime() > now) return false
  if (voucher.endTime && new Date(voucher.endTime).getTime() < now) return false
  return true
}

function canSeckill(voucher: Voucher): boolean {
  return (voucher.stock ?? 0) > 0 && seckillOpen(voucher)
}

function seckillLabel(voucher: Voucher): string {
  if ((voucher.stock ?? 0) <= 0) return '已抢光'
  if (!seckillOpen(voucher)) return '未开始'
  return '抢购'
}

async function buy(voucher: Voucher) {
  if (!getToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  buyingId.value = voucher.id
  try {
    const orderId = await userApi.seckill(voucher.id)
    await waitOrder(orderId)
    ElMessage.success('抢购成功，去支付')
    router.push(`/pay/${orderId}`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    buyingId.value = null
  }
}

/** 秒杀只扣 Redis，订单由 MQ 异步落库；这里等它出现再去支付 */
async function waitOrder(orderId: string) {
  for (let i = 0; i < 30; i += 1) {
    try {
      const order = await userApi.order(orderId)
      if (order && order.status) return
    } catch {
      // 订单还没落库，继续等
    }
    await new Promise((resolve) => setTimeout(resolve, 300))
  }
  throw new Error('下单处理中，请稍后到「我的订单」查看')
}

function scrollToVoucher() {
  voucherSection.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function goAi() {
  router.push({
    path: '/ai',
    query: { shopId: shop.value?.id, shopName: shop.value?.name },
  })
}

onMounted(async () => {
  loading.value = true
  try {
    const id = String(route.params.id)
    shop.value = await userApi.shop(id)
    vouchers.value = await userApi.vouchers(id)
    fav.value = localStorage.getItem(`fav:shop:${id}`) === '1'
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
})
</script>
