/**
 * 用户详情扩展：注销标记。按 docs/api-contract.md 7.5 真实接口实现。
 * 次数流水使用 GET /admin/users/{id}/quota/ledger 分页接口，见 quota.ts 的 listUserLedger。
 */
import { request } from './http'

export const USER_EXTRA_ENDPOINTS = {
  cancellation: (id: number) => `/admin/users/${id}/cancellation`,
} as const

export interface UserCancellation {
  userId: number
  /** 是否已标记注销 */
  cancelled: boolean
  cancelledAt: string | null
  reason: string | null
  /** 操作人：管理员用户名，或用户本人注销时的标识 */
  operator: string | null
}

export interface CancellationUpdate {
  cancelled: boolean
  /** 必填 */
  reason: string
}

export const userExtrasApi = {
  getCancellation: (id: number): Promise<UserCancellation> =>
    request<UserCancellation>({ method: 'GET', url: USER_EXTRA_ENDPOINTS.cancellation(id) }),
  setCancellation: (id: number, data: CancellationUpdate): Promise<UserCancellation> =>
    request<UserCancellation>({ method: 'PUT', url: USER_EXTRA_ENDPOINTS.cancellation(id), data }),
}
