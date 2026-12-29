import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { session } from './session'

declare module 'axios' {
  interface AxiosRequestConfig {
    /** 不附带任何凭证（登录接口） */
    anonymous?: boolean
    /** 不弹出错误提示 */
    silent?: boolean
  }
}

export interface FieldError {
  field: string
  reason: string
}

interface ApiEnvelope<T> {
  code: number | string
  message: string
  data: T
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

let onUnauthorized: () => void = () => {}
export function setUnauthorizedHandler(handler: () => void): void {
  onUnauthorized = handler
}

let onAccountDisabled: () => void = () => {}
/** 账号被封禁/停用时调用：清理登录态并跳转登录页。 */
export function setAccountDisabledHandler(handler: () => void): void {
  onAccountDisabled = handler
}

/** 仅凭后端独立业务码 40303（或字符串码 ACCOUNT_DISABLED）判定账号被禁用。 */
export function isAccountDisabledError(code: unknown): boolean {
  if (code === 40303) return true
  return typeof code === 'string' && (code.trim() === '40303' || code.trim().toUpperCase() === 'ACCOUNT_DISABLED')
}

let disabling = false
function handleAccountDisabled(): void {
  session.accessToken = null
  if (disabling) return
  disabling = true
  try {
    onAccountDisabled()
  } finally {
    setTimeout(() => {
      disabling = false
    }, 1500)
  }
}

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  config.headers.delete('Authorization')
  if (config.anonymous) return config
  const jwt = session.accessToken
  if (jwt) config.headers.set('Authorization', `Bearer ${jwt}`)
  return config
})

const STATUS_TEXT: Record<number, string> = {
  400: '请求参数有误',
  401: '请先登录',
  403: '无权访问该资源',
  404: '资源不存在',
  409: '数据冲突',
  422: '该操作暂不支持',
  429: '请求过于频繁，请稍后再试',
  500: '服务器内部错误',
  502: '无法连接后端服务',
  503: '系统维护中，请稍后再试',
  504: '后端服务响应超时',
}

function friendlyStatusMessage(status: number, message: unknown): string | null {
  if (status !== 429 && status !== 503) return null
  const text = typeof message === 'string' ? message.trim() : ''
  return text || STATUS_TEXT[status]
}

function normalizeCode(code: unknown, status: number): number {
  if (typeof code === 'number') return code
  if (typeof code === 'string') {
    const raw = code.trim()
    if (raw.toUpperCase() === 'ACCOUNT_DISABLED') return 40303
    if (/^\d+$/.test(raw)) return Number(raw)
  }
  return status
}

function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (error instanceof AxiosError) {
    const status = error.response?.status ?? 0
    const body = error.response?.data as Partial<ApiEnvelope<{ errors?: FieldError[] } | null>> | undefined
    if (body && typeof body === 'object' && (typeof body.code === 'number' || typeof body.code === 'string')) {
      return new ApiError(normalizeCode(body.code, status), friendlyStatusMessage(status, body.message) || body.message || STATUS_TEXT[status] || '请求失败', status, body.data?.errors ?? [])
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
    if (!body || typeof body !== 'object' || (typeof body.code !== 'number' && typeof body.code !== 'string')) {
      throw new ApiError(-1, '接口返回格式异常，请检查后端服务', response.status)
    }
    const code = normalizeCode(body.code, response.status)
    if (code !== 0) {
      const data = body.data as { errors?: FieldError[] } | null
      throw new ApiError(code, friendlyStatusMessage(response.status, body.message) || body.message || '请求失败', response.status, data?.errors ?? [])
    }
    return body.data
  } catch (raw) {
    const err = toApiError(raw)
    const disabled = !config.anonymous && isAccountDisabledError(err.code)
    if (disabled) {
      handleAccountDisabled()
    } else if (err.code === 40101 && !config.anonymous) {
      session.accessToken = null
      onUnauthorized()
    }
    if (!config.silent && !disabled) {
      const detail = err.errors.map((e) => e.reason).join('；')
      ElMessage.error(detail ? `${err.message}：${detail}` : err.message)
    }
    throw err
  }
}
