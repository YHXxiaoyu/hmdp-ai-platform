<template>
  <div>
    <div class="page-title">我的订单</div>

    <el-tabs v-model="tab">
      <el-tab-pane label="全部" name="all" />
      <el-tab-pane label="待支付" name="1" />
      <el-tab-pane label="已支付" name="2" />
      <el-tab-pane label="退款中" name="5" />
    </el-tabs>

    <div v-loading="loading">
      <div v-for="order in filtered" :key="order.id" class="order-card">
        <div class="order-head">
          <strong>{{ order.voucherTitle || '代金券订单' }}</strong>
          <el-tag :type="statusOf(order).type">{{ statusOf(order).text }}</el-tag>
        </div>
        <div class="muted">订单号：{{ order.id }}</div>
        <div class="muted" style="margin-top: 4px">
          下单：{{ formatTime(order.createTime) }}
          <span v-if="order.payTime"> · 支付：{{ formatTime(order.payTime) }}</span>
          <span v-if="order.useTime"> · 核销：{{ formatTime(order.useTime) }}</span>
        </div>

        <div style="margin-top: 12px; display: flex; gap: 8px; justify-content: flex-end">
          <el-button
            v-if="order.status === 1"
            type="primary"
            size="small"
            @click="router.push(`/pay/${order.id}`)"
          >
            去支付
          </el-button>
          <el-button
            v-if="order.status === 2"
            type="warning"
            size="small"
            @click="applyRefund(order)"
          >
            申请退款
          </el-button>
          <span v-if="order.status === 5" class="muted">等待商家处理退款</span>
        </div>
      </div>

      <el-empty v-if="!filtered.length && !loading" description="还没有订单" />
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
