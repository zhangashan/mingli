import { ensureGuestSession, request } from './http'
import { sanitizeLiuyao } from '@/utils/liuyaoText'
import type * as T from './types'

export * from './types'
export { ApiError, ensureGuestSession } from './http'
export type { RegisterPayload } from './types'

async function owned<R>(config: Parameters<typeof request>[0]): Promise<R> {
  await ensureGuestSession()
  return request<R>(config)
}

export const guestApi = {
  create: () => request<T.GuestSession>({ method: 'POST', url: '/guest/session', anonymous: true }),
  claim: () => request<T.ClaimResult>({ method: 'POST', url: '/guest/claim', withGuest: true, silent: true }),
}

export const authApi = {
  register: (data: T.RegisterPayload) =>
    request<T.AuthResult>({ method: 'POST', url: '/auth/register', data }),
  login: (data: { username: string; password: string }) =>
    request<T.AuthResult>({ method: 'POST', url: '/auth/login', data }),
  logout: () => request<null>({ method: 'POST', url: '/auth/logout', silent: true }),
}

export const userApi = {
  me: () => request<T.UserMe>({ method: 'GET', url: '/users/me' }),
  update: (data: { nickname?: string; preferences?: T.ChartOptions }) =>
    request<T.UserMe>({ method: 'PUT', url: '/users/me', data }),
  password: (data: { oldPassword: string; newPassword: string }) =>
    request<null>({ method: 'PUT', url: '/users/me/password', data }),
  cancel: (data: { password: string; reason?: string }) =>
    request<null>({ method: 'POST', url: '/users/me/cancel', data, silent: true }),
}

export const metaApi = {
  birthplaces: () => request<T.Province[]>({ method: 'GET', url: '/meta/birthplaces', anonymous: true }),
  topics: () => request<T.TopicMeta[]>({ method: 'GET', url: '/meta/topics', anonymous: true, silent: true }),
  rulesVersion: () => request<T.RulesVersion>({ method: 'GET', url: '/meta/rules/version', anonymous: true, silent: true }),
  sanmingVersion: () => request<T.SanmingVersion>({ method: 'GET', url: '/meta/sanming/version', anonymous: true, silent: true }),
}

export const chartApi = {
  calculate: (data: { birth: T.BirthInput; options?: T.ChartOptions }, config: { signal?: AbortSignal; silent?: boolean } = {}) =>
    request<T.Chart>({ method: 'POST', url: '/charts/calculate', data, signal: config.signal, silent: config.silent }),
}

export const xiaoliurenApi = {
  meta: () => request<T.XlrMeta>({ method: 'GET', url: '/xiaoliuren/meta', anonymous: true, silent: true }),
  strokes: (text: string) => request<T.XlrStrokes>({ method: 'GET', url: '/xiaoliuren/strokes', params: { text }, anonymous: true, silent: true }),
  divine: (data: T.XlrRequest) => request<T.XlrResult>({ method: 'POST', url: '/xiaoliuren/divine', data, silent: true }),
}

export const meihuaApi = {
  /** 《梅花易数》起卦与体用研习 */
  divine: (data: T.MeihuaRequest) => request<T.MeihuaResult>({ method: 'POST', url: '/meihua/divine', data, silent: true }),
  version: () => request<T.MeihuaVersion>({ method: 'GET', url: '/meta/meihua/version', anonymous: true, silent: true }),
  topics: () => request<T.MeihuaTopicInfo[]>({ method: 'GET', url: '/meta/meihua/topics', anonymous: true, silent: true }),
  trigrams: () => request<T.MeihuaTrigramInfo[]>({ method: 'GET', url: '/meta/meihua/trigrams', anonymous: true, silent: true }),
}

export const liuyaoApi = {
  /** 六爻纳甲起卦与装卦研习 */
  divine: (data: T.LiuyaoRequest) => request<T.LiuyaoResult>({ method: 'POST', url: '/liuyao/divine', data, silent: true }).then(sanitizeLiuyao),
  version: () => request<T.LiuyaoVersion>({ method: 'GET', url: '/meta/liuyao/version', anonymous: true, silent: true }).then(sanitizeLiuyao),
  topics: () => request<T.LiuyaoTopicInfo[]>({ method: 'GET', url: '/meta/liuyao/topics', anonymous: true, silent: true }).then(sanitizeLiuyao),
  reference: () => request<T.LiuyaoReference>({ method: 'GET', url: '/meta/liuyao/reference', anonymous: true, silent: true }).then(sanitizeLiuyao),
}

export const profileApi = {
  list: (params: { keyword?: string; page?: number; size?: number } = {}, config: { silent?: boolean } = {}) =>
    owned<T.Page<T.Profile>>({ method: 'GET', url: '/profiles', params, silent: config.silent }),
  create: (data: T.ProfilePayload) => owned<T.Profile>({ method: 'POST', url: '/profiles', data }),
  get: (id: number) => owned<T.ProfileDetail>({ method: 'GET', url: `/profiles/${id}` }),
  update: (id: number, data: T.ProfilePayload) => owned<T.Profile>({ method: 'PUT', url: `/profiles/${id}`, data }),
  remove: (id: number) => owned<null>({ method: 'DELETE', url: `/profiles/${id}` }),
  setDefault: (id: number) => request<T.Profile>({ method: 'PUT', url: `/profiles/${id}/default` }),
}

/** 八字续看：带 pass 表示在已返回的结果内切换，不重复扣次。 */
export interface PassOptions {
  readingPass?: string | null
  onReadingPass?: (pass: string) => void
  silent?: boolean
}

export const readingApi = {
  create: (data: T.ReadingRequest, pass: PassOptions = {}) => owned<T.ReadingResult>({ method: 'POST', url: '/readings', data, ...pass }),
  batch: (data: T.BatchReadingRequest) => owned<T.BatchReadingResult>({ method: 'POST', url: '/readings/batch', data }),
  /** 《三命通会》独立参考：六十甲子日时断、纳音五行、特殊外格 */
  sanming: (data: T.SanmingRequest, pass: PassOptions = {}) => owned<T.SanmingResult>({ method: 'POST', url: '/readings/sanming', data, ...pass }),
  list: (params: T.ReadingQuery = {}, config: { silent?: boolean } = {}) =>
    owned<T.Page<T.ReadingListItem>>({ method: 'GET', url: '/readings', params, silent: config.silent }),
  get: (id: number, pass: PassOptions = {}) => owned<T.ReadingDetail>({ method: 'GET', url: `/readings/${id}`, ...pass }),
  remove: (id: number) => owned<null>({ method: 'DELETE', url: `/readings/${id}` }),
  favorite: (id: number, favorite: boolean) =>
    request<unknown>({ method: 'PUT', url: `/readings/${id}/favorite`, data: { favorite } }),
  share: (id: number, showBirthDate = false) =>
    request<T.ShareLink>({ method: 'POST', url: `/readings/${id}/share`, data: { showBirthDate } }),
  unshare: (id: number) => request<null>({ method: 'DELETE', url: `/readings/${id}/share` }),
  shared: (shareToken: string) =>
    request<T.SharedReport>({ method: 'GET', url: `/share/${encodeURIComponent(shareToken)}`, anonymous: true, silent: true }),
}
