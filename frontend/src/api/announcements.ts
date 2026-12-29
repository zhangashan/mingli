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

/** public-config.announcements：生效条数与按列表顺序的前 3 条摘要 */
export interface AnnouncementSummary { activeCount: number; latest: AnnouncementBrief[] }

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
  return { activeCount: Number(s.activeCount) || 0, latest }
}

/** 公开接口。分页沿用用户站约定：page 从 1 开始，返回 { list, page, size, total }。 */
export const announcementApi = {
  list: async (page: number, size: number): Promise<Page<Announcement>> => {
    const res = await request<Page<Announcement>>({ method: 'GET', url: '/announcements', params: { page, size }, anonymous: true, silent: true })
    if (!res || !Array.isArray(res.list)) throw new Error('公告列表格式异常')
    return { ...res, list: res.list.map(normalize), total: Number(res.total) || 0 }
  },
  get: async (id: number): Promise<Announcement> =>
    normalize(await request<Announcement>({ method: 'GET', url: '/announcements/' + id, anonymous: true, silent: true })),
}
