<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">优惠券</h2>
      <div>
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" @click="openCreate">发布新券</el-button>
      </div>
    </div>

    <el-empty v-if="!shop" description="请先选择店铺" />

    <el-table v-else v-loading="loading" :data="vouchers" stripe>
      <el-table-column prop="title" label="标题" min-width="160" />
      <el-table-column prop="subTitle" label="副标题" min-width="150" />
      <el-table-column label="类型" width="100">
        <template #default="{ row }">
          <el-tag :type="row.type === 1 ? 'warning' : 'info'">
            {{ row.type === 1 ? '秒杀券' : '普通券' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="支付/抵扣" width="130">
        <template #default="{ row }">
          {{ (row.payValue / 100).toFixed(2) }} / {{ (row.actualValue / 100).toFixed(2) }} 元
        </template>
      </el-table-column>
      <el-table-column label="库存" width="90">
        <template #default="{ row }">{{ row.type === 1 ? row.stock ?? '-' : '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? '上架' : '下架' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="toggle(row)">
            {{ row.status === 1 ? '下架' : '上架' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" title="发布优惠券" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="券类型">
          <el-radio-group v-model="form.seckill">
            <el-radio :value="false">普通券</el-radio>
            <el-radio :value="true">秒杀券</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="标题" required>
          <el-input v-model="form.title" placeholder="例如：50 元代金券" />
        </el-form-item>
        <el-form-item label="副标题">
          <el-input v-model="form.subTitle" placeholder="例如：工作日可用" />
        </el-form-item>
        <el-form-item label="使用规则">
          <el-input v-model="form.rules" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="支付金额" required>
          <el-input-number v-model="form.payYuan" :min="0.01" :precision="2" :step="1" />
          <span class="muted" style="margin-left: 8px">元</span>
        </el-form-item>
        <el-form-item label="抵扣金额" required>
          <el-input-number v-model="form.actualYuan" :min="0.01" :precision="2" :step="1" />
          <span class="muted" style="margin-left: 8px">元，必须大于支付金额</span>
        </el-form-item>

        <template v-if="form.seckill">
          <el-form-item label="秒杀库存" required>
            <el-input-number v-model="form.stock" :min="1" :step="1" />
          </el-form-item>
          <el-form-item label="开始时间" required>
            <el-date-picker
              v-model="form.beginTime"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ss"
              placeholder="选择开始时间"
            />
          </el-form-item>
          <el-form-item label="结束时间" required>
            <el-date-picker
              v-model="form.endTime"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ss"
              placeholder="选择结束时间"
            />
          </el-form-item>
        </template>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { getShop } from '../session'
import type { Shop, Voucher } from '../types'

const shop = ref<Shop | null>(getShop())
const vouchers = ref<Voucher[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)

const form = reactive({
  seckill: false,
  title: '',
  subTitle: '',
  rules: '',
  payYuan: 1,
  actualYuan: 10,
  stock: 100,
  beginTime: '',
  endTime: '',
})

async function load() {
  if (!shop.value) return
  loading.value = true
  try {
    vouchers.value = await merchantApi.vouchers(shop.value.id)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.seckill = false
  form.title = ''
  form.subTitle = ''
  form.rules = ''
  form.payYuan = 1
  form.actualYuan = 10
  form.stock = 100
  form.beginTime = ''
  form.endTime = ''
  dialogVisible.value = true
}

async function submit() {
  if (!shop.value) return
  if (!form.title.trim()) {
    ElMessage.warning('请填写券标题')
    return
  }
  if (form.actualYuan <= form.payYuan) {
    ElMessage.warning('抵扣金额必须大于支付金额')
    return
  }
  if (form.seckill && (!form.beginTime || !form.endTime)) {
    ElMessage.warning('秒杀券必须设置开始和结束时间')
    return
  }

  const body: Partial<Voucher> = {
    title: form.title.trim(),
    subTitle: form.subTitle,
    rules: form.rules,
    payValue: Math.round(form.payYuan * 100),
    actualValue: Math.round(form.actualYuan * 100),
  }
  if (form.seckill) {
    body.stock = form.stock
    body.beginTime = form.beginTime
    body.endTime = form.endTime
  }

  saving.value = true
  try {
    if (form.seckill) {
      await merchantApi.createSeckillVoucher(shop.value.id, body)
    } else {
      await merchantApi.createVoucher(shop.value.id, body)
    }
    ElMessage.success('发布成功')
    dialogVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

async function toggle(row: Voucher) {
  if (!shop.value) return
  const next = row.status === 1 ? 2 : 1
  try {
    await ElMessageBox.confirm(
      next === 2 ? `下架「${row.title}」？` : `上架「${row.title}」？`,
      '状态变更',
      { type: 'warning' },
    )
    await merchantApi.changeVoucherStatus(shop.value.id, row.id, next)
    ElMessage.success('已更新')
    await load()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

onMounted(load)
</script>
