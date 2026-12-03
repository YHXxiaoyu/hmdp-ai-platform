<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">经营看板</h2>
      <el-button :loading="loading" @click="loadStats">刷新</el-button>
    </div>

    <el-empty v-if="!shop" description="请先在「店铺设置」选择或创建店铺" />

    <template v-else>
      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">今日预约</div>
          <div class="stat-value">{{ stats.todayBookings }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">待确认预约</div>
          <div class="stat-value">{{ stats.pendingBookings }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">待回复评价</div>
          <div class="stat-value">{{ stats.pendingReplies }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">在售券</div>
          <div class="stat-value">{{ stats.activeVouchers }}</div>
        </div>
      </div>

      <div class="analysis-card">
        <div class="page-header" style="margin-bottom: 12px">
          <h3 style="margin: 0">AI 经营分析</h3>
          <el-button type="primary" :loading="analyzing" @click="analyze">
            生成分析
          </el-button>
        </div>

        <el-empty
          v-if="!analysis"
          description="点击生成分析，AI 会根据订单、预约和评价给出经营诊断"
        />

        <template v-else>
          <el-alert
            v-if="analysis.degraded"
            type="warning"
            :closable="false"
            :title="analysis.text || 'AI 暂时不可用，请稍后重试'"
          />

          <template v-else-if="analysis.content">
            <div class="analysis-score">
              <el-progress
                type="circle"
                :percentage="analysis.content.score"
                :width="110"
              />
              <div style="flex: 1; min-width: 240px">
                <p style="line-height: 1.8; margin: 0 0 12px">
                  {{ analysis.content.overview }}
                </p>
                <el-space wrap>
                  <el-tag type="success">
                    好评 {{ analysis.content.sentiment.positive }}
                  </el-tag>
                  <el-tag type="info">
                    中评 {{ analysis.content.sentiment.neutral }}
                  </el-tag>
                  <el-tag type="danger">
                    差评 {{ analysis.content.sentiment.negative }}
                  </el-tag>
                  <el-tag v-if="analysis.latencyMs">耗时 {{ analysis.latencyMs }}ms</el-tag>
                </el-space>
              </div>
            </div>

            <div class="analysis-lists">
              <div class="analysis-block">
                <h4>优势</h4>
                <ul>
                  <li v-for="(item, index) in analysis.content.strengths" :key="index">
                    {{ item }}
                  </li>
                </ul>
              </div>
              <div class="analysis-block">
                <h4>风险</h4>
                <ul>
                  <li v-for="(item, index) in analysis.content.risks" :key="index">
                    {{ item }}
                  </li>
                </ul>
              </div>
              <div class="analysis-block">
                <h4>建议</h4>
                <ul>
                  <li v-for="(item, index) in analysis.content.suggestions" :key="index">
                    {{ item }}
                  </li>
                </ul>
              </div>
            </div>

            <div v-if="analysis.stats" class="muted" style="margin-top: 16px">
              订单：待支付 {{ analysis.stats.unpaid }}、已支付 {{ analysis.stats.paid }}、
              已核销 {{ analysis.stats.used }}、已退款 {{ analysis.stats.refunded }}；
              累计营收 {{ analysis.stats.revenueYuan }} 元
            </div>
          </template>
        </template>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { getShop } from '../session'
import type { Analysis, Shop, Stats } from '../types'

const shop = ref<Shop | null>(getShop())
const stats = ref<Stats>({
  todayBookings: 0,
  pendingBookings: 0,
  pendingReplies: 0,
  activeVouchers: 0,
})
const analysis = ref<Analysis | null>(null)
const loading = ref(false)
const analyzing = ref(false)

async function loadStats() {
  if (!shop.value) return
  loading.value = true
  try {
    stats.value = await merchantApi.stats(shop.value.id)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function analyze() {
  if (!shop.value) return
  analyzing.value = true
  try {
    analysis.value = await merchantApi.analysis(shop.value.id)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    analyzing.value = false
  }
}

onMounted(loadStats)
</script>
