import { request } from './http'

export interface UserBrief {
  id: number
  username: string
  nickname: string
  role?: string
  status?: string
}

export interface AuthResult {
  accessToken: string
  expiresAt: string
  user: UserBrief
}

export interface AdminMe {
  id: number
  username: string
  nickname: string
  role: string
  status: string
}

export const authApi = {
  /** 现有登录接口：管理员与普通用户共用，登录后按 role 判断是否为管理员 */
  login: (data: { username: string; password: string }) =>
    request<AuthResult>({ method: 'POST', url: '/auth/login', data, anonymous: true, silent: true }),
  logout: () => request<unknown>({ method: 'POST', url: '/auth/logout', silent: true }),
  me: () => request<AdminMe>({ method: 'GET', url: '/users/me', silent: true }),
}
