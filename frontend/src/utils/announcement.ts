import type { AnnouncementBrief, AnnouncementType } from '@/api/announcements'

export const NOTICE_TYPES: Record<AnnouncementType, { seal: string; label: string }> = {
  IMPORTANT: { seal: '要', label: '重要' },
  MAINTENANCE: { seal: '修', label: '维护' },
  NORMAL: { seal: '告', label: '公告' },
}

export interface TextPart { text: string; href?: string }

// 只取 ASCII 网址字符，遇到中文、空白即止
const URL_RE = /https:\/\/[A-Za-z0-9\-._~:/?#[\]@!$&'()*+,;=%]+/g

function trimUrl(url: string): string {
  let u = url
  for (;;) {
    const last = u[u.length - 1]
    if (/[.,;:!?'"]/.test(last)) u = u.slice(0, -1)
    else if (last === ')' && u.split('(').length < u.split(')').length) u = u.slice(0, -1)
    else if (last === ']' && u.split('[').length < u.split(']').length) u = u.slice(0, -1)
    else return u
  }
}

function validHttps(u: string): boolean {
  try {
    const p = new URL(u)
    return p.protocol === 'https:' && p.hostname.includes('.')
  } catch {
    return false
  }
}

/** 把纯文本拆成普通片段与 https 链接片段；http 链接保持为普通文本。 */
export function splitLinks(text: string): TextPart[] {
  const parts: TextPart[] = []
  let at = 0
  for (const m of text.matchAll(URL_RE)) {
    const start = m.index ?? 0
    const prev = text[start - 1] ?? ''
    // 嵌在其他网址或单词中的 https:// 不单独识别
    if (/[A-Za-z0-9_/=.:?&%-]/.test(prev)) continue
    const url = trimUrl(m[0])
    if (!validHttps(url)) continue
    if (start > at) parts.push({ text: text.slice(at, start) })
    parts.push({ text: url, href: url })
    at = start + url.length
  }
  if (at < text.length) parts.push({ text: text.slice(at) })
  return parts
}

export const oneLine = (text: string) => text.replace(/\s+/g, ' ').trim()
export const noticeDate = (t: string) => t.slice(0, 10) || '—'
export const noticeTime = (t: string) => t.slice(0, 16).replace('T', ' ') || '—'

const stamp = (a: AnnouncementBrief) => Date.parse(a.publishedAt) || 0
export function newest<T extends AnnouncementBrief>(list: T[]): T | null {
  return list.reduce<T | null>((best, a) => (!best || stamp(a) > stamp(best) || (stamp(a) === stamp(best) && a.id > best.id) ? a : best), null)
}
