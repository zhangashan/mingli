import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { toast } from '@/composables/useToast'
import { getOrCreateDeviceId } from '@/utils/device'
import { MODULE_DISABLED_CODE, MODULE_DISABLED_TEXT, moduleOfApi, moduleOfMessage, moduleOfReadingBody, type ModuleKey } from '@/utils/modules'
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
    /** 同一八字结果内的续看凭证；新提交不带。 */
    readingPass?: string | null
    /** 接收响应头中的续看凭证。 */
    onReadingPass?: (pass: string) => void
  }
}

export const PROFILE_LIMIT_CODE = 40904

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

// Mock 仅在开发环境可用；生产构建中 import.meta.env.DEV 为 false，整个分支连同 ./mock 动态导入都会被移除
if (import.meta.env.DEV && isMockMode()) {
  http.defaults.adapter = async (config) => {
    const { mockAdapter } = await import('./mock')
    return mockAdapter(config)
  }
}

let onUnauthorized: () => void = () => {}
export function setUnauthorizedHandler(handler: () => void): void {
  onUnauthorized = handler
}

export const ACCOUNT_CANCELLED_CODE = 40307
let onAccountDisabled: (cancelled?: boolean) => void = () => {}
/** 账号被封禁/停用时调用：清理登录态并跳转登录页。 */
export function setAccountDisabledHandler(handler: (cancelled?: boolean) => void): void {
  onAccountDisabled = handler
}

/**
 * 判断是否为「账号已被禁用」错误：仅凭后端独立业务码 40303（或精确字符串码 ACCOUNT_DISABLED）判定。
 * 不对 40301 做任何文案匹配——40301 也用于「无权访问该资源」「不能禁用或变更管理员账号状态」等普通无权限场景。
 */
export function isAccountDisabledError(code: unknown): boolean {
  if (code === 40303) return true
  return typeof code === 'string' && (code.trim() === '40303' || code.trim().toUpperCase() === 'ACCOUNT_DISABLED')
}

let disabling = false
function handleAccountDisabled(cancelled = false): void {
  session.accessToken = null
  if (disabling) return
  disabling = true
  try {
    onAccountDisabled(cancelled)
  } finally {
    // 并发请求同时返回封禁时只处理一次，避免重复提示与重复跳转
    setTimeout(() => {
      disabling = false
    }, 1500)
  }
}

export type QuotaOwner = 'USER' | 'GUEST'
const QUOTA_ERRORS: Record<number, QuotaOwner> = { 40304: 'USER', 40305: 'GUEST' }
export function quotaExhaustedOwner(code: number): QuotaOwner | null {
  return QUOTA_ERRORS[code] ?? null
}
export interface ModuleDisabledEvent { module: ModuleKey | null; url: string; method: string; silent: boolean }
let onModuleDisabled: ((e: ModuleDisabledEvent) => void) | null = null
export function setModuleDisabledHandler(handler: (e: ModuleDisabledEvent) => void): void {
  onModuleDisabled = handler
}
const TOPIC_HIDDEN_TEXT = '该占问事项暂未开放'
/** 40306 的 data 若带 module，优先采用后端给出的板块。 */
const moduleHints = new WeakMap<ApiError, ModuleKey | null>()
function withModuleHint(err: ApiError, data: unknown): ApiError {
  if (err.code === MODULE_DISABLED_CODE) moduleHints.set(err, moduleOfApi('', data))
  return err
}

interface QuotaHandlers {
  remaining: (left: number) => void
  exhausted: (owner: QuotaOwner) => void
}
let quotaHandlers: QuotaHandlers | null = null
export function setQuotaHandlers(handlers: QuotaHandlers): void {
  quotaHandlers = handlers
}

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  config.headers.set('X-Device-Id', getOrCreateDeviceId())
  if (config.readingPass) config.headers.set('X-Reading-Pass', config.readingPass)
  else config.headers.delete('X-Reading-Pass')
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
  502: '服务暂时不可用，请稍后再试',
  503: '系统维护中，请稍后再试',
  504: '服务响应超时，请稍后再试',
}

/** 429 / 503 使用友好兜底文案；后端返回了具体 message 时优先展示后端文案。 */
function friendlyStatusMessage(status: number, message: unknown): string | null {
  if (status !== 429 && status !== 503) return null
  const text = typeof message === 'string' ? message.trim() : ''
  return text || STATUS_TEXT[status]
}

function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (error instanceof AxiosError) {
    const status = error.response?.status ?? 0
    const body = error.response?.data as Partial<ApiEnvelope<{ errors?: FieldError[] } | null>> | undefined
    if (body && typeof body === 'object' && typeof body.code === 'number') {
      return withModuleHint(new ApiError(body.code, friendlyStatusMessage(status, body.message) || body.message || STATUS_TEXT[status] || '请求失败', status, body.data?.errors ?? []), body.data)
    }
    // 兼容字符串业务码：'40303' 归一为 40303，'ACCOUNT_DISABLED' 归一为封禁码 40303
    if (body && typeof body === 'object' && typeof body.code === 'string') {
      const raw = (body.code as string).trim()
      const numeric = raw.toUpperCase() === 'ACCOUNT_DISABLED' ? 40303 : raw.toUpperCase() === 'MODULE_DISABLED' ? MODULE_DISABLED_CODE : /^\d+$/.test(raw) ? Number(raw) : status
      return withModuleHint(new ApiError(numeric, friendlyStatusMessage(status, body.message) || body.message || STATUS_TEXT[status] || '请求失败', status, body.data?.errors ?? []), body.data)
    }
    if (!status) {
      return new ApiError(-1, error.code === 'ECONNABORTED' ? '请求超时，请稍后再试' : '网络异常，请检查网络后重试')
    }
    return new ApiError(status, STATUS_TEXT[status] ?? `请求失败（${status}）`, status)
  }
  return new ApiError(-1, '请求失败')
}

/** 文件下载：成功时把二进制响应包装成统一结构，失败时还原 JSON 错误，复用同一套处理。 */
async function send<T>(config: AxiosRequestConfig, file?: (blob: Blob, headers: Record<string, unknown>) => T) {
  if (!file) return http.request<ApiEnvelope<T>>(config)
  const parse = async (blob: Blob) => {
    try { return JSON.parse(await blob.text()) } catch { return null }
  }
  try {
    const response = await http.request<Blob>({ ...config, responseType: 'blob' })
    const blob = response.data
    const data = blob.type.startsWith('application/pdf')
      ? { code: 0, message: 'ok', data: file(blob, response.headers as Record<string, unknown>) }
      : await parse(blob)
    return { ...response, data: data as ApiEnvelope<T> }
  } catch (e) {
    if (e instanceof AxiosError && e.response?.data instanceof Blob) e.response.data = await parse(e.response.data)
    throw e
  }
}

export function download<T>(config: AxiosRequestConfig, file: (blob: Blob, headers: Record<string, unknown>) => T): Promise<T> {
  return request<T>(config, file)
}

export async function request<T>(config: AxiosRequestConfig, file?: (blob: Blob, headers: Record<string, unknown>) => T): Promise<T> {
  try {
    const response = await send<T>(config, file)
    const body = response.data
    if (!body || typeof body !== 'object' || typeof body.code !== 'number') {
      throw new ApiError(-1, '服务暂时异常，请稍后再试', response.status)
    }
    if (body.code !== 0) {
      const data = body.data as { errors?: FieldError[] } | null
      throw withModuleHint(new ApiError(body.code, friendlyStatusMessage(response.status, body.message) || body.message || '请求失败', response.status, data?.errors ?? []), data)
    }
    const left = response.headers?.['x-quota-remaining']
    if (left != null && Number.isFinite(Number(left))) quotaHandlers?.remaining(Number(left))
    const pass = response.headers?.['x-reading-pass']
    if (typeof pass === 'string' && pass) config.onReadingPass?.(pass)
    return body.data
  } catch (raw) {
    const err = toApiError(raw)
    if (err.code === MODULE_DISABLED_CODE && err.message === TOPIC_HIDDEN_TEXT) {
      // 单个占问事项被隐藏，不封闭整个板块
      if (!config.silent) toast(err.message, 'error')
      throw err
    }
    if (err.code === MODULE_DISABLED_CODE) {
      const url = config.url ?? ''
      const module = moduleHints.get(err) ?? moduleOfMessage(err.message) ?? moduleOfApi(url, null) ?? moduleOfReadingBody(url, config.data)
      err.message = MODULE_DISABLED_TEXT
      err.errors = []
      if (onModuleDisabled) onModuleDisabled({ module, url, method: (config.method ?? 'get').toUpperCase(), silent: !!config.silent })
      else if (!config.silent) toast(MODULE_DISABLED_TEXT, 'error')
      throw err
    }
    if (err.code === 40103 && !config.retried && !config.anonymous) {
      session.guestToken = null
      if (!session.accessToken) await ensureGuestSession()
      return request<T>({ ...config, retried: true }, file)
    }
    const cancelled = err.code === ACCOUNT_CANCELLED_CODE
    if (cancelled) err.message = '该账号已注销'
    const disabled = !config.anonymous && (cancelled || isAccountDisabledError(err.code))
    if (disabled) {
      handleAccountDisabled(cancelled)
    } else if (err.code === 40101) {
      session.accessToken = null
      onUnauthorized()
    }
    const owner = quotaExhaustedOwner(err.code)
    if (owner) quotaHandlers?.exhausted(owner)
    // 档案超限由新建档案表单内联提示；上限可由后端配置，优先取后端文案中的数字
    const profileLimit = err.code === PROFILE_LIMIT_CODE
    if (profileLimit) err.message = '档案已达上限 ' + (/\d+/.exec(err.message)?.[0] ?? '200') + ' 条，请先删除不需要的档案'
    if (!config.silent && !disabled && !profileLimit && !(owner && quotaHandlers)) {
      const detail = err.errors.map((e) => e.reason).join('；')
      toast(detail ? `${err.message}：${detail}` : err.message, 'error')
    }
    throw err
  }
}
