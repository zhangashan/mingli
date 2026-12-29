import { request } from './http'
import { toPageData, type PageData, type PageQuery } from './quota'
import { FEEDBACK_MOCK_ENABLED } from './feedbackMockFlag'
import { feedbackMock } from './mock/feedbackMock'

export type FeedbackType = 'SUGGESTION' | 'BUG' | 'OTHER'
export type FeedbackStatus = 'NEW' | 'HANDLED'

export const FEEDBACK_TYPE_NAMES: Record<FeedbackType, string> = { SUGGESTION: '建议', BUG: '问题', OTHER: '其他' }
export const FEEDBACK_STATUS_NAMES: Record<FeedbackStatus, string> = { NEW: '未处理', HANDLED: '已处理' }

/** 内部备注长度上限（前端限制 500 字） */
export const FEEDBACK_NOTE_MAX = 500

/** 推测，待契约 */
export interface Feedback {
  id: number
  /** 登录用户 ID；游客为 null（推测，待契约） */
  userId: number | null
  username?: string | null
  nickname?: string | null
  /** 游客设备号（推测，待契约） */
  deviceId?: string | null
  type: FeedbackType
  content: string
  contact: string | null
  status: FeedbackStatus
  /** 内部备注。契约指定字段名为下划线写法 admin_note */
  admin_note: string | null
  createdAt: string
  handledAt: string | null
}

/** PUT 请求体。字段名按契约使用 admin_note */
export interface FeedbackUpdate {
  status?: FeedbackStatus
  admin_note?: string
}

export interface FeedbackQuery extends PageQuery {
  status?: '' | FeedbackStatus
  type?: '' | FeedbackType
  keyword?: string
  /** 时间段开始，YYYY-MM-DD（参数名暂定 from，待确认） */
  from?: string
  /** 时间段结束，YYYY-MM-DD（参数名暂定 to，待确认） */
  to?: string
}

const BASE = '/admin/feedback'

function clean(params: FeedbackQuery): Record<string, unknown> {
  const out: Record<string, unknown> = { page: params.page, size: params.size }
  for (const k of ['status', 'type', 'keyword', 'from', 'to'] as const) {
    const v = params[k]
    if (v) out[k] = v
  }
  return out
}

export const feedbackApi = {
  list: (params: FeedbackQuery): Promise<PageData<Feedback>> =>
    FEEDBACK_MOCK_ENABLED
      ? feedbackMock.list(params)
      : request<unknown>({ method: 'GET', url: BASE, params: clean(params) }).then((r) => toPageData<Feedback>(r, params.page, params.size)),
  get: (id: number): Promise<Feedback> =>
    FEEDBACK_MOCK_ENABLED ? feedbackMock.get(id) : request<Feedback>({ method: 'GET', url: BASE + '/' + id }),
  update: (id: number, data: FeedbackUpdate): Promise<Feedback> =>
    FEEDBACK_MOCK_ENABLED ? feedbackMock.update(id, data) : request<Feedback>({ method: 'PUT', url: BASE + '/' + id, data }),
  /**
   * 未处理数（侧边栏角标）。契约没有单独的计数接口，先用 GET /admin/feedback?status=NEW&size=1 取 total。
   * 待确认：后端可能会另给一个 count 接口。
   */
  newCount: async (): Promise<number> => {
    const res = await feedbackApi.list({ status: 'NEW', page: 0, size: 1 })
    return res.total
  },
}

/** 游客设备号脱敏：保留前 4 位和后 4 位 */
export function maskDevice(d: string | null | undefined): string {
  if (!d) return ''
  if (d.length <= 8) return d.slice(0, 2) + '****'
  return d.slice(0, 4) + '****' + d.slice(-4)
}

/** 用户列文字：登录用户显示昵称或用户名；游客显示「游客」加脱敏设备号 */
export function feedbackUserLabel(f: Pick<Feedback, 'userId' | 'username' | 'nickname' | 'deviceId'>): string {
  if (f.userId != null) return f.nickname || f.username || '用户 #' + f.userId
  const m = maskDevice(f.deviceId)
  return m ? '游客 ' + m : '游客'
}

/** 内容摘要：前 50 字，超出加省略号（按 Unicode 字符计） */
export function feedbackSummary(content: string, max = 50): string {
  const chars = [...(content || '').replace(/\s+/g, ' ').trim()]
  return chars.length > max ? chars.slice(0, max).join('') + '…' : chars.join('')
}
