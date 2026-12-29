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
  reason: 'INITIAL_GRANT' | 'READING' | 'INVITE_REWARD' | 'ADMIN_ADJUST'
  reasonText: string
  ref: string | null
  note: string | null
  createdAt: string
  operatorId?: number | null
}
export interface MyInvites {
  inviteCode: string
  inviteUrl: string | null
  invitePath: string
  rewardPerInvite: number
  invitedCount: number
  rewardsEarned: number
  invitees: { name: string; status: string; reward: number; registeredAt: string }[]
}
export const quotaApi = {
  status: () => request<QuotaStatus>({ method: 'GET', url: '/quota', silent: true }),
  ledger: (page: number, size: number) => request<Page<LedgerEntry>>({ method: 'GET', url: '/quota/ledger', params: { page, size }, silent: true }),
  invites: () => request<MyInvites>({ method: 'GET', url: '/quota/invites', silent: true }),
  check: (code: string) => request<{ valid: boolean }>({ method: 'GET', url: '/invites/check', params: { code }, anonymous: true, silent: true }),
}
