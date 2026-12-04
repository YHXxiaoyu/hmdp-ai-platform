<template>
  <div class="login-page">
    <div class="login-card">
      <img class="login-logo" src="/app-icon.svg" alt="拾味" />
      <div class="login-title">商家经营台</div>
      <div class="login-subtitle">拾味 · AI 智能经营中台</div>

      <el-form :model="form" label-position="top" @submit.prevent="submit">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="请输入密码"
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-button type="primary" style="width: 100%" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>

      <div class="muted" style="margin-top: 16px; line-height: 1.8">
        演示账号：13686869696 / 123456
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { setShops, setToken } from '../session'

const router = useRouter()
const form = reactive({ phone: '13686869696', password: '123456' })
const loading = ref(false)

async function submit() {
  if (!form.phone || !form.password) {
    ElMessage.warning('请输入手机号和密码')
    return
  }
  loading.value = true
  try {
    const token = await merchantApi.login(form.phone, form.password)
    setToken(token)
    const shops = await merchantApi.myShops()
    setShops(shops)
    if (shops.length === 0) {
      ElMessage.warning('该账号还没有店铺，请先创建一家店')
      router.push('/shop')
    } else {
      router.push('/dashboard')
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}
</script>
