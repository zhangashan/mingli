import { request } from './http'
import type { Page } from './types'

export type AnnouncementType = 'NORMAL' | 'IMPORTANT' | 'MAINTENANCE'

export interface AnnouncementBrief {
  id: number
  title: string
  type: AnnouncementType
  pinned: boolean
  publishedAt: string
}

export interface Announcement extends AnnouncementBrief {
  /** 纯文本，保留换行 */
  content: string
  startAt: string | null
  endAt: string | null
}

/** public-config.announcements */
export interface AnnouncementSummary {
  activeCount: number
  /** 按列表顺序的前 3 条摘要 */
  latest: AnnouncementBrief[]
  /** 最近发布的 20 条 id，不区分是否置顶 */
  recentIds: number[]
  /** 最新发布的生效重要公告，不区分是否置顶 */
  latestImportantId: number | null
}

const toId = (v: unknown) => {
  const id = typeof v === 'number' || (typeof v === 'string' && v) ? Number(v) : NaN
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

const TYPES: AnnouncementType[] = ['NORMAL', 'IMPORTANT', 'MAINTENANCE']

function brief(raw: AnnouncementBrief): AnnouncementBrief {
  return {
    id: Number(raw.id),
    title: String(raw.title ?? ''),
    type: TYPES.includes(raw.type) ? raw.type : 'NORMAL',
    pinned: raw.pinned === true,
    publishedAt: String(raw.publishedAt ?? ''),
  }
}

const normalize = (raw: Announcement): Announcement => ({ ...brief(raw), content: String(raw.content ?? ''), startAt: raw.startAt ?? null, endAt: raw.endAt ?? null })

/** 缺少该字段或结构异常时返回 null，前端不展示公告入口。 */
export function normalizeSummary(raw: unknown): AnnouncementSummary | null {
  const s = (raw as { announcements?: Partial<AnnouncementSummary> } | null)?.announcements
  if (!s || !Array.isArray(s.latest)) return null
  const latest = s.latest.filter((x) => x && Number.isFinite(Number(x.id))).slice(0, 3).map(brief)
  const recentIds = Array.isArray(s.recentIds) ? s.recentIds.map(toId).filter((id): id is number => id !== null) : []
  return { activeCount: Number(s.activeCount) || 0, latest, recentIds, latestImportantId: toId(s.latestImportantId) }
}

/** 公开接口。分页沿用用户站约定：page 从 1 开始，返回 { list, page, size, total }。 */
export const announcementApi = {
  list: async (page: number, size: number, type?: AnnouncementType): Promise<Page<Announcement>> => {
    const res = await request<Page<Announcement>>({ method: 'GET', url: '/announcements', params: type ? { page, size, type } : { page, size }, anonymous: true, silent: true })
    if (!res || !Array.isArray(res.list)) throw new Error('公告列表格式异常')
    return { ...res, list: res.list.map(normalize), total: Number(res.total) || 0 }
  },
  get: async (id: number): Promise<Announcement> =>
    normalize(await request<Announcement>({ method: 'GET', url: '/announcements/' + id, anonymous: true, silent: true })),
}
