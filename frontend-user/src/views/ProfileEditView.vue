<template>
  <div class="edit-page">
    <div class="edit-head">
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
      <h1>编辑资料</h1>
      <span style="width: 34px" />
    </div>

    <div class="edit-card">
      <!-- 头像 -->
      <div class="avatar-edit" @click="fileInput?.click()">
        <img v-if="form.icon" :src="assetUrl(form.icon)" alt="" />
        <div v-else class="avatar-ph">{{ initial(form.nickName) }}</div>
        <span class="avatar-tip">
          {{ uploading ? '上传中...' : '点击更换头像' }}
        </span>
      </div>
      <input
        ref="fileInput"
        type="file"
        accept="image/*"
        hidden
        @change="onFile"
      />

      <label class="field">
        <span>昵称</span>
        <input v-model="form.nickName" maxlength="20" placeholder="怎么称呼你" />
      </label>

      <label class="field">
        <span>城市</span>
        <input v-model="form.city" maxlength="20" placeholder="常去的城市" />
      </label>

      <label class="field">
        <span>简介</span>
        <textarea
          v-model="form.introduce"
          maxlength="100"
          rows="3"
          placeholder="介绍一下自己，比如爱吃什么"
        />
      </label>

      <div class="field">
        <span>性别</span>
        <div class="gender-group">
          <button
            v-for="item in genders"
            :key="item.label"
            type="button"
            :class="{ on: form.gender === item.value }"
            @click="form.gender = item.value"
          >
            {{ item.label }}
          </button>
        </div>
      </div>

      <label class="field">
        <span>生日</span>
        <input v-model="form.birthday" type="date" />
      </label>

      <button class="save-btn" :disabled="saving" @click="save">
        {{ saving ? '保存中...' : '保存' }}
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { getUser, setUser } from '../session'
import { assetUrl } from '../utils'

const router = useRouter()
const fileInput = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const saving = ref(false)

const form = reactive({
  nickName: '',
  icon: '',
  city: '',
  introduce: '',
  gender: undefined as boolean | undefined,
  birthday: '',
})

const genders = [
  { label: '男', value: true },
  { label: '女', value: false },
  { label: '保密', value: undefined },
]

function initial(name?: string) {
  return (name || '拾').slice(0, 1)
}

/** 选图后直接走上传接口，拿到 URL 先预览 */
async function onFile(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) return
  uploading.value = true
  try {
    form.icon = await userApi.uploadImage(file)
    ElMessage.success('头像已上传')
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (!form.nickName.trim()) {
    ElMessage.warning('昵称不能为空')
    return
  }
  saving.value = true
  try {
    const updated = await userApi.updateProfile({
      nickName: form.nickName.trim(),
      icon: form.icon || undefined,
      city: form.city.trim() || undefined,
      introduce: form.introduce.trim() || undefined,
      gender: form.gender,
      birthday: form.birthday || undefined,
    })
    setUser(updated)
    ElMessage.success('资料已更新')
    router.back()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  const me = getUser()
  if (!me) {
    router.replace('/login')
    return
  }
  const info = await userApi.userInfo(me.id).catch(() => null)
  form.nickName = me.nickName || info?.nickName || ''
  form.icon = me.icon || info?.icon || ''
  form.city = info?.city || ''
  form.introduce = info?.introduce || ''
  form.gender = info?.gender
  form.birthday = info?.birthday ? String(info.birthday).slice(0, 10) : ''
})
</script>
