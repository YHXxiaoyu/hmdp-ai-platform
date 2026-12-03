<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">店铺设置</h2>
      <div>
        <el-button @click="newShop">新开一家店</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="6">
        <el-card shadow="never">
          <template #header>我的店铺</template>
          <el-menu :default-active="String(form.id || '')" @select="selectShop">
            <el-menu-item v-for="item in shops" :key="item.id" :index="String(item.id)">
              {{ item.name }}
            </el-menu-item>
          </el-menu>
          <el-empty v-if="!shops.length" description="暂无店铺" :image-size="60" />
        </el-card>
      </el-col>

      <el-col :span="18">
        <el-card shadow="never">
          <template #header>
            {{ form.id ? '编辑店铺资料' : '创建新店铺' }}
          </template>

          <el-form :model="form" label-width="100px" style="max-width: 680px">
            <el-form-item label="店铺名称" required>
              <el-input v-model="form.name" placeholder="例如：103 茶餐厅" />
            </el-form-item>
            <el-form-item label="店铺类型" required>
              <el-select v-model="form.typeId" placeholder="选择类型" style="width: 220px">
                <el-option v-for="item in types" :key="item.id" :label="item.name" :value="item.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="商圈">
              <el-input v-model="form.area" placeholder="例如：陆家嘴" />
            </el-form-item>
            <el-form-item label="地址" required>
              <el-input v-model="form.address" />
            </el-form-item>
            <el-form-item label="坐标" required>
              <el-input-number v-model="form.x" :precision="6" :step="0.0001" />
              <el-input-number v-model="form.y" :precision="6" :step="0.0001" style="margin-left: 8px" />
            </el-form-item>
            <el-form-item label="人均价格">
              <el-input-number v-model="form.avgPrice" :min="0" />
              <span class="muted" style="margin-left: 8px">元</span>
            </el-form-item>
            <el-form-item label="营业时间">
              <el-input v-model="form.openHours" placeholder="10:00-22:00" />
            </el-form-item>
            <el-form-item label="店铺图片">
              <div style="width: 100%">
                <el-input v-model="form.images" placeholder="多个 URL 用逗号分隔" />
                <div style="margin-top: 8px">
                  <el-upload :show-file-list="false" :http-request="handleUpload" accept="image/*">
                    <el-button size="small">上传图片到 OSS</el-button>
                  </el-upload>
                </div>
                <div
                  v-if="imageList.length"
                  style="display: flex; gap: 8px; margin-top: 8px; flex-wrap: wrap"
                >
                  <el-image
                    v-for="(url, index) in imageList"
                    :key="index"
                    :src="url"
                    style="width: 72px; height: 72px; border-radius: 6px"
                    fit="cover"
                  />
                </div>
              </div>
            </el-form-item>

            <el-form-item v-if="form.id" label="营业状态">
              <el-button
                :type="form.status === 1 ? 'warning' : 'success'"
                @click="toggleStatus"
              >
                {{ form.status === 1 ? '暂停营业' : '恢复营业' }}
              </el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { getShop, setShop, setShops } from '../session'
import type { Shop, ShopType } from '../types'

const shops = ref<Shop[]>([])
const types = ref<ShopType[]>([])
const saving = ref(false)

const form = reactive<Partial<Shop>>({
  id: undefined,
  name: '',
  typeId: undefined,
  area: '',
  address: '',
  x: 120.15,
  y: 30.28,
  avgPrice: 50,
  openHours: '10:00-22:00',
  images: '',
  status: 1,
})

const imageList = computed(() =>
  (form.images || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean),
)

async function loadShops() {
  const list = await merchantApi.myShops()
  shops.value = list
  setShops(list)
  const current = getShop()
  if (current) {
    selectShop(String(current.id))
  } else if (list[0]) {
    selectShop(String(list[0].id))
  }
}

function selectShop(id: string) {
  const target = shops.value.find((item) => String(item.id) === id)
  if (!target) return
  Object.assign(form, {
    id: target.id,
    name: target.name,
    typeId: target.typeId,
    area: target.area,
    address: target.address,
    x: target.x,
    y: target.y,
    avgPrice: target.avgPrice,
    openHours: target.openHours,
    images: target.images,
    status: target.status,
  })
  setShop(target)
}

function newShop() {
  Object.assign(form, {
    id: undefined,
    name: '',
    typeId: types.value[0]?.id,
    area: '',
    address: '',
    x: 120.15,
    y: 30.28,
    avgPrice: 50,
    openHours: '10:00-22:00',
    images: '',
    status: 1,
  })
}

async function save() {
  if (!form.name?.trim()) {
    ElMessage.warning('请填写店铺名称')
    return
  }
  if (!form.typeId) {
    ElMessage.warning('请选择店铺类型')
    return
  }
  if (!form.address?.trim()) {
    ElMessage.warning('请填写店铺地址')
    return
  }
  if (form.x == null || form.y == null) {
    ElMessage.warning('请填写店铺坐标')
    return
  }

  const payload: Partial<Shop> = {
    name: form.name.trim(),
    typeId: form.typeId,
    area: form.area,
    address: form.address.trim(),
    x: form.x,
    y: form.y,
    avgPrice: form.avgPrice,
    openHours: form.openHours,
    images: form.images || '',
  }

  saving.value = true
  try {
    if (form.id) {
      await merchantApi.updateShop(form.id, payload)
      ElMessage.success('已保存')
      await loadShops()
    } else {
      const id = await merchantApi.createShop(payload)
      ElMessage.success('开店成功')
      await loadShops()
      selectShop(String(id))
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

async function toggleStatus() {
  if (!form.id) return
  const next = form.status === 1 ? 2 : 1
  try {
    await merchantApi.changeShopStatus(form.id, next)
    form.status = next
    await loadShops()
    ElMessage.success(next === 1 ? '已恢复营业' : '已停业')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function handleUpload(options: { file: File }) {
  try {
    const url = await merchantApi.uploadImage(options.file)
    form.images = form.images ? `${form.images},${url}` : url
    ElMessage.success('上传成功')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

onMounted(async () => {
  try {
    types.value = await merchantApi.shopTypes()
    await loadShops()
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
})
</script>
