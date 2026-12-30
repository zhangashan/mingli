import type { RouteLocationRaw } from 'vue-router'

export const MODULE_KEYS = ['BAZI', 'MEIHUA', 'QIONGTONG', 'LIUYAO', 'XIAOLIUREN', 'SANMING', 'ZIWEI'] as const
export type ModuleKey = (typeof MODULE_KEYS)[number]
export type ModuleFlags = Record<ModuleKey, boolean>

export const MODULE_NAMES: Record<ModuleKey, string> = {
  BAZI: '八字排盘',
  MEIHUA: '梅花易数',
  QIONGTONG: '穷通调候',
  LIUYAO: '六爻纳甲',
  XIAOLIUREN: '小六壬起课',
  SANMING: '《三命通会》',
  ZIWEI: '紫微斗数',
}

export const MODULE_DISABLED_CODE = 40306
export const MODULE_DISABLED_TEXT = '该功能暂未开放'

export const allModulesOn = (): ModuleFlags =>
  Object.fromEntries(MODULE_KEYS.map((k) => [k, true])) as ModuleFlags

export function isModuleKey(v: unknown): v is ModuleKey {
  return MODULE_KEYS.includes(v as ModuleKey)
}

/** 只有明确为 false 才视为关闭；缺省或格式异常一律按开启处理。 */
export function normalizeModules(raw: unknown): ModuleFlags {
  const flags = allModulesOn()
  if (Array.isArray(raw)) {
    for (const it of raw as { key?: unknown; enabled?: unknown }[]) {
      const k = String(it?.key ?? '').toUpperCase()
      if (isModuleKey(k) && it.enabled === false) flags[k] = false
    }
  } else if (raw && typeof raw === 'object') {
    for (const [key, v] of Object.entries(raw)) {
      const k = key.toUpperCase()
      if (isModuleKey(k) && (v === false || v === 'false' || v === 0)) flags[k] = false
    }
  }
  return flags
}

/** 穷通调候、三命通会与八字共用 /bazi 及 /readings，按 topic 区分。 */
export function moduleOfTopic(topic: unknown): ModuleKey {
  const t = String(topic ?? '').toUpperCase()
  return t === 'TIAO_HOU' ? 'QIONGTONG' : t === 'SANMING' ? 'SANMING' : 'BAZI'
}

/**
 * 进入某页面需开放的板块；空数组表示不受开关限制。
 * 已保存记录（/report/:id）、分享页与档案按契约不受开关影响。
 */
export function modulesOfPath(fullPath: string, queryTopic?: unknown): ModuleKey[] {
  const [rawPath, search = ''] = fullPath.split('#')[0].split('?')
  const path = rawPath.toLowerCase().replace(/\/+$/, '') || '/'
  const topic = queryTopic ?? new URLSearchParams(search).get('topic')
  switch (path) {
    case '/bazi': return [moduleOfTopic(topic)]
    case '/hepan':
    case '/deep-report': return ['BAZI']
    case '/meihua': return ['MEIHUA']
    case '/liuyao': return ['LIUYAO']
    case '/xiaoliuren': return ['XIAOLIUREN']
    case '/ziwei': return ['ZIWEI']
  }
  if (path.startsWith('/reading/')) return [moduleOfTopic(decodeSafe(path.slice(9)))]
  return []
}

function decodeSafe(s: string) {
  try { return decodeURIComponent(s) } catch { return s }
}

export function modulesOfRoute(to: RouteLocationRaw): ModuleKey[] {
  if (typeof to === 'string') return modulesOfPath(to)
  return 'path' in to && to.path ? modulesOfPath(to.path, (to as { query?: Record<string, unknown> }).query?.topic ?? '') : []
}

/** 由接口路径与请求体推断其所属板块，无法判断时返回 null。 */
export function moduleOfApi(url: string, data: unknown): ModuleKey | null {
  const hinted = data && typeof data === 'object' ? String((data as { module?: unknown }).module ?? (data as { key?: unknown }).key ?? '').toUpperCase() : ''
  if (isModuleKey(hinted)) return hinted
  if (/^\/readings\/(hepan|deep-report\/)/.test(url)) return 'BAZI'
  if (/^\/(meta\/)?meihua\//.test(url)) return 'MEIHUA'
  if (/^\/(meta\/)?liuyao\//.test(url)) return 'LIUYAO'
  if (/^\/xiaoliuren\//.test(url)) return 'XIAOLIUREN'
  if (/^\/ziwei\//.test(url)) return 'ZIWEI'
  if (/^\/(meta\/sanming\/|readings\/sanming)/.test(url)) return 'SANMING'
  return null
}

/** 后端 40306 的 message 形如「「八字排盘」暂未开放」，据此识别板块最准确。 */
export function moduleOfMessage(message: string): ModuleKey | null {
  const label = /「(.+?)」/.exec(message)?.[1]
  return MODULE_KEYS.find((k) => MODULE_NAMES[k] === label) ?? null
}

export function moduleOfReadingBody(url: string, body: unknown): ModuleKey | null {
  if (url !== '/readings') return null
  let b = body
  if (typeof b === 'string') { try { b = JSON.parse(b) } catch { return null } }
  const topic = (b as { topic?: unknown } | null)?.topic
  return topic ? moduleOfTopic(topic) : null
}
