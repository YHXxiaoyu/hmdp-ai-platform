<template>
  <div class="chat-page">
    <div class="chat-head">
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
      <div class="chat-title">
        AI 客服
        <span v-if="shopName" class="chat-shop">{{ shopName }}</span>
      </div>
      <button class="chat-reset" @click="reset">新对话</button>
    </div>

    <div ref="chatBox" class="chat-scroll">
      <!-- 空会话：引导问题 -->
      <div v-if="!messages.length" class="chat-intro">
        <div class="ai-orb">✦</div>
        <h2>有什么可以帮你？</h2>
        <p>可以问店铺、优惠券、营业时间或预约</p>
        <div class="quick-asks">
          <button v-for="question in quickAsks" :key="question" @click="ask(question)">
            {{ question }}
          </button>
        </div>
      </div>

      <div
        v-for="(message, index) in messages"
        :key="index"
        class="bubble-row"
        :class="message.role"
      >
        <span v-if="message.role === 'ai'" class="bubble-avatar">✦</span>
        <div class="bubble">{{ message.text || '正在思考...' }}</div>
      </div>
    </div>

    <div class="chat-input-bar">
      <input
        v-model="input"
        placeholder="问问 AI..."
        :disabled="streaming"
        @keyup.enter="send"
      />
      <button v-if="!streaming" class="send-btn" @click="send">发送</button>
      <button v-else class="send-btn stop" @click="stop">停止</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { streamChat } from '../api/chat'
import { userApi } from '../api/user'
import { getThreadId, resetThread } from '../session'

interface Message {
  role: 'user' | 'ai'
  text: string
}

const route = useRoute()
const router = useRouter()
const chatBox = ref<HTMLElement | null>(null)
const messages = ref<Message[]>([])
const input = ref('')
const streaming = ref(false)
const threadId = ref(getThreadId())
const shopId = route.query.shopId ? Number(route.query.shopId) : undefined
const shopName = route.query.shopName ? String(route.query.shopName) : ''
let controller: AbortController | null = null

const quickAsks = [
  '附近有什么好吃的火锅？',
  '这家店有什么优惠券？',
  '营业时间和地址是什么？',
  '怎么预约到店？',
]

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

async function ask(question: string) {
  input.value = question
  await send()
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
