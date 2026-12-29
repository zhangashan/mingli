/**
 * 「次数与邀请」接口（feature/quota-invite 合入 main 后提供，契约见 docs/api-contract.md 第 6 节）。
 * 用户详情抽屉中的剩余次数、调整次数、邀请关系，以及站点配置中的次数项，都复用这里的路径定义，不另起一套。
 * 当前 main（00cf4d1）后端尚无这些接口，默认走 mock（见 mockFlag.ts）。
 */
import { request } from './http'
import { ADMIN_MOCK_ENABLED } from './mockFlag'
import { quotaMock } from './mock/quotaMock'

export const QUOTA_ENDPOINTS = {
  quotaConfig: '/admin/quota-config',
  quotas: '/admin/quotas',
  userQuota: (id: number) => `/admin/users/${id}/quota`,
  adjustUserQuota: (id: number) => `/admin/users/${id}/quota/adjust`,
  userInvites: (id: number) => `/admin/users/${id}/invites`,
  invites: '/admin/invites',
} as const

/** 次数配置：注册初始免费次数、游客每日次数、邀请奖励次数 */
export interface QuotaConfig {
  initialFreeQuota: number
  guestDailyQuota: number
  inviteRewardQuota: number
}

export const DEFAULT_QUOTA_CONFIG: QuotaConfig = {
  initialFreeQuota: 99,
  guestDailyQuota: 3,
  inviteRewardQuota: 10,
}

/** 用户次数账户 */
export interface UserQuota {
  userId: number
  /** 剩余次数 */
  remaining: number
  /** 累计获得 */
  totalGranted: number
  /** 累计消耗 */
  totalUsed: number
  updatedAt: string | null
}

/** 调整次数请求：delta 为正表示增加、为负表示扣减；reason 必填 */
export interface QuotaAdjustRequest {
  delta: number
  reason: string
}

export interface InviteUserBrief {
  userId: number
  username: string
  nickname: string
}

/** 邀请记录 */
export interface InviteRecord {
  id: number
  inviter: InviteUserBrief
  invitee: InviteUserBrief
  /** 邀请人获得的奖励次数 */
  rewardQuota: number
  createdAt: string
}

/** 某用户的邀请关系：被谁邀请 + 邀请了谁 */
export interface UserInvites {
  userId: number
  invitedBy: (InviteUserBrief & { invitedAt: string }) | null
  invitees: InviteRecord[]
  inviteeCount: number
}

export interface QuotaUserRow extends UserQuota {
  username: string
  nickname: string
  inviteeCount: number
}

export interface PageData<T> {
  list: T[]
  page: number
  size: number
  total: number
}

export interface PageQuery {
  page: number
  size: number
}

export const quotaApi = {
  getConfig: (): Promise<QuotaConfig> =>
    ADMIN_MOCK_ENABLED ? quotaMock.getConfig() : request<QuotaConfig>({ method: 'GET', url: QUOTA_ENDPOINTS.quotaConfig }),
  saveConfig: (data: QuotaConfig): Promise<QuotaConfig> =>
    ADMIN_MOCK_ENABLED ? quotaMock.saveConfig(data) : request<QuotaConfig>({ method: 'PUT', url: QUOTA_ENDPOINTS.quotaConfig, data }),
  listQuotas: (params: PageQuery & { keyword?: string }): Promise<PageData<QuotaUserRow>> =>
    ADMIN_MOCK_ENABLED ? quotaMock.listQuotas(params) : request<PageData<QuotaUserRow>>({ method: 'GET', url: QUOTA_ENDPOINTS.quotas, params }),
  getUserQuota: (id: number): Promise<UserQuota> =>
    ADMIN_MOCK_ENABLED ? quotaMock.getUserQuota(id) : request<UserQuota>({ method: 'GET', url: QUOTA_ENDPOINTS.userQuota(id) }),
  adjustUserQuota: (id: number, data: QuotaAdjustRequest): Promise<UserQuota> =>
    ADMIN_MOCK_ENABLED ? quotaMock.adjustUserQuota(id, data) : request<UserQuota>({ method: 'POST', url: QUOTA_ENDPOINTS.adjustUserQuota(id), data }),
  getUserInvites: (id: number): Promise<UserInvites> =>
    ADMIN_MOCK_ENABLED ? quotaMock.getUserInvites(id) : request<UserInvites>({ method: 'GET', url: QUOTA_ENDPOINTS.userInvites(id) }),
  listInvites: (params: PageQuery & { keyword?: string }): Promise<PageData<InviteRecord>> =>
    ADMIN_MOCK_ENABLED ? quotaMock.listInvites(params) : request<PageData<InviteRecord>>({ method: 'GET', url: QUOTA_ENDPOINTS.invites, params }),
}
