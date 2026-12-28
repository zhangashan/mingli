import type { BirthInput, Chart, ChartOptions, ChildrenSchool, Gender, Level, Polarity, Relation, RelationType, Strength, Topic, TopicMeta } from '@/api/types'

export const STEMS = ['甲', '乙', '丙', '丁', '戊', '己', '庚', '辛', '壬', '癸']
export const BRANCHES = ['子', '丑', '寅', '卯', '辰', '巳', '午', '未', '申', '酉', '戌', '亥']
export const JIAZI = Array.from({ length: 60 }, (_, i) => STEMS[i % 10] + BRANCHES[i % 12])

export type Element = 'wood' | 'fire' | 'earth' | 'metal' | 'water'
const ELEMENT_OF: Record<string, Element> = {
  甲: 'wood', 乙: 'wood', 寅: 'wood', 卯: 'wood', 木: 'wood', WOOD: 'wood',
  丙: 'fire', 丁: 'fire', 巳: 'fire', 午: 'fire', 火: 'fire', FIRE: 'fire',
  戊: 'earth', 己: 'earth', 辰: 'earth', 戌: 'earth', 丑: 'earth', 未: 'earth', 土: 'earth', EARTH: 'earth',
  庚: 'metal', 辛: 'metal', 申: 'metal', 酉: 'metal', 金: 'metal', METAL: 'metal',
  壬: 'water', 癸: 'water', 亥: 'water', 子: 'water', 水: 'water', WATER: 'water',
}
export const ELEMENT_NAME: Record<Element, string> = { wood: '木', fire: '火', earth: '土', metal: '金', water: '水' }
export const elementOf = (value: string | null | undefined): Element | undefined => (value ? ELEMENT_OF[value] : undefined)
export const elClass = (value: string | null | undefined): string => {
  const el = elementOf(value)
  return el ? `el-${el}` : ''
}

export const TOPICS: TopicMeta[] = [
  { topic: 'OVERALL', name: '命盘总览', requiresYear: false, supportsSchool: false },
  { topic: 'YEAR', name: '流年运势', requiresYear: true, supportsSchool: false },
  { topic: 'DECADE', name: '十年大运', requiresYear: false, supportsSchool: false },
  { topic: 'MARRIAGE', name: '婚姻', requiresYear: false, supportsSchool: false },
  { topic: 'CHILDREN', name: '子女', requiresYear: false, supportsSchool: true },
  { topic: 'CAREER', name: '事业', requiresYear: false, supportsSchool: false },
  { topic: 'WEALTH', name: '财运', requiresYear: false, supportsSchool: false },
  { topic: 'PARENTS', name: '父母', requiresYear: false, supportsSchool: false },
  { topic: 'SIBLINGS', name: '兄弟', requiresYear: false, supportsSchool: false },
  { topic: 'HEALTH', name: '健康', requiresYear: false, supportsSchool: false },
  { topic: 'PERSONALITY', name: '性情', requiresYear: false, supportsSchool: false },
  { topic: 'MIGRATION', name: '迁移与外出', requiresYear: false, supportsSchool: false },
  { topic: 'TIAO_HOU', name: '穷通调候', requiresYear: false, supportsSchool: false },
]

export const TOPIC_GLYPH: Record<Topic, string> = {
  OVERALL: '总', YEAR: '岁', DECADE: '运', MARRIAGE: '姻', CHILDREN: '嗣', CAREER: '仕',
  WEALTH: '财', PARENTS: '亲', SIBLINGS: '昆', HEALTH: '康', PERSONALITY: '性', MIGRATION: '迁', TIAO_HOU: '候',
}

export function parseTopic(value: unknown): Topic | null {
  const upper = String(value ?? '').toUpperCase()
  return TOPICS.find((t) => t.topic === upper)?.topic ?? null
}

export const GENDER_TEXT: Record<Gender, string> = { MALE: '乾造', FEMALE: '坤造' }
export const SCHOOL_TEXT: Record<ChildrenSchool, string> = { ZHENQUAN_GUANSHA: '官煞派', DITIAN_SHISHANG: '食伤派' }
export const SCHOOL_FULL: Record<ChildrenSchool, string> = {
  ZHENQUAN_GUANSHA: '《子平真诠》官煞派',
  DITIAN_SHISHANG: '《滴天髓》食伤派',
}
export const RELATION_TEXT: Record<Relation, string> = { SELF: '本人', FAMILY: '家人', FRIEND: '朋友', OTHER: '其他' }
export const STRENGTH_TEXT: Record<Strength, string> = {
  VERY_STRONG: '极旺', STRONG: '偏旺', BALANCED: '中和', WEAK: '偏弱', VERY_WEAK: '极弱',
}
export const LEVEL_TEXT: Record<Level, string> = { GOOD: '顺遂', FAIR: '平稳', MIXED: '参半', CAUTION: '谨慎' }
export const POLARITY_TEXT: Record<Polarity, string> = { POSITIVE: '吉', NEUTRAL: '平', NEGATIVE: '阻', CAUTION: '慎' }
export const CHART_RELATION_TEXT: Record<RelationType, string> = {
  HE: '天干五合', LIUHE: '六合', SANHE: '三合', SANHUI: '三会', CHONG: '冲', XING: '刑', HAI: '害',
}
export const WEIGHT_TEXT = { MAIN: '本气', MIDDLE: '中气', RESIDUAL: '余气' } as const

export const LUNAR_MONTHS = ['正月', '二月', '三月', '四月', '五月', '六月', '七月', '八月', '九月', '十月', '冬月', '腊月']
export const LUNAR_DAYS = Array.from({ length: 30 }, (_, i) => {
  const n = i + 1
  const d = ['十', '一', '二', '三', '四', '五', '六', '七', '八', '九']
  if (n <= 10) return '初' + d[n % 10]
  if (n < 20) return '十' + d[n % 10]
  if (n === 20) return '二十'
  if (n < 30) return '廿' + d[n % 10]
  return '三十'
})

export function defaultBirth(): BirthInput {
  return {
    calendarType: 'SOLAR',
    gender: 'MALE',
    solarDate: null,
    lunarYear: null,
    lunarMonth: null,
    lunarDay: null,
    lunarLeapMonth: false,
    birthTime: null,
    hourUnknown: false,
    pillars: null,
    birthYear: null,
  }
}

export function defaultOptions(): ChartOptions {
  return { trueSolarTime: false, birthplace: null, childrenSchool: 'ZHENQUAN_GUANSHA' }
}

/** Normalize a BirthInput so only the fields relevant to its calendarType are sent. */
export function normalizeBirth(input: Partial<BirthInput>): BirthInput {
  const b: BirthInput = { ...defaultBirth(), ...input }
  const out = defaultBirth()
  out.calendarType = b.calendarType
  out.gender = b.gender
  out.hourUnknown = !!b.hourUnknown
  out.birthTime = b.hourUnknown ? null : b.birthTime || null
  if (b.calendarType === 'SOLAR') out.solarDate = b.solarDate || null
  if (b.calendarType === 'LUNAR') {
    out.lunarYear = b.lunarYear
    out.lunarMonth = b.lunarMonth
    out.lunarDay = b.lunarDay
    out.lunarLeapMonth = !!b.lunarLeapMonth
  }
  if (b.calendarType === 'PILLARS') {
    out.birthTime = null
    out.birthYear = b.birthYear || null
    out.pillars = b.pillars ? { ...b.pillars, hour: b.hourUnknown ? null : b.pillars.hour } : null
  }
  return out
}

export function normalizeOptions(input: Partial<ChartOptions> | null | undefined): ChartOptions {
  const o = { ...defaultOptions(), ...(input ?? {}) }
  return { ...o, birthplace: o.trueSolarTime ? o.birthplace : null }
}

export function validateBirth(b: BirthInput): string | null {
  if (!b.gender) return '请选择性别'
  if (b.calendarType === 'SOLAR' && !b.solarDate) return '请选择公历出生日期'
  if (b.calendarType === 'LUNAR' && !(b.lunarYear && b.lunarMonth && b.lunarDay)) return '请完整填写农历出生日期'
  if (b.calendarType === 'PILLARS') {
    const p = b.pillars
    if (!p || !p.year || !p.month || !p.day || (!b.hourUnknown && !p.hour)) return '请完整选择四柱干支'
    return null
  }
  if (!b.hourUnknown && !b.birthTime) return '请填写出生时间，或勾选“时辰不详”'
  return null
}

export function validateOptions(o: ChartOptions): string | null {
  if (o.trueSolarTime && (!o.birthplace || (o.birthplace.longitude == null && !o.birthplace.code))) {
    return '开启真太阳时后请选择出生地'
  }
  return null
}

export function pillarsText(chart: Chart): string {
  const { year, month, day, hour } = chart.pillars
  return [year, month, day, hour].filter(Boolean).map((p) => p!.ganZhi).join(' ')
}

/**
 * 档案展示用的四柱文本。列表接口未返回 pillarsText 时兜底：
 * 直接输入八字的档案用其自身干支；否则返回空串，由展示组件给出占位。
 */
export function profilePillarsText(p: { pillarsText?: string | null; birth?: BirthInput | null }): string {
  const text = (p.pillarsText ?? '').trim()
  if (text) return text
  const b = p.birth
  if (b?.calendarType === 'PILLARS' && b.pillars) {
    return [b.pillars.year, b.pillars.month, b.pillars.day, b.hourUnknown ? null : b.pillars.hour].filter(Boolean).join(' ')
  }
  return ''
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  return value.slice(0, 16).replace('T', ' ')
}

export function currentYear(): number {
  return new Date(Date.now() + 8 * 3600_000).getUTCFullYear()
}
