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
      <h1>写探店笔记</h1>
      <span style="width: 34px" />
    </div>

    <div class="edit-card">
      <div class="field">
        <span>关联店铺</span>
        <div class="shop-row">
          <el-select v-model="form.shopId" placeholder="选择店铺" style="flex: 1">
            <el-option
              v-for="shop in shops"
              :key="shop.id"
              :label="shop.name"
              :value="shop.id"
            />
          </el-select>
          <button type="button" class="ai-write-btn" @click="aiDialog = true">
            ✨ AI 帮我写
          </button>
        </div>
      </div>

      <label class="field">
        <span>标题</span>
        <input
          v-model="form.title"
          maxlength="40"
          placeholder="一句话说清楚这家店好在哪"
        />
      </label>

      <label class="field">
        <span>正文</span>
        <textarea
          v-model="form.content"
          rows="10"
          maxlength="2000"
          placeholder="味道、环境、服务、人均，想到什么写什么"
        />
      </label>

      <div class="field">
        <span>图片</span>
        <el-upload :show-file-list="false" :http-request="upload" accept="image/*">
          <button type="button" class="upload-btn">+ 上传图片</button>
        </el-upload>
        <div v-if="imageList.length" class="blog-images">
          <el-image
            v-for="(url, index) in imageList"
            :key="index"
            :src="url"
            fit="cover"
          />
        </div>
      </div>

      <button class="save-btn" :disabled="saving" @click="save">
        {{ saving ? '发布中...' : '发布笔记' }}
      </button>
    </div>

    <!-- AI 生成对话 -->
    <el-dialog v-model="aiDialog" title="AI 生成探店笔记" width="90%">
      <div class="field">
        <span>关键词</span>
        <input v-model="aiKeywords" placeholder="例如：火锅, 聚餐, 性价比" />
      </div>
      <div class="field">
        <span>语气</span>
        <div class="gender-group">
          <button
            v-for="tone in tones"
            :key="tone"
            type="button"
            :class="{ on: aiTone === tone }"
            @click="aiTone = tone"
          >
            {{ tone }}
          </button>
        </div>
      </div>
      <div v-if="aiStatus" class="muted" style="margin-top: 8px">{{ aiStatus }}</div>
      <template #footer>
        <el-button @click="aiDialog = false">取消</el-button>
        <el-button type="primary" :loading="aiLoading" @click="generate">
          生成并填入
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '../api/user'
import { assetUrl } from '../utils'
import type { Shop } from '../types'

const router = useRouter()
const shops = ref<Shop[]>([])
const saving = ref(false)
const tones = ['活泼', '专业', '文艺']

const form = reactive({
  shopId: undefined as number | undefined,
  title: '',
  content: '',
  images: '',
})

const imageList = computed(() =>
  form.images
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
    .map(assetUrl),
)

const aiDialog = ref(false)
const aiKeywords = ref('')
const aiTone = ref('活泼')
const aiLoading = ref(false)
const aiStatus = ref('')

async function upload(options: { file: File }) {
  try {
    const url = await userApi.uploadImage(options.file)
    form.images = form.images ? `${form.images},${url}` : url
    ElMessage.success('上传成功')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function generate() {
  if (!form.shopId) {
    ElMessage.warning('请先选择关联店铺')
    return
  }
  const keywords = aiKeywords.value
    .split(/[,，、]/)
    .map((item) => item.trim())
    .filter(Boolean)
  if (!keywords.length) {
    ElMessage.warning('请至少填一个关键词')
    return
  }

  aiLoading.value = true
  aiStatus.value = '已提交生成任务，等待模型返回...'
  try {
    const taskId = await userApi.aiGenerate(form.shopId, keywords, aiTone.value)
    const result = await pollTask(taskId)
    const parsed = JSON.parse(result) as {
      title?: string
      content?: string
      tags?: string[]
    }
    if (parsed.title) form.title = parsed.title
    if (parsed.content) form.content = parsed.content
    aiStatus.value = '生成完成，已填入标题和正文'
    ElMessage.success('AI 生成完成')
    aiDialog.value = false
  } catch (e) {
    aiStatus.value = ''
    ElMessage.error((e as Error).message)
  } finally {
    aiLoading.value = false
  }
}

/** 任务在 Java 侧排队，Python 异步消费；这里每秒查一次 */
async function pollTask(taskId: number | string): Promise<string> {
  for (let i = 0; i < 60; i += 1) {
    const task = await userApi.aiTask(taskId)
    if (task.status === 2) {
      if (!task.resultText) throw new Error('AI 没有返回内容')
      return task.resultText
    }
    if (task.status === 3) {
      throw new Error(task.errorMsg || 'AI 生成失败')
    }
    aiStatus.value = `生成中...（${i + 1}s）`
    await new Promise((resolve) => setTimeout(resolve, 1000))
  }
  throw new Error('AI 生成超时，请稍后重试')
}

async function save() {
  if (!form.shopId) {
    ElMessage.warning('请选择关联店铺')
    return
  }
  if (!form.title.trim() || !form.content.trim()) {
    ElMessage.warning('标题和正文不能为空')
    return
  }
  saving.value = true
  try {
    const id = await userApi.saveBlog({
      shopId: form.shopId,
      title: form.title.trim(),
      content: form.content.trim(),
      images: form.images,
    })
    ElMessage.success('发布成功')
    router.push(`/blog/${id}`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  try {
    shops.value = await userApi.shopsByName('', 1)
    if (shops.value.length) {
      form.shopId = shops.value[0].id
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
})
</script>
