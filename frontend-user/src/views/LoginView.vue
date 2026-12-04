<template>
  <div class="login-page">
    <div class="login-card">
      <img class="login-logo" src="/app-icon.svg" alt="拾味" />
      <div class="login-title">拾味</div>
      <div class="login-subtitle">吃喝玩乐，一站搞定</div>

      <el-tabs v-model="mode">
        <el-tab-pane label="验证码登录" name="code" />
        <el-tab-pane label="密码登录" name="password" />
        <el-tab-pane label="注册" name="register" />
      </el-tabs>

      <el-form :model="form" label-position="top" @submit.prevent="submit">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>

        <el-form-item v-if="mode !== 'password'" label="验证码">
          <div style="display: flex; gap: 8px; width: 100%">
            <el-input v-model="form.code" placeholder="6 位验证码" />
            <el-button :disabled="countdown > 0" @click="sendCode">
              {{ countdown > 0 ? `${countdown}s` : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>

        <el-form-item :label="mode === 'register' ? '设置密码' : '密码'">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="至少 6 位"
            @keyup.enter="submit"
          />
        </el-form-item>

        <el-button
          type="primary"
          style="width: 100%"
          :loading="loading"
          @click="submit"
        >
          {{ mode === 'register' ? '注册并登录' : '登录' }}
        </el-button>
      </el-form>

      <div class="muted" style="margin-top: 14px; line-height: 1.8">
        体验账号：13686869696 / 123456<br />
        验证码会打印在 Java 日志里，方便本地开发。
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { setToken, setUser } from '../session'

const router = useRouter()
const route = useRoute()
const mode = ref<'code' | 'password' | 'register'>('code')
const form = reactive({ phone: '13686869696', code: '', password: '' })
const loading = ref(false)
const countdown = ref(0)

async function sendCode() {
  if (!form.phone) {
    ElMessage.warning('请先输入手机号')
    return
  }
  try {
    await userApi.sendCode(form.phone)
    ElMessage.success('验证码已发送（见 Java 日志）')
    countdown.value = 60
    const timer = window.setInterval(() => {
      countdown.value -= 1
      if (countdown.value <= 0) window.clearInterval(timer)
    }, 1000)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function submit() {
  if (!form.phone) {
    ElMessage.warning('请输入手机号')
    return
  }
  if (mode.value !== 'password' && !form.code) {
    ElMessage.warning('请输入验证码')
    return
  }
  if (mode.value !== 'code' && !form.password) {
    ElMessage.warning('请输入密码')
    return
  }
  loading.value = true
  try {
    let token: string
    if (mode.value === 'code') {
      token = await userApi.loginCode(form.phone, form.code)
    } else if (mode.value === 'password') {
      token = await userApi.loginPassword(form.phone, form.password)
    } else {
      token = await userApi.register(form.phone, form.code, form.password)
    }
    setToken(token)
    const me = await userApi.me()
    setUser(me)
    ElMessage.success('登录成功')
    const redirect = String(route.query.redirect || '/')
    router.push(redirect)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}
</script>
