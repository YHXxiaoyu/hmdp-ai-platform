<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">预约管理</h2>
      <el-button :loading="loading" @click="load(1)">刷新</el-button>
    </div>

    <el-empty v-if="!shop" description="请先选择店铺" />

    <template v-else>
      <div class="toolbar">
        <el-date-picker
          v-model="date"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="按日期筛选"
          clearable
          @change="load(1)"
        />
        <el-select
          v-model="status"
          placeholder="全部状态"
          clearable
          style="width: 140px"
          @change="load(1)"
        >
          <el-option label="待确认" :value="0" />
          <el-option label="已确认" :value="1" />
          <el-option label="已完成" :value="2" />
          <el-option label="已取消" :value="3" />
          <el-option label="已拒绝" :value="4" />
        </el-select>
        <span class="muted">共 {{ total }} 条</span>
      </div>

      <el-table v-loading="loading" :data="bookings" stripe>
        <el-table-column prop="bookingDate" label="日期" width="120" />
        <el-table-column prop="timeSlot" label="时段" width="90" />
        <el-table-column prop="people" label="人数" width="70" />
        <el-table-column prop="contactName" label="联系人" width="120" />
        <el-table-column prop="contactPhone" label="电话" width="140" />
        <el-table-column prop="remark" label="备注" min-width="160" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusMeta[row.status]?.type || 'info'">
              {{ statusMeta[row.status]?.text || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 0">
              <el-button type="success" size="small" @click="change(row, 1)">确认</el-button>
              <el-button type="danger" size="small" @click="change(row, 4)">拒绝</el-button>
            </template>
            <el-button
              v-if="row.status === 1"
              type="primary"
              size="small"
              @click="change(row, 2)"
            >
              完成
            </el-button>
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
import type { Booking, Shop } from '../types'

const shop = ref<Shop | null>(getShop())
const bookings = ref<Booking[]>([])
const total = ref(0)
const page = ref(1)
const date = ref('')
const status = ref<number | undefined>(undefined)
const loading = ref(false)

const statusMeta: Record<
  number,
  { text: string; type: 'success' | 'info' | 'warning' | 'danger' | 'primary' }
> = {
  0: { text: '待确认', type: 'warning' },
  1: { text: '已确认', type: 'primary' },
  2: { text: '已完成', type: 'success' },
  3: { text: '已取消', type: 'info' },
  4: { text: '已拒绝', type: 'danger' },
}

async function load(current = 1) {
  if (!shop.value) return
  page.value = current
  loading.value = true
  try {
    const res = await merchantApi.bookings(
      shop.value.id,
      date.value || undefined,
      status.value,
      current,
    )
    bookings.value = res.list
    total.value = res.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

const actionText: Record<number, string> = { 1: '确认', 2: '完成', 4: '拒绝' }

async function change(row: Booking, next: number) {
  try {
    await ElMessageBox.confirm(`确定${actionText[next]}这条预约吗？`, '预约操作', {
      type: 'warning',
    })
    await merchantApi.changeBookingStatus(shop.value!.id, row.id, next)
    ElMessage.success('操作成功')
    await load(page.value)
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

onMounted(() => load(1))
</script>
