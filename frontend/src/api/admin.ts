import { normalizeSummary, type AnnouncementSummary } from './announcements'
import { request } from './http'
import { normalizeExtras, type SiteExtras } from './site'
import type { SitePublicConfig, UserRole, UserStatus } from './types'

export type { UserRole, UserStatus }

export interface AdminOverview {
  totalUsers: number
  todayNewUsers: number
  totalReadings: number
  todayReadings: number
  publicShares: number
  disabledUsers: number
  trend: { date: string; newUsers: number; readings: number }[]
  topicBreakdown: { topic: string; topicName: string; count: number }[]
}

export interface AdminUser {
  id: number
  username: string
  nickname: string
  phone: string | null
  role: UserRole
  status: UserStatus
  deviceBound: boolean | null
  createdAt: string
  lastLoginAt: string | null
}

export interface AdminShare {
  shareToken: string
  recordId: number | null
  topic: string
  topicName: string
  username: string
  nickname: string
  summaryText: string
  createdAt: string
}

export interface AdminPage<T> {
  list: T[]
  page: number
  size: number
  total: number
}

type Raw = Record<string, unknown>
const obj = (v: unknown): Raw => (v && typeof v === 'object' ? (v as Raw) : {})
const num = (...vals: unknown[]): number => {
  for (const v of vals) {
    if (v === null || v === undefined || v === '') continue
    const n = Number(v)
    if (Number.isFinite(n)) return n
  }
  return 0
}
const str = (...vals: unknown[]): string => {
  for (const v of vals) if (typeof v === 'string' && v) return v
  for (const v of vals) if (typeof v === 'number') return String(v)
  return ''
}
const bool = (fallback: boolean, ...vals: unknown[]): boolean => {
  for (const v of vals) {
    if (typeof v === 'boolean') return v
    if (v === 'true' || v === 1 || v === '1') return true
    if (v === 'false' || v === 0 || v === '0') return false
  }
  return fallback
}

export const TOPIC_NAMES: Record<string, string> = {
  OVERALL: '命盘总览',
  YEAR: '流年运势',
  ANNUAL: '流年运势',
  DECADE: '十年大运',
  MARRIAGE: '婚姻',
  CHILDREN: '子女',
  CAREER: '事业',
  WEALTH: '财运',
  PARENTS: '父母',
  SIBLINGS: '兄弟',
  HEALTH: '健康',
  PERSONALITY: '性情',
  MIGRATION: '迁移与外出',
  TIAO_HOU: '穷通调候',
  TIAOHOU: '穷通调候',
  XIAOLIUREN: '小六壬',
  XIAO_LIU_REN: '小六壬',
  CHART: '八字排盘',
}

export function topicName(topic: string, given?: string): string {
  if (given) return given
  return TOPIC_NAMES[topic.toUpperCase()] ?? (topic || '其他')
}

function normalizeOverview(raw: unknown): AdminOverview {
  const o = obj(raw)
  const users = obj(o.users)
  const readings = obj(o.readings)
  const trendRaw = o.trend ?? o.last7Days ?? o.dailyTrend ?? o.trends ?? []
  const topicsRaw = o.topicBreakdown ?? o.topics ?? o.topicStats ?? []
  const trend = (Array.isArray(trendRaw) ? trendRaw : []).map((x) => {
    const t = obj(x)
    return {
      date: str(t.date, t.day, t.label),
      newUsers: num(t.newUsers, t.users, t.newUserCount, t.registrations),
      readings: num(t.readings, t.readingCount, t.calculations, t.count),
    }
  })
  const topicList = Array.isArray(topicsRaw)
    ? topicsRaw
    : Object.entries(obj(topicsRaw)).map(([topic, count]) => ({ topic, count }))
  const topicBreakdown = topicList
    .map((x) => {
      const t = obj(x)
      const topic = str(t.topic, t.code, t.key)
      return { topic, topicName: topicName(topic, str(t.topicName, t.name)), count: num(t.count, t.total, t.value) }
    })
    .sort((a, b) => b.count - a.count)
  return {
    totalUsers: num(o.totalUsers, o.userCount, users.total),
    todayNewUsers: num(o.todayNewUsers, o.todayUsers, o.newUsersToday, users.today),
    totalReadings: num(o.totalReadings, o.readingCount, o.totalCalculations, readings.total),
    todayReadings: num(o.todayReadings, o.readingsToday, readings.today),
    publicShares: num(o.publicShares, o.shareCount, o.totalShares, o.shares),
    disabledUsers: num(o.disabledUsers, o.bannedUsers, o.disabledCount, users.disabled),
    trend,
    topicBreakdown,
  }
}

function normalizePage<T>(raw: unknown, map: (x: Raw) => T, requestedPage: number): AdminPage<T> {
  const o = obj(raw)
  const arrRaw = Array.isArray(raw) ? raw : (o.list ?? o.items ?? o.content ?? o.records ?? o.rows ?? [])
  const arr = Array.isArray(arrRaw) ? arrRaw : []
  const pageable = obj(o.pageable)
  return {
    list: arr.map((x) => map(obj(x))),
    page: requestedPage,
    size: num(o.size, pageable.pageSize) || 20,
    total: num(o.total, o.totalElements, o.totalCount, arr.length),
  }
}

function normalizeUser(x: Raw): AdminUser {
  const statusRaw = str(x.status).toUpperCase()
  const disabled = statusRaw === 'DISABLED' || statusRaw === 'BANNED' || x.disabled === true || x.banned === true || x.enabled === false
  const device = x.deviceBound ?? x.hasDevice
  return {
    id: num(x.id, x.userId),
    username: str(x.username, x.account),
    nickname: str(x.nickname, x.username, x.account),
    phone: str(x.phone, x.phoneMasked) || null,
    role: str(x.role).toUpperCase() === 'ADMIN' ? 'ADMIN' : 'USER',
    status: disabled ? 'DISABLED' : 'ACTIVE',
    deviceBound: typeof device === 'boolean' ? device : x.registerDeviceId || x.deviceId ? true : null,
    createdAt: str(x.createdAt, x.registeredAt),
    lastLoginAt: str(x.lastLoginAt, x.lastLogin) || null,
  }
}

function normalizeShare(x: Raw): AdminShare {
  const owner = obj(x.user ?? x.owner)
  const topic = str(x.topic)
  return {
    shareToken: str(x.shareToken, x.token, x.shareCode, x.code),
    recordId: x.recordId != null || x.readingId != null ? num(x.recordId, x.readingId) : null,
    topic,
    topicName: topicName(topic, str(x.topicName)),
    username: str(x.username, owner.username),
    nickname: str(x.nickname, owner.nickname, x.username, owner.username),
    summaryText: str(x.summaryText, x.summary, x.title),
    createdAt: str(x.sharedAt, x.createdAt),
  }
}

export function normalizeSiteConfig(raw: unknown): SitePublicConfig {
  const o = obj(raw)
  return {
    announcementEnabled: bool(false, o.announcementEnabled, o.announcementOn),
    announcementText: str(o.announcementText, o.announcement),
    maintenanceMode: bool(false, o.maintenanceMode, o.maintenanceEnabled),
    maintenanceMessage: str(o.maintenanceMessage, o.maintenanceText),
    registrationEnabled: bool(true, o.registrationEnabled, o.registerEnabled),
  }
}

export const DEFAULT_SITE_CONFIG: SitePublicConfig = {
  announcementEnabled: false,
  announcementText: '',
  maintenanceMode: false,
  maintenanceMessage: '',
  registrationEnabled: true,
}

export const adminApi = {
  overview: async () => normalizeOverview(await request<unknown>({ method: 'GET', url: '/admin/stats/overview' })),
  users: async (params: { keyword?: string; status?: '' | UserStatus; page: number; size: number }) => {
    const query: Record<string, unknown> = { page: params.page, size: params.size }
    if (params.keyword) query.keyword = params.keyword
    if (params.status) query.status = params.status
    return normalizePage(await request<unknown>({ method: 'GET', url: '/admin/users', params: query }), normalizeUser, params.page)
  },
  resetPassword: (id: number, newPassword: string) =>
    request<unknown>({ method: 'POST', url: '/admin/users/' + id + '/reset-password', data: { newPassword } }),
  unbindDevice: (id: number) => request<unknown>({ method: 'POST', url: '/admin/users/' + id + '/unbind-device' }),
  setStatus: (id: number, status: UserStatus) =>
    request<unknown>({ method: 'POST', url: '/admin/users/' + id + '/status', data: { status } }),
  getSiteConfig: async () => normalizeSiteConfig(await request<unknown>({ method: 'GET', url: '/admin/site-config' })),
  saveSiteConfig: async (data: SitePublicConfig) => {
    const res = await request<unknown>({ method: 'PUT', url: '/admin/site-config', data })
    return res && typeof res === 'object' ? normalizeSiteConfig(res) : { ...data }
  },
  shares: async (params: { page: number; size: number }) =>
    normalizePage(await request<unknown>({ method: 'GET', url: '/admin/shares', params }), normalizeShare, params.page),
  removeShare: (shareToken: string) =>
    request<unknown>({ method: 'DELETE', url: '/admin/shares/' + encodeURIComponent(shareToken) }),
}

export const siteApi = {
  publicConfig: async () =>
    normalizeSiteConfig(await request<unknown>({ method: 'GET', url: '/site/public-config', anonymous: true, silent: true })),
  /** 一次请求同时取站点配置与新增的二维码、板块开关；extras 不进入后台保存的配置体。 */
  publicConfigWithExtras: async (timeout: number): Promise<{ config: SitePublicConfig; extras: SiteExtras; announcements: AnnouncementSummary | null }> => {
    const raw = await request<unknown>({ method: 'GET', url: '/site/public-config', anonymous: true, silent: true, timeout })
    return { config: normalizeSiteConfig(raw), extras: normalizeExtras(raw), announcements: normalizeSummary(raw) }
  },
}
