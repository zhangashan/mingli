import { normalizeModules, type ModuleFlags } from '@/utils/modules'
import { isMockMode } from '@/utils/storage'
import { request } from './http'

/** public-config 中新增的联系二维码与板块开关。 */
export interface SiteExtras {
  contactQrUrl: string
  modules: ModuleFlags
}

/** 仅接受站内绝对路径与 HTTP(S) 图片地址。 */
export function safeImageUrl(raw: unknown): string {
  const v = typeof raw === 'string' ? raw.trim() : ''
  if (!v) return ''
  if (import.meta.env.DEV && isMockMode() && v.startsWith('data:image/')) return v
  if (/^\/(?![/\\])/.test(v) && !v.includes('\\')) return v
  try {
    const u = new URL(v)
    return (u.protocol === 'https:' || u.protocol === 'http:') && /^https?:\/\//i.test(v) ? u.href : ''
  } catch {
    return ''
  }
}

export function normalizeExtras(raw: unknown): SiteExtras {
  const o = (raw && typeof raw === 'object' ? raw : {}) as Record<string, unknown>
  return { contactQrUrl: safeImageUrl(o.contactQrUrl), modules: normalizeModules(o.modules) }
}

export interface RedeemResult { grantQuota: number; remaining: number }

export const giftApi = {
  redeem: (code: string) => request<RedeemResult>({ method: 'POST', url: '/gift-codes/redeem', data: { code }, silent: true }),
}
