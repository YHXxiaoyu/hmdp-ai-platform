import { getToken } from '../session'

export interface ChatEvent {
  event: string
  data: string
}

/**
 * 调 Java 的 SSE 接口。
 *
 * 为什么不用 EventSource：
 * - EventSource 只支持 GET，而 /ai/chat 是 POST + JSON body
 * - 这里用 fetch 读 ReadableStream，手动按 \n\n 切事件
 */
export async function streamChat(
  threadId: string,
  message: string,
  shopId: number | undefined,
  onEvent: (event: ChatEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  const token = getToken()
  const resp = await fetch('/api/ai/chat', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: token } : {}),
    },
    body: JSON.stringify({ threadId, message, shopId }),
    signal,
  })

  if (!resp.ok) {
    throw new Error(`AI 服务暂不可用（${resp.status}）`)
  }
  const reader = resp.body?.getReader()
  if (!reader) {
    throw new Error('当前浏览器不支持流式响应')
  }

  const decoder = new TextDecoder()
  let buffer = ''

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let index = buffer.indexOf('\n\n')
    while (index >= 0) {
      const raw = buffer.slice(0, index)
      buffer = buffer.slice(index + 2)

      let event = 'message'
      let data = ''
      for (const line of raw.split('\n')) {
        if (line.startsWith('event:')) {
          event = line.slice(6).trim()
        } else if (line.startsWith('data:')) {
          data += line.slice(5).trimStart()
        }
      }

      // Java 透传 Python 的字符串 data 时可能是 JSON 编码过的
      if (data.startsWith('"') && data.endsWith('"')) {
        try {
          data = JSON.parse(data) as string
        } catch {
          // 解析失败就按原样展示
        }
      }
      if (data || event === 'done') {
        onEvent({ event, data })
      }

      index = buffer.indexOf('\n\n')
    }
  }
}
