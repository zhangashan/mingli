// 站点公开配置接口（用户站读取公告/维护/注册开关）。管理后台接口已迁移至独立后台 admin-web/。
import { request } from './http'
import type { SitePublicConfig } from './types'

type Raw = Record<string, unknown>
const obj = (v: unknown): Raw => (v && typeof v === 'object' ? (v as Raw) : {})
const str = (...vals: unknown[]): string => {
  for (const v of vals) if (typeof v === 'string' && v) return v
  for (const v of vals) if (typeof v === 'number') return String(v)
  return ''
}
const bool = (fallback: boolean, ...vals: unknown[]): boolean => {
  for (const v of vals) {
    if (typeof v === 'boolean') return v
    if (v === 'true' || v === 1 || v === '1') return true
    if (v === 'false' || v === 0 || v === '0') return false
  }
  return fallback
}

export function normalizeSiteConfig(raw: unknown): SitePublicConfig {
  const o = obj(raw)
  return {
    announcementEnabled: bool(false, o.announcementEnabled, o.announcementOn),
    announcementText: str(o.announcementText, o.announcement),
    maintenanceMode: bool(false, o.maintenanceMode, o.maintenanceEnabled),
    maintenanceMessage: str(o.maintenanceMessage, o.maintenanceText),
    registrationEnabled: bool(true, o.registrationEnabled, o.registerEnabled),
  }
}

export const DEFAULT_SITE_CONFIG: SitePublicConfig = {
  announcementEnabled: false,
  announcementText: '',
  maintenanceMode: false,
  maintenanceMessage: '',
  registrationEnabled: true,
}

export const siteApi = {
  publicConfig: async () =>
    normalizeSiteConfig(await request<unknown>({ method: 'GET', url: '/site/public-config', anonymous: true, silent: true })),
}
