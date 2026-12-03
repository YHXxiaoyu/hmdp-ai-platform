<template>
  <div v-loading="loading">
    <h2 class="page-title">收银台</h2>

    <div v-if="order" class="card" style="max-width: 620px">
      <div class="order-head">
        <strong>{{ order.voucherTitle || '代金券订单' }}</strong>
        <el-tag :type="status.type">{{ status.text }}</el-tag>
      </div>
      <div class="muted">订单号：{{ order.id }}</div>
      <div class="muted" style="margin-top: 4px">
        下单时间：{{ formatTime(order.createTime) }}
      </div>

      <template v-if="order.status === 1">
        <div style="margin: 24px 0; text-align: center">
          <div class="muted">应付金额</div>
          <div class="price" style="font-size: 36px">
            ￥{{ payment ? (payment.amount / 100).toFixed(2) : '-' }}
          </div>
        </div>

        <div class="card" style="background: #fafafa; box-shadow: none">
          <div class="muted">支付单号：{{ payment?.paymentNo || '创建中...' }}</div>
          <div class="muted" style="margin-top: 4px">
            渠道：{{ payment?.channel || 'mock' }} · 收银台：{{ payment?.prepayUrl || '-' }}
          </div>
        </div>

        <el-button
          type="primary"
          size="large"
          style="width: 100%; margin-top: 16px"
          :loading="paying"
          :disabled="!payment"
          @click="pay"
        >
          模拟支付 ￥{{ payment ? (payment.amount / 100).toFixed(2) : '' }}
        </el-button>
        <div class="muted" style="margin-top: 10px; text-align: center">
          演示环境，点击后会模拟渠道回调并推进订单状态
        </div>
      </template>

      <el-result
        v-else-if="order.status === 2"
        icon="success"
        title="支付成功"
        sub-title="请到店出示订单，由商家核销"
      >
        <template #extra>
          <el-button type="primary" @click="router.push('/orders')">查看订单</el-button>
        </template>
      </el-result>

      <el-alert
        v-else
        style="margin-top: 16px"
        type="warning"
        :closable="false"
        :title="`订单当前状态：${status.text}，不能支付`"
      />
    </div>

    <el-empty v-else-if="!loading" description="订单不存在" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { formatTime, orderStatus } from '../utils'
import type { Order, Payment } from '../types'

const route = useRoute()
const router = useRouter()
const order = ref<Order | null>(null)
const payment = ref<Payment | null>(null)
const loading = ref(false)
const paying = ref(false)

const status = computed(() =>
  order.value ? orderStatus[order.value.status] || { text: '未知', type: 'info' as const } : { text: '-', type: 'info' as const },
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
