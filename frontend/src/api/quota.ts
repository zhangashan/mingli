import { request } from './http'
import type { Page } from './types'

export interface QuotaStatus {
  kind: 'USER' | 'GUEST'
  enabled: boolean
  remaining: number
  guestDailyLimit: number | null
  resetAt: string | null
  initialQuota: number
  inviteReward: number
}
export interface QuotaConfig { initialQuota: number; guestDailyQuota: number; guestIpDailyQuota: number; inviteReward: number }
export interface LedgerEntry {
  id: number
  delta: number
  balanceAfter: number
  reason: 'INITIAL_GRANT' | 'READING' | 'INVITE_REWARD' | 'ADMIN_ADJUST' | 'GIFT_CODE'
  reasonText: string
  ref: string | null
  note: string | null
  createdAt: string
  operatorId?: number | null
}
/** REWARDED 已发放；PENDING 待好友首次测算；DAILY_CAP 当日奖励已达上限而顺延 */
export type InviteStatus = 'REWARDED' | 'PENDING' | 'DAILY_CAP'
export interface MyInvites {
  inviteCode: string
  inviteUrl: string | null
  invitePath: string
  rewardPerInvite: number
  /** invitedCount、rewardsEarned 只统计已发放的邀请 */
  invitedCount: number
  rewardsEarned: number
  invitees: { name: string; status: InviteStatus; reward: number; registeredAt: string }[]
}
export interface UserRef { userId: number; username: string; nickname: string }
export interface AdminUserQuota {
  userId: number
  username: string
  nickname: string
  phone: string | null
  role: string
  status: string
  remaining: number
  inviteCode: string | null
  invitedCount: number
  invitedBy: UserRef | null
  createdAt: string
}
export interface AdminInvite {
  id: number
  inviter: UserRef
  invitee: UserRef
  inviteCode: string
  status: string
  statusText: string
  reward: number
  registeredAt: string
}
export interface AdminQuotaDetail { user: AdminUserQuota; rewardsEarned: number; inviter: AdminInvite | null; ledger: LedgerEntry[] }
export interface AdminList<T> { items: T[]; total: number; page: number; size: number }
/** 后台列表页码从 0 开始 */
export interface AdminQuery { keyword?: string; page: number; size: number }

export const quotaApi = {
  status: () => request<QuotaStatus>({ method: 'GET', url: '/quota', silent: true }),
  ledger: (page: number, size: number) => request<Page<LedgerEntry>>({ method: 'GET', url: '/quota/ledger', params: { page, size }, silent: true }),
  invites: () => request<MyInvites>({ method: 'GET', url: '/quota/invites', silent: true }),
  check: (code: string) => request<{ valid: boolean }>({ method: 'GET', url: '/invites/check', params: { code }, anonymous: true, silent: true }),
}

const query = (q: AdminQuery) => ({ keyword: q.keyword || undefined, page: q.page, size: q.size })

export const adminQuotaApi = {
  config: () => request<QuotaConfig>({ method: 'GET', url: '/admin/quota-config' }),
  saveConfig: (data: QuotaConfig) => request<QuotaConfig>({ method: 'PUT', url: '/admin/quota-config', data }),
  users: (q: AdminQuery) => request<AdminList<AdminUserQuota>>({ method: 'GET', url: '/admin/quotas', params: query(q) }),
  detail: (id: number) => request<AdminQuotaDetail>({ method: 'GET', url: `/admin/users/${id}/quota` }),
  adjust: (id: number, delta: number, reason: string) =>
    request<AdminQuotaDetail>({ method: 'POST', url: `/admin/users/${id}/quota/adjust`, data: { delta, reason } }),
  invites: (q: AdminQuery, inviterId?: number) =>
    request<AdminList<AdminInvite>>({ method: 'GET', url: inviterId ? `/admin/users/${inviterId}/invites` : '/admin/invites', params: query(q) }),
}
