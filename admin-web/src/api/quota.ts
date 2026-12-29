/**
 * 「次数与邀请」后台接口：feature/quota-invite 已合入 main（ea90d2c），按 docs/api-contract.md 第 6.4 节真实契约实现，始终请求真实后端。
 * 用户详情抽屉中的剩余次数、调整次数、次数流水、邀请关系，以及站点配置中的次数项，都复用这里的路径定义。
 */
import { request } from './http'

export const QUOTA_ENDPOINTS = {
  quotaConfig: '/admin/quota-config',
  quotas: '/admin/quotas',
  userQuota: (id: number) => `/admin/users/${id}/quota`,
  adjustUserQuota: (id: number) => `/admin/users/${id}/quota/adjust`,
  userInvites: (id: number) => `/admin/users/${id}/invites`,
  userLedger: (id: number) => `/admin/users/${id}/quota/ledger`,
  invites: '/admin/invites',
} as const

/** 次数配置（6.4 / 6.5） */
export interface QuotaConfig {
  /** 新注册用户初始次数，默认 99，0–100000 */
  initialQuota: number
  /** 游客每个设备每日次数，默认 3，0–1000 */
  guestDailyQuota: number
  /** 游客每个出口 IP（IPv6 按 /64）每日次数，默认 30，0–100000 */
  guestIpDailyQuota: number
  /** 每成功邀请 1 人给邀请人的奖励，默认 10，0–10000 */
  inviteReward: number
}

export const DEFAULT_QUOTA_CONFIG: QuotaConfig = {
  initialQuota: 99,
  guestDailyQuota: 3,
  guestIpDailyQuota: 30,
  inviteReward: 10,
}

export interface UserRef {
  userId: number
  username: string
  nickname: string
}

/** GET /admin/quotas 列表项，也是用户详情中的 user */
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

/** GET /admin/users/{id}/quota/ledger 流水来源（7.7） */
export type LedgerSource = 'REGISTER' | 'CONSUME' | 'INVITE_REWARD' | 'GIFT_CODE' | 'ADMIN_ADJUST'

export const LEDGER_SOURCE_NAMES: Record<LedgerSource, string> = {
  REGISTER: '初始赠送',
  CONSUME: '测算消耗',
  INVITE_REWARD: '邀请奖励',
  GIFT_CODE: '礼品码兑换',
  ADMIN_ADJUST: '后台调整',
}

/** 后台流水分页项（7.7）：reason 为中文说明（后台调整时附备注），operator 为管理员用户名，系统行为 null */
export interface AdminLedgerItem {
  id: number
  userId: number
  change: number
  balanceAfter: number
  source: LedgerSource
  reason: string
  operator: string | null
  createdAt: string
}

export type LedgerReason = 'INITIAL_GRANT' | 'READING' | 'INVITE_REWARD' | 'ADMIN_ADJUST' | 'GIFT_CODE'

export const LEDGER_REASON_NAMES: Record<LedgerReason, string> = {
  INITIAL_GRANT: '注册赠送',
  READING: '测算消耗',
  INVITE_REWARD: '邀请奖励',
  ADMIN_ADJUST: '管理员调整',
  GIFT_CODE: '礼品码兑换',
}

/** 后台可见的流水（含备注与操作人） */
export interface AdminLedgerEntry {
  id: number
  delta: number
  balanceAfter: number
  reason: LedgerReason
  reasonText: string
  ref: string | null
  note: string | null
  operatorId: number | null
  createdAt: string
}

export type InviteStatus = string

/** 邀请关系 */
export interface AdminInvite {
  id: number
  inviter: UserRef
  invitee: UserRef
  inviteCode: string
  /** 发放结果，如发放成功 / 未发放原因 */
  status: InviteStatus
  statusText: string
  reward: number
  registeredAt: string
}

/** GET /admin/users/{id}/quota：ledger 为最近 50 条 */
export interface AdminUserQuotaDetail {
  user: AdminUserQuota
  rewardsEarned: number
  inviter: AdminInvite | null
  ledger: AdminLedgerEntry[]
}

/** 调整次数请求：delta 为 ±100000 内非零整数，reason 必填且不超过 200 字 */
export interface QuotaAdjustRequest {
  delta: number
  reason: string
}

/** 后台分页：从 0 开始，返回 { items, total, page, size } */
export interface AdminPage<T> {
  items: T[]
  total: number
  page: number
  size: number
}

/**
 * 后台列表分页：从 0 开始。新增后台接口（第 7 节）返回 { list, items, page, size, total }，list 与 items 相同；
 * 既有后台接口只返回 { items, total, page, size }。统一优先读取 list，没有 list 时读 items。
 */
export interface PageData<T> {
  list: T[]
  page: number
  size: number
  total: number
}

export function toPageData<T>(raw: unknown, page: number, size: number): PageData<T> {
  if (Array.isArray(raw)) return { list: raw as T[], total: raw.length, page, size }
  const o = (raw ?? {}) as { list?: unknown; items?: unknown; total?: unknown; page?: unknown; size?: unknown }
  const list = (Array.isArray(o.list) ? o.list : Array.isArray(o.items) ? o.items : []) as T[]
  return { list, total: Number(o.total ?? list.length), page: Number(o.page ?? page), size: Number(o.size ?? size) }
}

export interface PageQuery {
  page: number
  size: number
}

type Raw = Partial<AdminPage<unknown>> & { list?: unknown }
function toAdminPage<T>(raw: unknown, page: number, size: number): AdminPage<T> {
  if (Array.isArray(raw)) return { items: raw as T[], total: raw.length, page, size }
  const o = (raw ?? {}) as Raw
  const items = (Array.isArray(o.list) ? o.list : Array.isArray(o.items) ? o.items : []) as T[]
  return { items, total: Number(o.total ?? items.length), page: Number(o.page ?? page), size: Number(o.size ?? size) }
}

export const quotaApi = {
  getConfig: () => request<QuotaConfig>({ method: 'GET', url: QUOTA_ENDPOINTS.quotaConfig }),
  saveConfig: (data: QuotaConfig) => request<QuotaConfig>({ method: 'PUT', url: QUOTA_ENDPOINTS.quotaConfig, data }),
  listQuotas: async (params: PageQuery & { keyword?: string }) =>
    toAdminPage<AdminUserQuota>(
      await request<unknown>({ method: 'GET', url: QUOTA_ENDPOINTS.quotas, params: { keyword: params.keyword || undefined, page: params.page, size: params.size } }),
      params.page,
      params.size,
    ),
  getUserQuota: (id: number) => request<AdminUserQuotaDetail>({ method: 'GET', url: QUOTA_ENDPOINTS.userQuota(id) }),
  adjustUserQuota: (id: number, data: QuotaAdjustRequest) =>
    request<AdminUserQuotaDetail>({ method: 'POST', url: QUOTA_ENDPOINTS.adjustUserQuota(id), data }),
  listUserInvites: async (id: number, params: PageQuery & { keyword?: string }) =>
    toAdminPage<AdminInvite>(
      await request<unknown>({ method: 'GET', url: QUOTA_ENDPOINTS.userInvites(id), params: { keyword: params.keyword || undefined, page: params.page, size: params.size } }),
      params.page,
      params.size,
    ),
  listInvites: async (params: PageQuery & { keyword?: string }) =>
    toAdminPage<AdminInvite>(
      await request<unknown>({ method: 'GET', url: QUOTA_ENDPOINTS.invites, params: { keyword: params.keyword || undefined, page: params.page, size: params.size } }),
      params.page,
      params.size,
    ),
}

/** 用户次数流水分页（7.7），page 从 0 开始 */
export async function listUserLedger(id: number, params: PageQuery): Promise<PageData<AdminLedgerItem>> {
  return toPageData<AdminLedgerItem>(
    await request<unknown>({ method: 'GET', url: QUOTA_ENDPOINTS.userLedger(id), params: { page: params.page, size: params.size } }),
    params.page,
    params.size,
  )
}
