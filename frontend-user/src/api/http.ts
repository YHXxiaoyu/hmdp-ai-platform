import axios, { type AxiosRequestConfig } from 'axios'
import type { Result } from '../types'

const http = axios.create({
  baseURL: '/api',
  timeout: 30000,
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('user_token')
  if (token) {
    config.headers.Authorization = token
  }
  return config
})

http.interceptors.response.use(
  (resp) => {
    const body = resp.data as Result<unknown>
    if (body && body.success === false) {
      return Promise.reject(new Error(body.errorMsg || '请求失败'))
    }
    return body
  },
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('user_token')
      localStorage.removeItem('user_info')
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    const message =
      error.response?.data?.errorMsg || error.message || '网络异常，请稍后重试'
    return Promise.reject(new Error(message))
  },
)

export async function get<T>(
  url: string,
  params?: Record<string, unknown>,
  config?: AxiosRequestConfig,
): Promise<T> {
  const body = (await http.get(url, { params, ...config })) as unknown as Result<T>
  return body.data
}

export async function getPage<T>(
  url: string,
  params?: Record<string, unknown>,
): Promise<{ list: T[]; total: number }> {
  const body = (await http.get(url, { params })) as unknown as Result<T[]>
  return { list: body.data ?? [], total: body.total ?? (body.data?.length ?? 0) }
}

export async function post<T>(
  url: string,
  data?: unknown,
  params?: Record<string, unknown>,
): Promise<T> {
  const body = (await http.post(url, data, { params })) as unknown as Result<T>
  return body.data
}

export async function put<T>(
  url: string,
  params?: Record<string, unknown>,
  data?: unknown,
): Promise<T> {
  const body = (await http.put(url, data, { params })) as unknown as Result<T>
  return body.data
}

export async function del<T>(url: string): Promise<T> {
  const body = (await http.delete(url)) as unknown as Result<T>
  return body.data
}

export { http }
