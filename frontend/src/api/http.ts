import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { toast } from '@/composables/useToast'
import { isMockMode } from '@/utils/storage'
import { session } from './session'
import type { ApiEnvelope, FieldError, GuestSession } from './types'

declare module 'axios' {
  interface AxiosRequestConfig {
    /** Also attach X-Guest-Token alongside the JWT (used by /guest/claim). */
    withGuest?: boolean
    /** Do not attach any credentials. */
    anonymous?: boolean
    silent?: boolean
    retried?: boolean
  }
}

export class ApiError extends Error {
  constructor(
    public code: number,
    message: string,
    public status = 0,
    public errors: FieldError[] = [],
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 20000,
  headers: { 'Content-Type': 'application/json; charset=utf-8' },
})

if (isMockMode()) {
  http.defaults.adapter = async (config) => {
    const { mockAdapter } = await import('./mock')
    return mockAdapter(config)
  }
}

let onUnauthorized: () => void = () => {}
export function setUnauthorizedHandler(handler: () => void): void {
  onUnauthorized = handler
}

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (config.anonymous) return config
  const jwt = session.accessToken
  const guest = session.guestToken
  config.headers.delete('Authorization')
  config.headers.delete('X-Guest-Token')
  if (jwt) config.headers.set('Authorization', `Bearer ${jwt}`)
  if (guest && (!jwt || config.withGuest)) config.headers.set('X-Guest-Token', guest)
  return config
})

let guestPending: Promise<string> | null = null

export async function ensureGuestSession(): Promise<void> {
  if (session.accessToken || session.guestToken) return
  guestPending ??= request<GuestSession>({ method: 'POST', url: '/guest/session', anonymous: true })
    .then((data) => {
      session.guestToken = data.guestToken
      return data.guestToken
    })
    .finally(() => {
      guestPending = null
    })
  await guestPending
}

const STATUS_TEXT: Record<number, string> = {
  400: '请求参数有误',
  401: '请先登录',
  403: '无权访问该资源',
  404: '资源不存在',
  409: '数据冲突',
  422: '该专项暂不支持',
  429: '请求过于频繁，请稍后再试',
  500: '服务器内部错误',
  502: '无法连接后端服务',
  503: '后端服务暂不可用',
  504: '后端服务响应超时',
}

function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (error instanceof AxiosError) {
    const status = error.response?.status ?? 0
    const body = error.response?.data as Partial<ApiEnvelope<{ errors?: FieldError[] } | null>> | undefined
    if (body && typeof body === 'object' && typeof body.code === 'number') {
      return new ApiError(body.code, body.message || STATUS_TEXT[status] || '请求失败', status, body.data?.errors ?? [])
    }
    if (!status) {
      return new ApiError(-1, error.code === 'ECONNABORTED' ? '请求超时，请稍后再试' : '网络异常，无法连接后端服务')
    }
    return new ApiError(status, STATUS_TEXT[status] ?? `请求失败（${status}）`, status)
  }
  return new ApiError(-1, '请求失败')
}

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    const response = await http.request<ApiEnvelope<T>>(config)
    const body = response.data
    if (!body || typeof body !== 'object' || typeof body.code !== 'number') {
      throw new ApiError(-1, '接口返回格式异常，请检查后端服务', response.status)
    }
    if (body.code !== 0) {
      const data = body.data as { errors?: FieldError[] } | null
      throw new ApiError(body.code, body.message || '请求失败', response.status, data?.errors ?? [])
    }
    return body.data
  } catch (raw) {
    const err = toApiError(raw)
    if (err.code === 40103 && !config.retried && !config.anonymous) {
      session.guestToken = null
      if (!session.accessToken) await ensureGuestSession()
      return request<T>({ ...config, retried: true })
    }
    if (err.code === 40101) {
      session.accessToken = null
      onUnauthorized()
    }
    if (!config.silent) {
      const detail = err.errors.map((e) => e.reason).join('；')
      toast(detail ? `${err.message}：${detail}` : err.message, 'error')
    }
    throw err
  }
}
