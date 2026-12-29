/** 礼品码管理：后端尚无接口，默认 mock。 */
import { request } from './http'
import { ADMIN_MOCK_ENABLED } from './mockFlag'
import { giftCodeMock } from './mock/giftCodeMock'
import type { PageData, PageQuery } from './quota'

export const GIFT_CODE_ENDPOINTS = {
  list: '/admin/gift-codes',
  create: '/admin/gift-codes',
  disable: (id: number) => `/admin/gift-codes/${id}/disable`,
  redemptions: (id: number) => `/admin/gift-codes/${id}/redemptions`,
} as const

/** UNIVERSAL 通用（多人可兑，每人一次）；SINGLE 一次性（总共只能兑一次）；MULTI 多次（限定总次数，每人一次） */
export type GiftCodeType = 'UNIVERSAL' | 'SINGLE' | 'MULTI'
/** ACTIVE 可用；DISABLED 已停用；EXPIRED 已过期；EXHAUSTED 已用完 */
export type GiftCodeStatus = 'ACTIVE' | 'DISABLED' | 'EXPIRED' | 'EXHAUSTED'

export const GIFT_CODE_TYPE_NAMES: Record<GiftCodeType, string> = {
  UNIVERSAL: '通用',
  SINGLE: '一次性',
  MULTI: '多次',
}
export const GIFT_CODE_STATUS_NAMES: Record<GiftCodeStatus, string> = {
  ACTIVE: '可用',
  DISABLED: '已停用',
  EXPIRED: '已过期',
  EXHAUSTED: '已用完',
}

export interface GiftCode {
  id: number
  code: string
  type: GiftCodeType
  /** 每次兑换赠送的次数 */
  grantQuota: number
  /** 可兑换总次数；通用码不限时为 null；一次性固定为 1 */
  maxRedemptions: number | null
  redeemedCount: number
  validFrom: string | null
  validTo: string | null
  status: GiftCodeStatus
  remark: string
  createdBy: string
  createdAt: string
}

export interface GiftCodeCreateRequest {
  type: GiftCodeType
  /** 自定义码，留空由后端生成 */
  code?: string
  grantQuota: number
  maxRedemptions: number | null
  validFrom: string | null
  validTo: string | null
  remark?: string
  /** 一次生成多个（仅一次性/多次码有意义），默认 1 */
  quantity?: number
}

export interface GiftCodeQuery extends PageQuery {
  keyword?: string
  type?: '' | GiftCodeType
  status?: '' | GiftCodeStatus
}

export interface GiftCodeRedemption {
  id: number
  giftCodeId: number
  code: string
  userId: number
  username: string
  nickname: string
  grantQuota: number
  redeemedAt: string
}

export const giftCodeApi = {
  list: (params: GiftCodeQuery): Promise<PageData<GiftCode>> =>
    ADMIN_MOCK_ENABLED ? giftCodeMock.list(params) : request<PageData<GiftCode>>({ method: 'GET', url: GIFT_CODE_ENDPOINTS.list, params }),
  create: (data: GiftCodeCreateRequest): Promise<GiftCode[]> =>
    ADMIN_MOCK_ENABLED ? giftCodeMock.create(data) : request<GiftCode[]>({ method: 'POST', url: GIFT_CODE_ENDPOINTS.create, data }),
  disable: (id: number): Promise<GiftCode> =>
    ADMIN_MOCK_ENABLED ? giftCodeMock.disable(id) : request<GiftCode>({ method: 'POST', url: GIFT_CODE_ENDPOINTS.disable(id) }),
  redemptions: (id: number, params: PageQuery): Promise<PageData<GiftCodeRedemption>> =>
    ADMIN_MOCK_ENABLED ? giftCodeMock.redemptions(id, params) : request<PageData<GiftCodeRedemption>>({ method: 'GET', url: GIFT_CODE_ENDPOINTS.redemptions(id), params }),
}
