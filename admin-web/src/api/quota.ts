/**
 * 「次数与邀请」接口预留（feature/quota-invite 合入 main 后启用，见 docs/api-contract.md 第 6 节）。
 * 当前 main（00cf4d1）后端尚无这些接口，页面仅占位，不发起请求。
 * 计划接口：
 *   GET/PUT /api/v1/admin/quota-config
 *   GET     /api/v1/admin/quotas
 *   GET     /api/v1/admin/users/{id}/quota
 *   POST    /api/v1/admin/users/{id}/quota/adjust
 *   GET     /api/v1/admin/users/{id}/invites
 *   GET     /api/v1/admin/invites
 */
export const QUOTA_ENDPOINTS = {
  quotaConfig: '/admin/quota-config',
  quotas: '/admin/quotas',
  userQuota: (id: number) => `/admin/users/${id}/quota`,
  adjustUserQuota: (id: number) => `/admin/users/${id}/quota/adjust`,
  userInvites: (id: number) => `/admin/users/${id}/invites`,
  invites: '/admin/invites',
} as const
