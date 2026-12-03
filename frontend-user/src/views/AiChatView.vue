<template>
  <div>
    <div style="display: flex; align-items: center; justify-content: space-between">
      <div class="page-title" style="margin-bottom: 0">
        AI 客服
        <el-tag v-if="shopId" size="small" style="margin-left: 8px">
          当前店铺 {{ shopId }}
        </el-tag>
      </div>
      <el-button link type="primary" @click="reset">开启新对话</el-button>
    </div>

    <div class="card" style="margin-top: 12px">
      <div ref="chatBox" class="chat-box">
        <div v-for="(message, index) in messages" :key="index" class="chat-msg" :class="message.role">
          <div class="chat-bubble">{{ message.text || '...' }}</div>
        </div>
        <el-empty
          v-if="!messages.length"
          description="问我店铺、优惠券、营业时间或预约问题"
          :image-size="70"
        />
      </div>

      <div style="display: flex; gap: 8px; margin-top: 12px">
        <el-input
          v-model="input"
          placeholder="输入问题，Enter 发送"
          :disabled="streaming"
          @keyup.enter="send"
        />
        <el-button v-if="!streaming" type="primary" @click="send">发送</el-button>
        <el-button v-else @click="stop">停止</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { streamChat } from '../api/chat'
import { userApi } from '../api/user'
import { getThreadId, resetThread } from '../session'

interface Message {
  role: 'user' | 'ai'
  text: string
}

const route = useRoute()
const chatBox = ref<HTMLElement | null>(null)
const messages = ref<Message[]>([])
const input = ref('')
const streaming = ref(false)
const threadId = ref(getThreadId())
const shopId = route.query.shopId ? Number(route.query.shopId) : undefined
let controller: AbortController | null = null

async function scrollToBottom() {
  await nextTick()
  if (chatBox.value) {
    chatBox.value.scrollTop = chatBox.value.scrollHeight
  }
}

async function loadHistory() {
  try {
    const history = await userApi.aiHistory(threadId.value)
    const restored: Message[] = []
    for (const item of history || []) {
      const role = String(item.type ?? item.role ?? '')
      const content = item.content ?? item.text
      if (content == null) continue
      restored.push({
        role: role === 'human' || role === 'user' ? 'user' : 'ai',
        text: String(content),
      })
    }
    messages.value = restored
    await scrollToBottom()
  } catch {
    // 新会话没有历史，忽略
  }
}

async function send() {
  const text = input.value.trim()
  if (!text || streaming.value) return
  input.value = ''
  messages.value.push({ role: 'user', text })
  const aiMessage: Message = { role: 'ai', text: '' }
  messages.value.push(aiMessage)
  streaming.value = true
  controller = new AbortController()
  await scrollToBottom()

  let received = false
  try {
    await streamChat(
      threadId.value,
      text,
      shopId,
      (event) => {
        if (event.event === 'message') {
          received = true
          aiMessage.text += event.data
        } else if (event.event === 'error') {
          aiMessage.text = event.data || 'AI 服务暂时不可用'
        }
        void scrollToBottom()
      },
      controller.signal,
    )
    if (!received && !aiMessage.text) {
      aiMessage.text = 'AI 没有返回内容，请稍后再试'
    }
  } catch (e) {
    if ((e as Error).name !== 'AbortError') {
      aiMessage.text = (e as Error).message
      ElMessage.error((e as Error).message)
    }
  } finally {
    streaming.value = false
    controller = null
    await scrollToBottom()
  }
}

function stop() {
  controller?.abort()
  streaming.value = false
}

function reset() {
  threadId.value = resetThread()
  messages.value = []
}

onMounted(loadHistory)
</script>
