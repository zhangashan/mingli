import type { Polarity, XlrMoment } from '@/api'

export const EL_CLASS: Record<string, string> = { 木: 'el-wood', 火: 'el-fire', 土: 'el-earth', 金: 'el-metal', 水: 'el-water' }
export const POL_TEXT: Record<Polarity, string> = { POSITIVE: '吉', NEUTRAL: '平', NEGATIVE: '凶', CAUTION: '慎' }
export const REL_LABEL: Record<string, string> = { 生: '受生', 助: '受助', 克: '受克', 泄: '受泄', 耗: '受耗', 空: '天空' }
export const REL_TONE: Record<string, string> = { 生: 'lv-GOOD', 助: 'lv-GOOD', 克: 'lv-CAUTION', 泄: 'lv-MIXED', 耗: 'lv-MIXED', 空: '' }

export const LUNAR_MONTHS = ['正月', '二月', '三月', '四月', '五月', '六月', '七月', '八月', '九月', '十月', '冬月', '腊月']
export const LUNAR_DAYS = Array.from({ length: 30 }, (_, i) => {
  const n = '一二三四五六七八九十'
  if (i < 10) return '初' + n[i]
  if (i < 19) return '十' + n[i - 10]
  if (i === 19) return '二十'
  if (i < 29) return '廿' + n[i - 20]
  return '三十'
})

export function nowMoment(): XlrMoment {
  const d = new Date(Date.now() + 8 * 3600_000).toISOString()
  return { calendarType: 'SOLAR', solarDate: d.slice(0, 10), time: d.slice(11, 16), hourBranch: null }
}

export function branchOfTime(time: string): number {
  const h = Number(time.slice(0, 2)) || 0
  return (Math.floor((h + 1) / 2) % 12) + 1
}

export function momentPayload(m: XlrMoment): XlrMoment {
  const base = { time: m.time || null, hourBranch: m.hourBranch ?? null }
  return m.calendarType === 'SOLAR'
    ? { calendarType: 'SOLAR', solarDate: m.solarDate, ...base }
    : { calendarType: 'LUNAR', lunarYear: m.lunarYear || null, lunarMonth: m.lunarMonth, lunarDay: m.lunarDay, lunarLeapMonth: !!m.lunarLeapMonth, ...base }
}
