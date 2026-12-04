<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">经营看板</h2>
      <el-button :loading="loading" @click="loadStats">刷新</el-button>
    </div>

    <el-empty v-if="!shop" description="请先在「店铺设置」选择或创建店铺" />

    <template v-else>
      <!-- AI 建议置顶：商家一进来先看 AI 说了什么 -->
      <div class="analysis-card ai-hero">
        <div class="ai-head">
          <div class="ai-title">
            <span class="ai-badge">AI</span>
            <h3>今日经营建议</h3>
          </div>
          <el-button type="primary" plain :loading="analyzing" @click="analyze">
            {{ analysis ? '重新生成' : '生成建议' }}
          </el-button>
        </div>

        <div v-if="analyzing && !analysis" class="ai-loading">
          AI 正在阅读你的订单、预约和评价…
        </div>

        <el-empty
          v-else-if="!analysis"
          description="AI 会根据订单、预约和评价给出经营诊断"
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
                color="#ff6633"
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

      <!-- 运营指标放在 AI 建议之后 -->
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
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { getShop } from '../session'
import type { Analysis, Shop, Stats } from '../types'

const ANALYSIS_CACHE_TTL = 30 * 60 * 1000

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

function cacheKey(shopId: number) {
  return `merchant:analysis:${shopId}`
}

/** 同一标签页 30 分钟内复用上次结果，避免每次进看板都调模型 */
function restoreAnalysis() {
  if (!shop.value) return
  try {
    const raw = sessionStorage.getItem(cacheKey(shop.value.id))
    if (!raw) {
      void analyze()
      return
    }
    const cached = JSON.parse(raw) as { at: number; data: Analysis }
    if (Date.now() - cached.at < ANALYSIS_CACHE_TTL) {
      analysis.value = cached.data
    } else {
      void analyze()
    }
  } catch {
    void analyze()
  }
}

async function analyze() {
  if (!shop.value) return
  analyzing.value = true
  try {
    const result = await merchantApi.analysis(shop.value.id)
    analysis.value = result
    sessionStorage.setItem(
      cacheKey(shop.value.id),
      JSON.stringify({ at: Date.now(), data: result }),
    )
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    analyzing.value = false
  }
}

onMounted(() => {
  loadStats()
  restoreAnalysis()
})
</script>

<style scoped>
.ai-hero {
  margin-bottom: 20px;
  border: 1px solid #ece8ff;
  background: linear-gradient(120deg, #f7f4ff 0%, #ffffff 55%);
}

.ai-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.ai-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.ai-title h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
}

.ai-badge {
  display: inline-grid;
  place-items: center;
  height: 20px;
  padding: 0 7px;
  border-radius: 6px;
  background: linear-gradient(135deg, #8e7cff, #5b6cff);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
}

.ai-loading {
  padding: 28px 0;
  color: #7a6bff;
  font-size: 13px;
  text-align: center;
}
</style>
