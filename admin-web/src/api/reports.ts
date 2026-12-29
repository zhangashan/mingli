/** 数据报表：后端尚无接口，默认 mock。 */
import { request } from './http'
import { ADMIN_MOCK_ENABLED } from './mockFlag'
import { reportsMock } from './mock/reportsMock'

export const REPORT_ENDPOINTS = {
  overview: '/admin/reports/overview',
} as const

export interface ReportQuery {
  /** YYYY-MM-DD，含当天 */
  from: string
  /** YYYY-MM-DD，含当天 */
  to: string
}

export interface DailyCount {
  date: string
  count: number
}

export interface ModuleCount {
  module: string
  moduleName: string
  count: number
}

export interface InviteConversion {
  /** 区间内注册总数 */
  registrations: number
  /** 其中通过邀请注册的人数 */
  invitedRegistrations: number
  /** 发起过邀请的人数 */
  inviters: number
  /** 邀请转化率 = invitedRegistrations / registrations，0–1 */
  conversionRate: number
}

export interface RetentionPoint {
  /** 注册日期 */
  date: string
  cohortSize: number
  /** 留存率 0–1；尚未到期无法统计时为 null */
  nextDay: number | null
  day7: number | null
  day30: number | null
}

export interface RetentionSummary {
  nextDay: number | null
  day7: number | null
  day30: number | null
}

export interface ReportOverview {
  from: string
  to: string
  registrations: { total: number; daily: DailyCount[] }
  readings: { total: number; byModule: ModuleCount[]; daily: DailyCount[] }
  inviteConversion: InviteConversion
  retention: { summary: RetentionSummary; cohorts: RetentionPoint[] }
  giftRedemptions: { total: number; quotaGranted: number; daily: DailyCount[] }
}

export const reportsApi = {
  overview: (params: ReportQuery): Promise<ReportOverview> =>
    ADMIN_MOCK_ENABLED ? reportsMock.overview(params) : request<ReportOverview>({ method: 'GET', url: REPORT_ENDPOINTS.overview, params }),
}
