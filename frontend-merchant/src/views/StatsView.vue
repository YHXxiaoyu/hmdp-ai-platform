<template>
  <div v-loading="loading" class="page">
    <div class="page-header">
      <h2 class="page-title">数据分析</h2>
      <div class="range-tabs">
        <span
          v-for="item in ranges"
          :key="item.value"
          :class="{ on: days === item.value }"
          @click="switchDays(item.value)"
        >
          {{ item.label }}
        </span>
      </div>
    </div>

    <el-empty v-if="!shopId" description="请先在「店铺设置」选择或创建店铺" />

    <template v-else>
      <!-- 核心指标 -->
      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">营业额</div>
          <div class="stat-value">¥{{ yuan(overview.revenue) }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">订单量</div>
          <div class="stat-value">{{ overview.orders }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">客单价</div>
          <div class="stat-value">¥{{ yuan(overview.avgPrice) }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">核销数</div>
          <div class="stat-value">{{ overview.redeemed }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">退款数</div>
          <div class="stat-value">{{ overview.refunded }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">待支付</div>
          <div class="stat-value">{{ overview.pendingPay }}</div>
        </div>
      </div>

      <!-- 趋势图 -->
      <div class="chart-card">
        <div class="chart-head">
          <h3>营业额趋势</h3>
          <span class="muted">左轴：营业额（元） · 右轴：订单量</span>
        </div>
        <div ref="chartEl" class="chart"></div>
      </div>

      <!-- 热销榜 -->
      <div class="chart-card">
        <h3 style="margin: 0 0 14px">热销券 Top5</h3>
        <el-table :data="topVouchers" stripe>
          <el-table-column type="index" label="#" width="60" />
          <el-table-column prop="title" label="券名称" min-width="220" />
          <el-table-column prop="orders" label="销量" width="110" />
          <el-table-column label="营业额" width="150">
            <template #default="{ row }">¥{{ yuan(row.revenue) }}</template>
          </el-table-column>
        </el-table>
        <el-empty
          v-if="!topVouchers.length"
          description="统计期内还没有成交"
          :image-size="70"
        />
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { merchantApi } from '../api/merchant'
import { getShop } from '../session'
import type { StatsDashboard } from '../types'

const shopId = ref<number | null>(getShop()?.id ?? null)
const days = ref(7)
const data = ref<StatsDashboard | null>(null)
const loading = ref(false)
const chartEl = ref<HTMLElement | null>(null)
let chart: echarts.ECharts | null = null

const ranges = [
  { label: '今日', value: 1 },
  { label: '近 7 天', value: 7 },
  { label: '近 30 天', value: 30 },
]

const emptyOverview = {
  revenue: 0,
  orders: 0,
  avgPrice: 0,
  redeemed: 0,
  refunded: 0,
  pendingPay: 0,
  bookings: 0,
}

const overview = computed(() => data.value?.overview ?? emptyOverview)
const topVouchers = computed(() => data.value?.topVouchers ?? [])

/** 分转元 */
function yuan(cents?: number) {
  return ((cents || 0) / 100).toFixed(2)
}

async function load() {
  if (!shopId.value) return
  loading.value = true
  try {
    data.value = await merchantApi.statsDashboard(shopId.value, days.value)
    await nextTick()
    renderChart()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function switchDays(value: number) {
  if (days.value === value) return
  days.value = value
  load()
}

function renderChart() {
  if (!chartEl.value) return
  if (!chart) chart = echarts.init(chartEl.value)

  const trend = data.value?.trend ?? []
  chart.setOption(
    {
      tooltip: { trigger: 'axis' },
      legend: { data: ['营业额', '订单量'], top: 0 },
      grid: { left: 56, right: 48, top: 44, bottom: 32 },
      xAxis: {
        type: 'category',
        data: trend.map((item) => item.day.slice(5)),
        axisTick: { show: false },
      },
      yAxis: [
        {
          type: 'value',
          name: '营业额(元)',
          axisLabel: { formatter: (value: number) => value.toFixed(0) },
        },
        {
          type: 'value',
          name: '订单',
          splitLine: { show: false },
        },
      ],
      series: [
        {
          name: '营业额',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          areaStyle: { opacity: 0.12 },
          itemStyle: { color: '#409eff' },
          data: trend.map((item) => item.revenue / 100),
        },
        {
          name: '订单量',
          type: 'bar',
          yAxisIndex: 1,
          barWidth: 18,
          itemStyle: { color: '#ffb300', borderRadius: [4, 4, 0, 0] },
          data: trend.map((item) => item.orders),
        },
      ],
    },
    true,
  )
}

function onResize() {
  chart?.resize()
}

onMounted(() => {
  window.addEventListener('resize', onResize)
  load()
})

onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
/* 六个指标卡在宽屏一行排开 */
.stat-grid {
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
}

.range-tabs {
  display: flex;
  padding: 3px;
  border-radius: 6px;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.range-tabs span {
  padding: 5px 14px;
  border-radius: 4px;
  color: #606266;
  font-size: 13px;
  cursor: pointer;
}

.range-tabs span.on {
  background: #409eff;
  color: #fff;
}

.chart-card {
  margin-top: 20px;
  padding: 20px;
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.chart-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 12px;
}

.chart-head h3 {
  margin: 0;
  font-size: 15px;
}

.chart {
  width: 100%;
  height: 320px;
}
</style>
