import { ensureGuestSession, request } from './http'

/** HEPAN 为预留的合盘板块，待与合盘分支合并后接通 */
export type HistoryModule = 'BAZI' | 'SANMING' | 'QIONGTONG' | 'MEIHUA' | 'LIUYAO' | 'XIAOLIUREN' | 'HEPAN'
export interface Page<T> { list: T[]; page: number; size: number; total: number }

export interface HistoryItem {
  id: number
  module: HistoryModule
  moduleName: string
  topic: string | null
  title: string
  inputSummary: string | null
  resultSummary: string | null
  recordId: number | null
  hasNote: boolean
  /** 合盘专用：甲方、乙方输入摘要；其他板块为 null */
  partyASummary: string | null
  partyBSummary: string | null
  createdAt: string
}
export interface HistoryDetail extends Omit<HistoryItem, 'hasNote'> {
  recordAvailable: boolean
  partyASummary: string | null
  partyBSummary: string | null
  input: unknown
  result: unknown
  readingPass: string | null
}

export type FavoriteKind = 'CONCLUSION' | 'CLASSIC'
export interface FavoriteItem {
  id: number
  kind: FavoriteKind
  module: string | null
  title: string | null
  content: string
  sourceLabel: string | null
  refKey: string | null
  historyId: number | null
  createdAt: string
}
export interface FavoritePayload {
  kind: FavoriteKind
  module?: string | null
  title?: string | null
  content: string
  sourceLabel?: string | null
  refKey?: string | null
  historyId?: number | null
}

export type NoteTarget = 'HISTORY' | 'PROFILE'
export interface NoteItem {
  id: number
  targetType: NoteTarget
  targetId: number
  targetTitle: string | null
  targetExists: boolean
  content: string
  createdAt: string
  updatedAt: string
}

export interface CheckinStatus {
  enabled: boolean
  reward: number
  checkedInToday: boolean
  streak: number
  today: string
  monthCheckins: number
  monthDates: string[]
  remaining: number | null
}
export interface CheckinResult { date: string; reward: number; streak: number; remaining: number }

export interface TermInfo { name: string; time: string; jie: boolean }
export interface Almanac {
  date: string
  weekday: string
  lunarText: string
  lunarYearGanzhi: string
  lunarMonth: number
  lunarDay: number
  leapMonth: boolean
  zodiac: string
  year: { ganZhi: string; gan: string; zhi: string }
  month: { ganZhi: string; gan: string; zhi: string }
  day: { ganZhi: string; gan: string; zhi: string }
  currentTerm: TermInfo | null
  nextTerm: TermInfo | null
  previousTerm: TermInfo | null
  yearTerms: TermInfo[]
  monthDays: { date: string; dayGanzhi: string; lunarText: string }[]
  note: string
}

async function owned<R>(config: Parameters<typeof request>[0]): Promise<R> {
  await ensureGuestSession()
  return request<R>(config)
}

export const historyApi = {
  list: (params: { module?: string; page?: number; size?: number } = {}) =>
    owned<Page<HistoryItem>>({ method: 'GET', url: '/history', params }),
  open: (id: number) => owned<HistoryDetail>({ method: 'GET', url: `/history/${id}` }),
  remove: (id: number) => owned<null>({ method: 'DELETE', url: `/history/${id}` }),
}

export const favoriteApi = {
  list: (params: { kind?: string; page?: number; size?: number } = {}) =>
    owned<Page<FavoriteItem>>({ method: 'GET', url: '/favorites', params }),
  add: (data: FavoritePayload) => owned<FavoriteItem>({ method: 'POST', url: '/favorites', data }),
  remove: (id: number) => owned<null>({ method: 'DELETE', url: `/favorites/${id}` }),
}

export const noteApi = {
  list: (params: { targetType?: string; page?: number; size?: number } = {}) =>
    owned<Page<NoteItem>>({ method: 'GET', url: '/notes', params }),
  of: (type: NoteTarget, id: number) => owned<NoteItem | null>({ method: 'GET', url: `/notes/target/${type}/${id}`, silent: true }),
  save: (type: NoteTarget, id: number, content: string) =>
    owned<NoteItem | null>({ method: 'PUT', url: `/notes/target/${type}/${id}`, data: { content } }),
  remove: (id: number) => owned<null>({ method: 'DELETE', url: `/notes/${id}` }),
}

export const checkinApi = {
  status: (month?: string) => request<CheckinStatus>({ method: 'GET', url: '/checkin', params: month ? { month } : undefined }),
  checkin: () => request<CheckinResult>({ method: 'POST', url: '/checkin' }),
}

export const almanacApi = {
  get: (date?: string) => request<Almanac>({ method: 'GET', url: '/almanac', params: date ? { date } : undefined, anonymous: true }),
}

export const MODULE_NAMES: Record<HistoryModule, string> = {
  BAZI: '八字', SANMING: '三命通会', QIONGTONG: '穷通调候', MEIHUA: '梅花易数', LIUYAO: '六爻', XIAOLIUREN: '小六壬',
  HEPAN: '合盘',
}

export function formatTime(s: string | null | undefined): string {
  if (!s) return ''
  return s.replace('T', ' ').replace(/([+-]\d{2}:\d{2})$/, '').slice(0, 16)
}
