/**
 * 用户详情扩展：次数流水、注销标记。后端尚无接口，默认 mock。
 * 次数本身与邀请关系见 quota.ts（复用「次数与邀请」接口）。
 */
import { request } from './http'
import { ADMIN_MOCK_ENABLED } from './mockFlag'
import { userExtrasMock } from './mock/userExtrasMock'
import type { PageData, PageQuery } from './quota'

export const USER_EXTRA_ENDPOINTS = {
  quotaLedger: (id: number) => `/admin/users/${id}/quota/ledger`,
  cancellation: (id: number) => `/admin/users/${id}/cancellation`,
} as const

export type LedgerSource = 'REGISTER' | 'INVITE_REWARD' | 'GIFT_CODE' | 'CONSUME' | 'ADMIN_ADJUST'

export const LEDGER_SOURCE_NAMES: Record<LedgerSource, string> = {
  REGISTER: '注册赠送',
  INVITE_REWARD: '邀请奖励',
  GIFT_CODE: '礼品码兑换',
  CONSUME: '测算消耗',
  ADMIN_ADJUST: '管理员调整',
}

export interface QuotaLedgerItem {
  id: number
  userId: number
  /** 变动次数，正为增加，负为减少 */
  change: number
  /** 变动后余额 */
  balanceAfter: number
  source: LedgerSource
  reason: string
  /** 操作人（管理员调整时为管理员账号），系统行为为 null */
  operator: string | null
  createdAt: string
}

export interface UserCancellation {
  userId: number
  /** 是否已标记注销 */
  cancelled: boolean
  cancelledAt: string | null
  reason: string | null
  operator: string | null
}

export interface CancellationUpdate {
  cancelled: boolean
  reason: string
}

export const userExtrasApi = {
  ledger: (id: number, params: PageQuery): Promise<PageData<QuotaLedgerItem>> =>
    ADMIN_MOCK_ENABLED ? userExtrasMock.ledger(id, params) : request<PageData<QuotaLedgerItem>>({ method: 'GET', url: USER_EXTRA_ENDPOINTS.quotaLedger(id), params }),
  getCancellation: (id: number): Promise<UserCancellation> =>
    ADMIN_MOCK_ENABLED ? userExtrasMock.getCancellation(id) : request<UserCancellation>({ method: 'GET', url: USER_EXTRA_ENDPOINTS.cancellation(id) }),
  setCancellation: (id: number, data: CancellationUpdate): Promise<UserCancellation> =>
    ADMIN_MOCK_ENABLED ? userExtrasMock.setCancellation(id, data) : request<UserCancellation>({ method: 'PUT', url: USER_EXTRA_ENDPOINTS.cancellation(id), data }),
}
