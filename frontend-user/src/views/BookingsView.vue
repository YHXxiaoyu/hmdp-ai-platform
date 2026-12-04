<template>
  <div class="bookings-page">
    <div class="page-nav">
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
      <h1>我的预约</h1>
      <span class="nav-space" />
    </div>

    <div v-loading="loading" class="booking-list">
      <article v-for="item in bookings" :key="item.id" class="booking-card">
        <div class="booking-card-head">
          <h3>{{ item.shopName || '店铺' }}</h3>
          <span class="status-pill" :class="statusOf(item.status).cls">
            {{ statusOf(item.status).text }}
          </span>
        </div>

        <p class="booking-line">
          {{ item.bookingDate }} {{ item.timeSlot }} · {{ item.people }} 人
        </p>
        <p class="booking-line sub">{{ item.contactName }} {{ item.contactPhone }}</p>
        <p v-if="item.remark" class="booking-remark">备注：{{ item.remark }}</p>

        <div v-if="item.status === 0 || item.status === 1" class="booking-actions">
          <button class="cancel-btn" @click="cancel(item)">取消预约</button>
        </div>
      </article>

      <div v-if="!loading && !bookings.length" class="empty-state">
        <div class="emoji">📅</div>
        <p>还没有预约，去店里看看吧</p>
        <button class="btn-brand" @click="router.push('/shops')">去逛逛</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { userApi } from '../api/user'
import type { Booking } from '../types'

const router = useRouter()
const loading = ref(false)
const bookings = ref<Booking[]>([])

const STATUS: Record<number, { text: string; cls: string }> = {
  0: { text: '待确认', cls: 'pending' },
  1: { text: '已确认', cls: 'confirmed' },
  2: { text: '已完成', cls: 'done' },
  3: { text: '已取消', cls: 'cancelled' },
  4: { text: '已拒绝', cls: 'rejected' },
}

function statusOf(status: number) {
  return STATUS[status] || { text: '未知', cls: '' }
}

async function load() {
  loading.value = true
  try {
    const page = await userApi.myBookings(1)
    bookings.value = page.list
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function cancel(item: Booking) {
  try {
    await ElMessageBox.confirm(
      `确定取消 ${item.bookingDate} ${item.timeSlot} 的预约吗？`,
      '取消预约',
      {
        confirmButtonText: '取消预约',
        cancelButtonText: '再想想',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  try {
    await userApi.cancelBooking(item.id)
    ElMessage.success('预约已取消')
    load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

onMounted(load)
</script>
