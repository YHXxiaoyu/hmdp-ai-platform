<template>
  <div v-loading="loading">
    <el-button link type="primary" @click="router.back()">← 返回</el-button>

    <template v-if="shop">
      <div class="card" style="display: flex; gap: 16px; margin-top: 12px">
        <img
          v-if="shopImage"
          :src="shopImage"
          style="width: 150px; height: 150px; border-radius: 12px; object-fit: cover"
          alt=""
        />
        <div style="flex: 1">
          <h2 style="margin: 0 0 8px">{{ shop.name }}</h2>
          <div class="muted">
            评分 {{ shop.score ? (shop.score / 10).toFixed(1) : '-' }} ·
            人均 ￥{{ shop.avgPrice || '-' }} · 已售 {{ shop.sold || 0 }}
          </div>
          <div class="muted" style="margin-top: 6px">{{ shop.address }}</div>
          <div class="muted" style="margin-top: 4px">营业时间：{{ shop.openHours || '-' }}</div>
          <el-button
            style="margin-top: 12px"
            type="primary"
            plain
            @click="router.push({ path: '/ai', query: { shopId: shop.id } })"
          >
            AI 客服咨询
          </el-button>
        </div>
      </div>

      <h3 class="section-title">代金券</h3>
      <div class="card">
        <div v-for="voucher in vouchers" :key="voucher.id" class="voucher-card">
          <div style="display: flex; justify-content: space-between; gap: 12px">
            <div>
              <h4>{{ voucher.title }}</h4>
              <div class="muted">{{ voucher.subTitle || voucher.rules || '到店可用' }}</div>
              <div class="muted" v-if="voucher.type === 1">
                剩余 {{ voucher.stock ?? 0 }} 张 ·
                {{ formatTime(voucher.beginTime) }} ~ {{ formatTime(voucher.endTime) }}
              </div>
            </div>
            <div style="text-align: right; flex: none">
              <div class="price" style="font-size: 20px">
                ￥{{ (voucher.payValue / 100).toFixed(2) }}
              </div>
              <div class="muted">抵 ￥{{ (voucher.actualValue / 100).toFixed(2) }}</div>
            </div>
          </div>

          <div style="margin-top: 10px; text-align: right">
            <el-button
              v-if="voucher.type === 1"
              type="primary"
              :loading="buyingId === voucher.id"
              :disabled="!canSeckill(voucher)"
              @click="buy(voucher)"
            >
              {{ seckillLabel(voucher) }}
            </el-button>
            <el-tooltip v-else content="普通券暂不支持线上购买，到店咨询商家">
              <span>
                <el-button disabled>到店购买</el-button>
              </span>
            </el-tooltip>
          </div>
        </div>
        <el-empty v-if="!vouchers.length" description="这家店还没有上架代金券" />
      </div>
    </template>

    <el-empty v-else-if="!loading" description="店铺不存在或已停业" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getToken } from '../session'
import { firstImage, formatTime } from '../utils'
import type { Shop, Voucher } from '../types'

const route = useRoute()
const router = useRouter()
const shop = ref<Shop | null>(null)
const vouchers = ref<Voucher[]>([])
const loading = ref(false)
const buyingId = ref<number | null>(null)

const shopImage = computed(() => (shop.value ? firstImage(shop.value.images) : ''))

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
  if (!seckillOpen(voucher)) return '未开始/已结束'
  return '限时抢购'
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

onMounted(async () => {
  loading.value = true
  try {
    const id = String(route.params.id)
    shop.value = await userApi.shop(id)
    vouchers.value = await userApi.vouchers(id)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
})
</script>
