import { ensureGuestSession, request } from './http'

export type FeedbackType = 'SUGGESTION' | 'BUG' | 'OTHER'
export type FeedbackStatus = 'NEW' | 'HANDLED'

export interface FeedbackSubmitResult { id: number; type: FeedbackType; status: FeedbackStatus; createdAt: string }
export interface MyFeedbackItem {
  id: number
  type: FeedbackType
  content: string
  contact: string | null
  status: FeedbackStatus
  createdAt: string
  handledAt: string | null
}

export const FEEDBACK_TYPE_LABEL: Record<FeedbackType, string> = { SUGGESTION: '建议', BUG: '问题反馈', OTHER: '其他' }
export const FEEDBACK_STATUS_LABEL: Record<FeedbackStatus, string> = { NEW: '待处理', HANDLED: '已处理' }

/** 按 Unicode 码点计数，与后端一致 */
export function codePointLength(s: string): number {
  let n = 0
  for (const _ of s) n++
  return n
}

export const feedbackApi = {
  async submit(body: { type: FeedbackType; content: string; contact?: string }) {
    await ensureGuestSession()
    return request<FeedbackSubmitResult>({ url: '/feedback', method: 'POST', data: body })
  },
  mine() {
    return request<MyFeedbackItem[]>({ url: '/feedback/mine', method: 'GET' })
  },
}
