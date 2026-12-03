<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">订单与核销</h2>
      <el-button :loading="loading" @click="load(1)">刷新</el-button>
    </div>

    <el-empty v-if="!shop" description="请先选择店铺" />

    <template v-else>
      <div class="toolbar">
        <el-radio-group v-model="status" @change="load(1)">
          <el-radio-button :value="2">待核销</el-radio-button>
          <el-radio-button :value="5">退款中</el-radio-button>
          <el-radio-button :value="0">全部</el-radio-button>
        </el-radio-group>
        <span class="muted">共 {{ total }} 条</span>
      </div>

      <el-table v-loading="loading" :data="orders" stripe>
        <el-table-column prop="id" label="订单号" min-width="180" />
        <el-table-column prop="voucherTitle" label="券" min-width="170" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusMeta[row.status]?.type || 'info'">
              {{ statusMeta[row.status]?.text || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="支付时间" width="170">
          <template #default="{ row }">{{ formatTime(row.payTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 2" type="primary" size="small" @click="redeem(row)">
              核销
            </el-button>
            <template v-if="row.status === 5">
              <el-button type="success" size="small" @click="approveRefund(row)">
                同意退款
              </el-button>
              <el-button type="danger" size="small" @click="rejectRefund(row)">
                拒绝
              </el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        style="margin-top: 16px; justify-content: flex-end"
        layout="prev, pager, next"
        :total="total"
        :page-size="20"
        :current-page="page"
        @current-change="load"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { getShop } from '../session'
import type { Order, Shop } from '../types'

const shop = ref<Shop | null>(getShop())
const orders = ref<Order[]>([])
const total = ref(0)
const page = ref(1)
const status = ref(2)
const loading = ref(false)

const statusMeta: Record<
  number,
  { text: string; type: 'success' | 'info' | 'warning' | 'danger' | 'primary' }
> = {
  1: { text: '未支付', type: 'warning' },
  2: { text: '已支付', type: 'primary' },
  3: { text: '已核销', type: 'success' },
  4: { text: '已取消', type: 'info' },
  5: { text: '退款中', type: 'warning' },
  6: { text: '已退款', type: 'danger' },
}

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

async function load(current = 1) {
  if (!shop.value) return
  page.value = current
  loading.value = true
  try {
    const res = await merchantApi.orders(shop.value.id, status.value || undefined, current)
    orders.value = res.list
    total.value = res.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function redeem(row: Order) {
  try {
    await ElMessageBox.confirm(`确认核销订单 ${row.id}？核销后不能撤销。`, '核销确认', {
      type: 'warning',
    })
    await merchantApi.redeem(shop.value!.id, row.id)
    ElMessage.success('核销成功')
    await load(page.value)
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

async function approveRefund(row: Order) {
  try {
    await ElMessageBox.confirm(`同意订单 ${row.id} 的退款？库存会自动回补。`, '同意退款', {
      type: 'warning',
    })
    await merchantApi.approveRefund(shop.value!.id, row.id)
    ElMessage.success('已同意退款')
    await load(page.value)
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

async function rejectRefund(row: Order) {
  try {
    await ElMessageBox.confirm(`拒绝订单 ${row.id} 的退款？订单会恢复为可用。`, '拒绝退款', {
      type: 'warning',
    })
    await merchantApi.rejectRefund(shop.value!.id, row.id)
    ElMessage.success('已拒绝退款')
    await load(page.value)
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

onMounted(() => load(1))
</script>
