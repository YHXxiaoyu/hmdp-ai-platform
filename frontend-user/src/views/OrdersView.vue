<template>
  <div class="orders-page">
    <h1>我的订单</h1>

    <div class="msg-tabs">
      <span
        v-for="item in tabs"
        :key="item.key"
        class="msg-tab"
        :class="{ on: tab === item.key }"
        @click="tab = item.key"
      >
        {{ item.name }}
      </span>
    </div>

    <div v-loading="loading">
      <article v-for="order in filtered" :key="order.id" class="order-item">
        <div class="order-top">
          <strong>{{ order.voucherTitle || '代金券订单' }}</strong>
          <span class="status-pill" :class="`s${order.status}`">
            {{ statusOf(order).text }}
          </span>
        </div>

        <div class="order-meta">订单号：{{ order.id }}</div>
        <div class="order-meta">
          下单：{{ formatTime(order.createTime) }}
          <span v-if="order.payTime"> · 支付：{{ formatTime(order.payTime) }}</span>
          <span v-if="order.useTime"> · 核销：{{ formatTime(order.useTime) }}</span>
        </div>

        <div v-if="order.status === 1 || order.status === 2" class="order-actions">
          <button
            v-if="order.status === 1"
            class="mini-btn primary"
            @click="router.push(`/pay/${order.id}`)"
          >
            去支付
          </button>
          <button
            v-if="order.status === 2"
            class="mini-btn ghost"
            @click="applyRefund(order)"
          >
            申请退款
          </button>
        </div>
        <div v-else-if="order.status === 5" class="order-actions">
          <span class="order-meta">等待商家处理退款</span>
        </div>
      </article>

      <div v-if="!filtered.length && !loading" class="empty-state">
        <div class="emoji">🧾</div>
        <p>还没有订单</p>
        <router-link to="/shops" class="btn-brand">去逛逛</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { userApi } from '../api/user'
import { formatTime, orderStatus } from '../utils'
import type { Order } from '../types'

const router = useRouter()
const orders = ref<Order[]>([])
const loading = ref(false)
const tab = ref('all')

const tabs = [
  { key: 'all', name: '全部' },
  { key: '1', name: '待支付' },
  { key: '2', name: '已支付' },
  { key: '5', name: '退款中' },
]

const filtered = computed(() =>
  tab.value === 'all'
    ? orders.value
    : orders.value.filter((item) => String(item.status) === tab.value),
)

function statusOf(order: Order) {
  return orderStatus[order.status] || { text: '未知', type: 'info' as const }
}

async function load() {
  loading.value = true
  try {
    const res = await userApi.myOrders(1)
    orders.value = res.list
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function applyRefund(order: Order) {
  try {
    await ElMessageBox.confirm(
      `确认申请退款「${order.voucherTitle || order.id}」？核销后不能退款。`,
      '申请退款',
      { type: 'warning' },
    )
    await userApi.refund(order.id)
    ElMessage.success('退款申请已提交，等待商家处理')
    await load()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

onMounted(load)
</script>
