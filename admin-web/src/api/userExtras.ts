/**
 * 用户详情扩展：注销标记。后端尚无接口，默认 mock（契约见 docs/admin-api-contract.md）。
 * 次数流水已改为使用真实接口 GET /admin/users/{id}/quota 返回的 ledger（最近 50 条），见 quota.ts。
 */
import { request } from './http'
import { ADMIN_MOCK_ENABLED } from './mockFlag'
import { userExtrasMock } from './mock/userExtrasMock'

export const USER_EXTRA_ENDPOINTS = {
  cancellation: (id: number) => `/admin/users/${id}/cancellation`,
} as const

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
  getCancellation: (id: number): Promise<UserCancellation> =>
    ADMIN_MOCK_ENABLED ? userExtrasMock.getCancellation(id) : request<UserCancellation>({ method: 'GET', url: USER_EXTRA_ENDPOINTS.cancellation(id) }),
  setCancellation: (id: number, data: CancellationUpdate): Promise<UserCancellation> =>
    ADMIN_MOCK_ENABLED ? userExtrasMock.setCancellation(id, data) : request<UserCancellation>({ method: 'PUT', url: USER_EXTRA_ENDPOINTS.cancellation(id), data }),
}
