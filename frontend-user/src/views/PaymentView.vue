<template>
  <div class="pay-page" v-loading="loading">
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
      <h1>收银台</h1>
      <span style="width: 34px" />
    </div>

    <template v-if="order">
      <div class="pay-card">
        <div class="pay-title">{{ order.voucherTitle || '代金券订单' }}</div>
        <div class="pay-sub">订单号 {{ order.id }}</div>

        <div class="pay-amount">
          <span>应付金额</span>
          <b><i>¥</i>{{ amount }}</b>
        </div>

        <div class="pay-row">
          <span>支付单号</span>
          <span>{{ payment?.paymentNo || '创建中...' }}</span>
        </div>
        <div class="pay-row">
          <span>支付方式</span>
          <span>模拟支付</span>
        </div>
      </div>

      <template v-if="order.status === 1">
        <button
          class="save-btn"
          :disabled="!payment || paying"
          @click="pay"
        >
          {{ paying ? '支付中...' : `确认支付 ¥${amount}` }}
        </button>
        <p class="pay-hint">演示环境，点击后模拟渠道回调并推进订单状态</p>
      </template>

      <div v-else-if="order.status === 2" class="pay-result">
        <div class="pay-badge ok">✓</div>
        <h2>支付成功</h2>
        <p>请到店出示订单，由商家核销</p>
        <button class="save-btn" @click="router.push('/orders')">查看订单</button>
      </div>

      <div v-else class="pay-result">
        <div class="pay-badge warn">!</div>
        <h2>{{ status.text }}</h2>
        <p>这笔订单当前不能支付</p>
        <button class="save-btn" @click="router.push('/orders')">查看订单</button>
      </div>
    </template>

    <div v-else-if="!loading" class="empty-state">
      <div class="emoji">🧾</div>
      <p>订单不存在</p>
      <button class="btn-brand" @click="router.push('/orders')">返回订单</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { orderStatus } from '../utils'
import type { Order, Payment } from '../types'

const route = useRoute()
const router = useRouter()
const order = ref<Order | null>(null)
const payment = ref<Payment | null>(null)
const loading = ref(false)
const paying = ref(false)

const status = computed(() =>
  order.value
    ? orderStatus[order.value.status] || { text: '未知', type: 'info' as const }
    : { text: '-', type: 'info' as const },
)

const amount = computed(() =>
  payment.value ? (payment.value.amount / 100).toFixed(2) : '-',
)

async function load() {
  loading.value = true
  try {
    const orderId = String(route.params.orderId)
    order.value = await userApi.order(orderId)
    if (order.value.status === 1) {
      payment.value = await userApi.createPayment(orderId)
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function pay() {
  if (!payment.value) return
  paying.value = true
  try {
    const result = await userApi.mockPay(payment.value.paymentNo)
    payment.value = result
    order.value = await userApi.order(String(route.params.orderId))
    ElMessage.success('支付成功')
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    paying.value = false
  }
}

onMounted(load)
</script>
