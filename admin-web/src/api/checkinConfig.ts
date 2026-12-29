import { request } from './http'

/** 后台签到配置（feature/retention 契约 7.6） */
export interface CheckinConfig {
  /** 每日签到奖励次数，默认 1，范围 0–1000 */
  checkinReward: number
  /** 签到开关，默认 true */
  checkinEnabled: boolean
}

export const DEFAULT_CHECKIN_CONFIG: CheckinConfig = { checkinReward: 1, checkinEnabled: true }
export const CHECKIN_REWARD_MAX = 1000

export const checkinConfigApi = {
  // silent：接口不存在（404）时由页面显示「需留存功能后端合并后生效」，不弹错误提示
  get: () => request<CheckinConfig>({ method: 'GET', url: '/admin/checkin-config', silent: true }),
  save: (data: Partial<CheckinConfig>) => request<CheckinConfig>({ method: 'PUT', url: '/admin/checkin-config', data }),
}
