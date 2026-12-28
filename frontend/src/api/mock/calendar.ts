import type { BirthInput, ChartOptions } from '../types'
import { BRANCHES, JIAZI, STEMS } from '@/utils/bazi'

/**
 * Mock-only calendar conversion (公历 / 农历 -> 四柱).
 * Used so the mock 排盘接口 returns pillars that follow the user's input.
 * The real conversion is done by the backend.
 */

export class CalendarError extends Error {
  constructor(public code: number, message: string) { super(message) }
}

const LUNAR_NAMES = ['First', 'Second', 'Third', 'Fourth', 'Fifth', 'Sixth', 'Seventh', 'Eighth', 'Ninth', 'Tenth', 'Eleventh', 'Twelfth']
const lunarFmt = new Intl.DateTimeFormat('en-u-ca-chinese', { year: 'numeric', month: 'long', day: 'numeric', timeZone: 'UTC' })

interface LunarDate { year: number; month: number; day: number; leap: boolean }

function solarToLunar(utcMs: number): LunarDate {
  const parts = lunarFmt.formatToParts(new Date(utcMs))
  const monthText = parts.find((p) => p.type === 'month')?.value ?? ''
  const leap = /bis/i.test(monthText)
  const base = monthText.replace(/bis/i, '').trim().split(/\s+/)[0]
  return {
    year: Number((parts as { type: string; value: string }[]).find((p) => p.type === 'relatedYear')?.value),
    month: LUNAR_NAMES.indexOf(base) + 1,
    day: Number(parts.find((p) => p.type === 'day')?.value),
    leap,
  }
}

const lunarCache = new Map<string, string | null>()

/** Returns the Gregorian date (YYYY-MM-DD) of a lunar date, or null if that lunar date does not exist. */
export function lunarToSolar(year: number, month: number, day: number, leap: boolean): string | null {
  const key = `${year}-${month}-${day}-${leap ? 1 : 0}`
  if (lunarCache.has(key)) return lunarCache.get(key)!
  let found: string | null = null
  const start = Date.UTC(year, 0, 1)
  for (let i = 0; i < 430; i++) {
    const t = start + i * 86400_000
    const l = solarToLunar(t)
    if (l.year === year && l.month === month && l.day === day && l.leap === leap) {
      found = new Date(t).toISOString().slice(0, 10)
      break
    }
    if (l.year > year) break
  }
  lunarCache.set(key, found)
  return found
}

const TERM_NAMES = ['小寒', '大寒', '立春', '雨水', '惊蛰', '春分', '清明', '谷雨', '立夏', '小满', '芒种', '夏至', '小暑', '大暑', '立秋', '处暑', '白露', '秋分', '寒露', '霜降', '立冬', '小雪', '大雪', '冬至']
// Rough day-of-year of each term, used only as the starting guess for the search.
const TERM_GUESS_DAY = [5, 20, 35, 50, 65, 80, 95, 110, 126, 141, 157, 172, 188, 204, 220, 235, 251, 266, 281, 296, 311, 326, 341, 356]
const RAD = Math.PI / 180

/** Apparent solar ecliptic longitude (degrees), low-precision solar theory, a few arc-minutes. */
function sunLongitude(jd: number): number {
  const T = (jd - 2451545.0) / 36525
  const L0 = 280.46646 + 36000.76983 * T + 0.0003032 * T * T
  const M = 357.52911 + 35999.05029 * T - 0.0001537 * T * T
  const C = (1.914602 - 0.004817 * T - 0.000014 * T * T) * Math.sin(M * RAD) + (0.019993 - 0.000101 * T) * Math.sin(2 * M * RAD) + 0.000289 * Math.sin(3 * M * RAD)
  const omega = 125.04 - 1934.136 * T
  const lon = L0 + C - 0.00569 - 0.00478 * Math.sin(omega * RAD)
  return ((lon % 360) + 360) % 360
}

const termCache = new Map<string, number>()

/** UTC milliseconds of solar term n (0 = 小寒 … 2 = 立春 … 22 = 大雪) in Gregorian year. */
function termInstant(year: number, n: number): number {
  const key = year + ':' + n
  const hit = termCache.get(key)
  if (hit !== undefined) return hit
  const target = (285 + 15 * n) % 360
  const diff = (ms: number) => {
    let d = sunLongitude(ms / 86400_000 + 2440587.5) - target
    if (d > 180) d -= 360
    if (d < -180) d += 360
    return d
  }
  const guess = Date.UTC(year, 0, 1) + (TERM_GUESS_DAY[n] - 1) * 86400_000
  let lo = guess - 20 * 86400_000
  let hi = guess + 20 * 86400_000
  for (let i = 0; i < 50; i++) {
    const mid = (lo + hi) / 2
    if (diff(mid) < 0) lo = mid
    else hi = mid
  }
  const t = (lo + hi) / 2
  termCache.set(key, t)
  return t
}

function jdn(y: number, m: number, d: number): number {
  const a = Math.floor((14 - m) / 12)
  const y2 = y + 4800 - a
  const m2 = m + 12 * a - 3
  return d + Math.floor((153 * m2 + 2) / 5) + 365 * y2 + Math.floor(y2 / 4) - Math.floor(y2 / 100) + Math.floor(y2 / 400) - 32045
}

const mod = (n: number, m: number) => ((n % m) + m) % m
const pad = (n: number) => String(n).padStart(2, '0')

export interface ResolvedBirth {
  /** Gregorian calendar date of birth, Beijing time, YYYY-MM-DD */
  solarDate: string
  /** Beijing clock time HH:mm (null when 时辰不详) */
  clock: string | null
  lunar: LunarDate
}

/** Resolve the Gregorian date behind a SOLAR / LUNAR input. Throws CalendarError for impossible dates. */
export function resolveBirth(b: BirthInput): ResolvedBirth {
  let solarDate: string
  if (b.calendarType === 'LUNAR') {
    const y = b.lunarYear ?? 0
    const m = b.lunarMonth ?? 0
    const d = b.lunarDay ?? 0
    if (y < 1900 || y > 2100 || m < 1 || m > 12 || d < 1 || d > 30) throw new CalendarError(40002, '农历日期无效')
    const s = lunarToSolar(y, m, d, !!b.lunarLeapMonth)
    if (!s) throw new CalendarError(40002, b.lunarLeapMonth ? `农历${y}年没有闰${m}月或该闰月无此日` : '农历日期不存在')
    solarDate = s
  } else {
    solarDate = b.solarDate ?? ''
    if (!/^\d{4}-\d{2}-\d{2}$/.test(solarDate)) throw new CalendarError(40001, '日期格式错误')
    const [y, m, d] = solarDate.split('-').map(Number)
    const dt = new Date(Date.UTC(y, m - 1, d))
    if (dt.getUTCFullYear() !== y || dt.getUTCMonth() !== m - 1 || dt.getUTCDate() !== d) throw new CalendarError(40001, '公历日期不存在')
    if (y < 1900 || y > 2100) throw new CalendarError(40001, '出生日期超出支持范围（1900–2100）')
  }
  const [y, m, d] = solarDate.split('-').map(Number)
  const clock = b.hourUnknown ? null : b.birthTime && /^\d{2}:\d{2}/.test(b.birthTime) ? b.birthTime.slice(0, 5) : null
  if (!b.hourUnknown && !clock) throw new CalendarError(40001, '请填写出生时间，或勾选“时辰不详”')
  return { solarDate, clock, lunar: solarToLunar(Date.UTC(y, m - 1, d)) }
}

export interface PillarResult {
  year: string
  month: string
  day: string
  hour: string | null
  solarDate: string
  /** Beijing wall-clock datetime used for the pillars, YYYY-MM-DDTHH:mm */
  beijing: string
  /** Datetime after true-solar correction, or null */
  effective: string
  trueSolarApplied: boolean
  solarTerm: string
  daysAfterTerm: number
  baziYear: number
  lunar: LunarDate
}

/**
 * Compute the four pillars for a resolved solar birth.
 * - 年柱 changes at 立春; 月柱 changes at the 节 (立春、惊蛰、…、小寒).
 * - 日柱 follows the civil date (晚子时 does not advance the day, matching lateZiDayPolicy NO_CHANGE).
 * - 真太阳时: longitude correction (经度 − 120°) × 4 分钟, same as the existing mock.
 */
export function computePillars(resolved: ResolvedBirth, b: BirthInput, o: ChartOptions): PillarResult {
  const [sy, sm, sd] = resolved.solarDate.split('-').map(Number)
  const clock = resolved.clock ?? '12:00'
  const [hh, mm] = clock.split(':').map(Number)
  // Work in "Beijing wall clock expressed as UTC ms" so comparisons with terms are consistent.
  const beijingMs = Date.UTC(sy, sm - 1, sd, hh, mm)
  const lng = o.birthplace?.longitude
  const applied = !!o.trueSolarTime && lng != null && !b.hourUnknown
  const effMs = applied ? beijingMs + Math.round((lng! - 120) * 4) * 60000 : beijingMs
  const eff = new Date(effMs)
  const ey = eff.getUTCFullYear()
  const em = eff.getUTCMonth() + 1
  const ed = eff.getUTCDate()
  const eh = eff.getUTCHours()
  const emin = eff.getUTCMinutes()

  // Compare instants in UTC: term table is UTC, effMs is Beijing wall clock.
  const instant = effMs - 8 * 3600_000

  // 立春 of the effective Gregorian year decides the 年柱.
  const lichun = termInstant(ey, 2)
  const baziYear = instant >= lichun ? ey : ey - 1
  const yearIdx = mod(baziYear - 4, 60)

  // Find the latest 节 at or before the instant.
  const jie: { n: number; branch: number }[] = [
    { n: 0, branch: 1 }, { n: 2, branch: 2 }, { n: 4, branch: 3 }, { n: 6, branch: 4 }, { n: 8, branch: 5 }, { n: 10, branch: 6 },
    { n: 12, branch: 7 }, { n: 14, branch: 8 }, { n: 16, branch: 9 }, { n: 18, branch: 10 }, { n: 20, branch: 11 }, { n: 22, branch: 0 },
  ]
  let best: { t: number; n: number; branch: number } | null = null
  for (const y of [ey - 1, ey, ey + 1]) {
    for (const j of jie) {
      const t = termInstant(y, j.n)
      if (t <= instant && (!best || t > best.t)) best = { t, n: j.n, branch: j.branch }
    }
  }
  const monthBranch = best!.branch
  // 五虎遁: 寅月天干
  const yinStem = mod((yearIdx % 10) % 5 * 2 + 2, 10)
  const monthOffset = mod(monthBranch - 2, 12)
  const monthStem = mod(yinStem + monthOffset, 10)
  const monthIdx = JIAZI.findIndex((gz) => gz === STEMS[monthStem] + BRANCHES[monthBranch])

  const dayIdx = mod(jdn(ey, em, ed) + 49, 60)
  const dayStem = dayIdx % 10

  let hour: string | null = null
  if (!b.hourUnknown) {
    const minutes = eh * 60 + emin
    const hourBranch = Math.floor(mod(minutes + 60, 1440) / 120)
    // 五鼠遁
    const ziStem = mod((dayStem % 5) * 2, 10)
    hour = STEMS[mod(ziStem + hourBranch, 10)] + BRANCHES[hourBranch]
  }

  const fmt = (dt: Date) => `${dt.getUTCFullYear()}-${pad(dt.getUTCMonth() + 1)}-${pad(dt.getUTCDate())}T${pad(dt.getUTCHours())}:${pad(dt.getUTCMinutes())}`
  return {
    year: JIAZI[yearIdx],
    month: JIAZI[monthIdx],
    day: JIAZI[dayIdx],
    hour,
    solarDate: resolved.solarDate,
    beijing: `${resolved.solarDate}T${clock}`,
    effective: fmt(eff),
    trueSolarApplied: applied,
    solarTerm: TERM_NAMES[best!.n],
    daysAfterTerm: Math.max(0, Math.floor((instant - best!.t) / 86400_000)),
    baziYear,
    lunar: resolved.lunar,
  }
}
