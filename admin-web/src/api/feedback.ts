import { request } from './http'
import { toPageData, type PageData, type PageQuery } from './quota'

export type FeedbackType = 'SUGGESTION' | 'BUG' | 'OTHER'
export type FeedbackStatus = 'NEW' | 'HANDLED'

export const FEEDBACK_TYPE_NAMES: Record<FeedbackType, string> = { SUGGESTION: '建议', BUG: '问题', OTHER: '其他' }
export const FEEDBACK_STATUS_NAMES: Record<FeedbackStatus, string> = { NEW: '未处理', HANDLED: '已处理' }

/** 内部备注长度上限：1148115 契约第 8 节为最多 1000 字 */
export const FEEDBACK_NOTE_MAX = 1000

/** 后台留言，字段按 1148115 契约第 8 节 */
export interface Feedback {
  id: number
  /** 登录用户 ID；游客为 null */
  userId: number | null
  /** 登录用户为用户名；游客为「游客」+ 脱敏设备号（前 3 位 + *** + 后 3 位），由后端生成 */
  submitter: string
  type: FeedbackType
  content: string
  contact: string | null
  status: FeedbackStatus
  /** 内部备注 */
  adminNote: string | null
  handledBy: number | null
  handledByName: string | null
  handledAt: string | null
  ip: string | null
  createdAt: string
}

/** PUT /admin/feedback/{id} 请求体 { status?, adminNote? }；adminNote 传空串表示清空 */
export interface FeedbackUpdate {
  status?: FeedbackStatus
  adminNote?: string
}

export interface FeedbackQuery extends PageQuery {
  status?: '' | FeedbackStatus
  type?: '' | FeedbackType
  /** 匹配内容、联系方式、用户名，最长 64 字符 */
  keyword?: string
  /** YYYY-MM-DD 或 ISO 日期时间，按北京时间，日期含当天 */
  from?: string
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
    request<unknown>({ method: 'GET', url: BASE, params: clean(params) }).then((r) => toPageData<Feedback>(r, params.page, params.size)),
  get: (id: number): Promise<Feedback> => request<Feedback>({ method: 'GET', url: BASE + '/' + id }),
  update: (id: number, data: FeedbackUpdate): Promise<Feedback> => request<Feedback>({ method: 'PUT', url: BASE + '/' + id, data }),
  /**
   * 未处理数（侧边栏角标）。契约没有单独的 count 接口，用 GET /admin/feedback?status=NEW&size=1 取 total。
   */
  newCount: async (): Promise<number> => {
    const res = await feedbackApi.list({ status: 'NEW', page: 0, size: 1 })
    return res.total
  },
}

/** 用户列：直接使用后端返回的 submitter */
export function feedbackUserLabel(f: Pick<Feedback, 'submitter' | 'userId'>): string {
  return f.submitter || (f.userId != null ? '用户 #' + f.userId : '游客')
}

/** 内容摘要：前 50 字，超出加省略号（按 Unicode 字符计） */
export function feedbackSummary(content: string, max = 50): string {
  const chars = [...(content || '').replace(/\s+/g, ' ').trim()]
  return chars.length > max ? chars.slice(0, max).join('') + '…' : chars.join('')
}
