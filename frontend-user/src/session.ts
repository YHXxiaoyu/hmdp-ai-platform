import type { UserInfo } from './types'

const TOKEN_KEY = 'user_token'
const USER_KEY = 'user_info'
const THREAD_KEY = 'ai_thread_id'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function getUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

export function setUser(user: UserInfo): void {
  localStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function getThreadId(): string {
  let threadId = localStorage.getItem(THREAD_KEY)
  if (!threadId) {
    threadId = crypto.randomUUID()
    localStorage.setItem(THREAD_KEY, threadId)
  }
  return threadId
}

export function resetThread(): string {
  const threadId = crypto.randomUUID()
  localStorage.setItem(THREAD_KEY, threadId)
  return threadId
}

export function clearSession(): void {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
  localStorage.removeItem(THREAD_KEY)
}
