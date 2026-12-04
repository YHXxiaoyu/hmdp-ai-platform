<template>
  <el-container class="console">
    <el-aside width="220px" class="aside">
      <div class="brand">
        <img src="/logo-white.svg" alt="" />
        拾味 · 商家台
      </div>
      <el-menu
        :default-active="route.path"
        router
        class="menu"
        background-color="#1f2d3d"
        text-color="#c0c4cc"
        active-text-color="#ff6633"
      >
        <el-menu-item index="/dashboard">
          <el-icon><Odometer /></el-icon>
          <span>经营看板</span>
        </el-menu-item>
        <el-menu-item index="/stats">
          <el-icon><DataLine /></el-icon>
          <span>数据分析</span>
        </el-menu-item>
        <el-menu-item index="/orders">
          <el-icon><Tickets /></el-icon>
          <span>订单与核销</span>
        </el-menu-item>
        <el-menu-item index="/vouchers">
          <el-icon><Discount /></el-icon>
          <span>优惠券</span>
        </el-menu-item>
        <el-menu-item index="/bookings">
          <el-icon><Calendar /></el-icon>
          <span>预约管理</span>
        </el-menu-item>
        <el-menu-item index="/reviews">
          <el-icon><ChatDotRound /></el-icon>
          <span>评价回复</span>
        </el-menu-item>
        <el-menu-item index="/shop">
          <el-icon><ShopIcon /></el-icon>
          <span>店铺设置</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/dashboard' }">工作台</el-breadcrumb-item>
            <el-breadcrumb-item>{{ route.meta.title || '经营看板' }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <span v-if="shops.length <= 1" class="shop-name">
            {{ shop?.name || '未选择店铺' }}
          </span>
          <el-select
            v-if="shops.length > 1"
            v-model="shopId"
            size="small"
            style="width: 180px"
            @change="switchShop"
          >
            <el-option v-for="item in shops" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
          <el-tag v-if="shop" :type="shop.status === 1 ? 'success' : 'info'" size="small">
            {{ shop.status === 1 ? '营业中' : '已停业' }}
          </el-tag>
          <el-button link type="primary" @click="logout">退出</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Odometer,
  DataLine,
  Tickets,
  Discount,
  Calendar,
  ChatDotRound,
  Shop as ShopIcon,
} from '@element-plus/icons-vue'
import { merchantApi } from '../api/merchant'
import { clearSession, getShop, getShops, setShop, setShops } from '../session'
import type { Shop } from '../types'

const route = useRoute()
const router = useRouter()
const shops = ref<Shop[]>(getShops())
const shop = ref<Shop | null>(getShop())
const shopId = ref<number | undefined>(shop.value?.id)

onMounted(async () => {
  try {
    const list = await merchantApi.myShops()
    shops.value = list
    setShops(list)
    shop.value = getShop()
    shopId.value = shop.value?.id
  } catch (e) {
    // 登录态失效时拦截器会跳登录，这里只提示业务错误
    ElMessage.error((e as Error).message)
  }
})

function switchShop(id: number) {
  const target = shops.value.find((item) => item.id === id)
  if (!target) return
  setShop(target)
  shop.value = target
  // 各页面在 onMounted 里读 session，刷新一次最省事
  window.location.reload()
}

function logout() {
  clearSession()
  router.push('/login')
}
</script>

<style scoped>
.console {
  height: 100%;
}
.aside {
  background: #1f2d3d;
}
.brand {
  height: 60px;
  padding: 0 20px;
  display: flex;
  align-items: center;
  gap: 9px;
  font-weight: 600;
  color: #fff;
}
.brand img {
  width: 22px;
  height: 22px;
}
.menu {
  border-right: none;
}
.header {
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}
.header-left,
.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.shop-name {
  font-weight: 600;
}
.main {
  padding: 0;
  overflow: auto;
  background: #f0f2f5;
}
</style>
