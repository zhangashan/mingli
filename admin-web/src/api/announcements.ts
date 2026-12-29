import { request } from './http'
import { toPageData, type PageData, type PageQuery } from './quota'

export type AnnouncementType = 'NORMAL' | 'IMPORTANT' | 'MAINTENANCE'
export type AnnouncementStatus = 'DRAFT' | 'PUBLISHED' | 'OFFLINE'

export const ANNOUNCEMENT_TYPE_NAMES: Record<AnnouncementType, string> = {
  NORMAL: '普通',
  IMPORTANT: '重要',
  MAINTENANCE: '维护',
}
export const ANNOUNCEMENT_STATUS_NAMES: Record<AnnouncementStatus, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  OFFLINE: '已下线',
}

/** 契约 9.1：title 最多 60 字，content 最多 5000 字（按 Unicode 字符计数） */
export const ANNOUNCEMENT_TITLE_MAX = 60
export const ANNOUNCEMENT_CONTENT_MAX = 5000

export interface Announcement {
  id: number
  title: string
  /** 纯文本，按文本渲染，禁止 v-html */
  content: string
  type: AnnouncementType
  pinned: boolean
  status: AnnouncementStatus
  startAt: string | null
  endAt: string | null
  createdBy: number | null
  createdAt: string
  updatedAt: string
  publishedAt: string | null
}

export interface AnnouncementInput {
  title: string
  content: string
  type: AnnouncementType
  pinned: boolean
  /** YYYY-MM-DDTHH:mm:ss；修改时传空字符串表示清除 */
  startAt: string | null
  endAt: string | null
}

export interface AnnouncementQuery extends PageQuery {
  keyword?: string
  type?: '' | AnnouncementType
  status?: '' | AnnouncementStatus
}

const BASE = '/admin/announcements'

export const announcementApi = {
  list: (params: AnnouncementQuery): Promise<PageData<Announcement>> =>
    request<unknown>({ method: 'GET', url: BASE, params }).then((r) => toPageData<Announcement>(r, params.page, params.size)),
  create: (data: AnnouncementInput) => request<Announcement>({ method: 'POST', url: BASE, data, silent: true }),
  update: (id: number, data: AnnouncementInput) => request<Announcement>({ method: 'PUT', url: BASE + '/' + id, data, silent: true }),
  publish: (id: number) => request<Announcement>({ method: 'POST', url: BASE + '/' + id + '/publish', silent: true }),
  offline: (id: number) => request<Announcement>({ method: 'POST', url: BASE + '/' + id + '/offline', silent: true }),
  remove: (id: number) => request<unknown>({ method: 'DELETE', url: BASE + '/' + id, silent: true }),
}

/** 按 Unicode 字符（code point）计数，与后端一致 */
export function charCount(s: string): number {
  return [...s].length
}
