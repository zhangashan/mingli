import type {
  Citation, MeihuaCitation, MeihuaConclusion, MeihuaDirection, MeihuaHexagram, MeihuaMethod, MeihuaSection,
  MeihuaTopicInfo, MeihuaTrigram, MeihuaTrigramCode, MeihuaTrigramInfo,
} from '@/api'

/** 《梅花易数》页面共用的展示常量与归一化工具（兼容后端字段的轻微差异） */

export const TRIGRAM_CODES: MeihuaTrigramCode[] = ['QIAN', 'DUI', 'LI', 'ZHEN', 'XUN', 'KAN', 'GEN', 'KUN']

export const FALLBACK_TRIGRAMS: MeihuaTrigramInfo[] = [
  { code: 'QIAN', number: 1, name: '乾', symbol: '☰', binary: '111', element: 'METAL', elementName: '金', houtianDirection: '西北', nature: '健（刚健）', familyRole: '父' },
  { code: 'DUI', number: 2, name: '兑', symbol: '☱', binary: '110', element: 'METAL', elementName: '金', houtianDirection: '西', nature: '悦', familyRole: '少女' },
  { code: 'LI', number: 3, name: '离', symbol: '☲', binary: '101', element: 'FIRE', elementName: '火', houtianDirection: '南', nature: '丽', familyRole: '中女' },
  { code: 'ZHEN', number: 4, name: '震', symbol: '☳', binary: '100', element: 'WOOD', elementName: '木', houtianDirection: '东', nature: '动', familyRole: '长男' },
  { code: 'XUN', number: 5, name: '巽', symbol: '☴', binary: '011', element: 'WOOD', elementName: '木', houtianDirection: '东南', nature: '入', familyRole: '长女' },
  { code: 'KAN', number: 6, name: '坎', symbol: '☵', binary: '010', element: 'WATER', elementName: '水', houtianDirection: '北', nature: '陷', familyRole: '中男' },
  { code: 'GEN', number: 7, name: '艮', symbol: '☶', binary: '001', element: 'EARTH', elementName: '土', houtianDirection: '东北', nature: '止', familyRole: '少男' },
  { code: 'KUN', number: 8, name: '坤', symbol: '☷', binary: '000', element: 'EARTH', elementName: '土', houtianDirection: '西南', nature: '顺', familyRole: '母' },
]

export interface TopicOption { code: string; title: string; chapter?: string | null; plainText?: string | null; ruleCount?: number | null }

export const FALLBACK_TOPICS: TopicOption[] = [
  { code: 'GENERAL', title: '综合' },
  { code: 'WEATHER', title: '天时' }, { code: 'AFFAIRS', title: '人事' }, { code: 'HOUSEHOLD', title: '家宅' },
  { code: 'DWELLING', title: '屋舍' }, { code: 'MARRIAGE', title: '婚姻' }, { code: 'CHILDBIRTH', title: '生产' },
  { code: 'DINING', title: '饮食' }, { code: 'PLANNING', title: '求谋' }, { code: 'CAREER', title: '求名' },
  { code: 'WEALTH', title: '求财' }, { code: 'TRADE', title: '交易' }, { code: 'TRAVEL', title: '出行' },
  { code: 'TRAVELER', title: '行人' }, { code: 'VISIT', title: '谒见' }, { code: 'LOST_ITEM', title: '失物' },
  { code: 'HEALTH', title: '疾病' }, { code: 'DISPUTE', title: '官讼' }, { code: 'TOMB', title: '坟墓' },
]

export function normalizeTopics(list: unknown): TopicOption[] {
  const arr = Array.isArray(list) ? list : list && typeof list === 'object' && Array.isArray((list as { topics?: unknown }).topics) ? (list as { topics: unknown[] }).topics : []
  const out: TopicOption[] = []
  for (const raw of arr as MeihuaTopicInfo[]) {
    if (!raw || typeof raw !== 'object') continue
    const code = String(raw.topicCode ?? raw.code ?? raw.id ?? '').toUpperCase()
    const title = raw.topic ?? raw.title ?? raw.name ?? ''
    if (!code || !title) continue
    out.push({ code, title, chapter: raw.chapter ?? null, plainText: raw.plainText ?? null, ruleCount: raw.ruleCount ?? null })
  }
  if (!out.length) return FALLBACK_TOPICS
  if (!out.some((t) => t.code === 'GENERAL')) out.unshift({ code: 'GENERAL', title: '综合' })
  return out
}

export function normalizeTrigrams(list: unknown): MeihuaTrigramInfo[] {
  const arr = Array.isArray(list) ? list : list && typeof list === 'object' && Array.isArray((list as { trigrams?: unknown }).trigrams) ? (list as { trigrams: unknown[] }).trigrams : []
  const out = (arr as MeihuaTrigramInfo[]).filter((t) => t && typeof t === 'object' && t.name)
  if (out.length < 8) return FALLBACK_TRIGRAMS
  return [...out].sort((a, b) => (a.number ?? 0) - (b.number ?? 0)).map((t) => ({ ...t, code: t.code ?? TRIGRAM_CODES[(t.number ?? 1) - 1] }))
}

export const METHODS: { id: MeihuaMethod; label: string; hint: string }[] = [
  { id: 'TIME', label: '时间起卦', hint: '以农历年支、月、日、时辰之数起卦' },
  { id: 'NUMBER', label: '数字起卦', hint: '报一至三个正整数起卦' },
  { id: 'TEXT', label: '字占起卦', hint: '以所占之字的笔画或声调起卦' },
  { id: 'DIRECTION', label: '方位物象', hint: '后天端法：物象为上卦，方位为下卦' },
  { id: 'MANUAL', label: '手动排卦', hint: '直接指定上卦、下卦、动爻与月建' },
]
export const METHOD_NAME: Record<string, string> = Object.fromEntries(METHODS.map((m) => [m.id, m.label]))

export const DIRECTIONS: { id: MeihuaDirection; label: string; trigram: string }[] = [
  { id: 'NW', label: '西北', trigram: '乾' }, { id: 'N', label: '北', trigram: '坎' }, { id: 'NE', label: '东北', trigram: '艮' },
  { id: 'E', label: '东', trigram: '震' }, { id: 'SE', label: '东南', trigram: '巽' }, { id: 'S', label: '南', trigram: '离' },
  { id: 'SW', label: '西南', trigram: '坤' }, { id: 'W', label: '西', trigram: '兑' },
]
export const DIRECTION_NAME: Record<string, string> = Object.fromEntries(DIRECTIONS.map((d) => [d.id, d.label]))

export const WAIYING_STATES = [
  { id: 'WALKING', label: '行' }, { id: 'RUNNING', label: '走' }, { id: 'STANDING', label: '立' },
  { id: 'SITTING', label: '坐' }, { id: 'LYING', label: '卧' },
] as const
export const WAIYING_COLORS = [
  { id: 'GREEN', label: '青 / 绿' }, { id: 'RED', label: '红 / 赤' }, { id: 'YELLOW', label: '黄' },
  { id: 'WHITE', label: '白' }, { id: 'BLACK', label: '黑' },
] as const

export const BRANCHES = ['子', '丑', '寅', '卯', '辰', '巳', '午', '未', '申', '酉', '戌', '亥']
export const LINE_NAMES = ['初爻', '二爻', '三爻', '四爻', '五爻', '上爻']

export const RELATION_NAME: Record<string, string> = {
  TI_KE_YONG: '体克用', YONG_KE_TI: '用克体', TI_SHENG_YONG: '体生用', YONG_SHENG_TI: '用生体', BI_HE: '比和',
  体克用: '体克用', 用克体: '用克体', 体生用: '体生用', 用生体: '用生体', 比和: '比和',
}
export const RELATION_TONE: Record<string, 'jade' | 'cinnabar' | 'gold'> = {
  TI_KE_YONG: 'jade', YONG_SHENG_TI: 'jade', BI_HE: 'jade', TI_SHENG_YONG: 'gold', YONG_KE_TI: 'cinnabar',
}
export const STRENGTH_NAME: Record<string, string> = { WANG: '旺', SHUAI: '衰', PING: '平', XIANG: '相', XIU: '休', QIU: '囚', SI: '死', 旺: '旺', 衰: '衰', 平: '平' }
export const ELEMENT_NAME: Record<string, string> = { WOOD: '木', FIRE: '火', EARTH: '土', METAL: '金', WATER: '水', 木: '木', 火: '火', 土: '土', 金: '金', 水: '水' }
export const ELEMENT_CLASS: Record<string, string> = { WOOD: 'el-wood', FIRE: 'el-fire', EARTH: 'el-earth', METAL: 'el-metal', WATER: 'el-water', 木: 'el-wood', 火: 'el-fire', 土: 'el-earth', 金: 'el-metal', 水: 'el-water' }

export const CATEGORY_LABELS: Record<string, string> = {
  people: '人物', body: '身体', objects: '器物', places: '地理场所', weather: '天时', colors: '颜色', animals: '动物', industriesModern: '现代行业参照',
  人物: '人物', 身体: '身体', 器物: '器物', 地理: '地理', 天时: '天时', 颜色: '颜色', 动物: '动物',
}

export const LEVEL_TEXT: Record<string, string> = { GOOD: '顺', FAIR: '平', MIXED: '参', CAUTION: '慎', CORE: '要', REFERENCE: '参', SUPPLEMENTARY: '补' }
export const POLARITY_TEXT: Record<string, string> = { POSITIVE: '顺', NEUTRAL: '平', NEGATIVE: '阻', CAUTION: '慎' }

export function levelGlyph(c: MeihuaConclusion): string {
  if (c.polarity && POLARITY_TEXT[c.polarity]) return POLARITY_TEXT[c.polarity]
  if (c.level && LEVEL_TEXT[c.level]) return LEVEL_TEXT[c.level]
  return '参'
}
export function levelTone(c: MeihuaConclusion): string {
  if (c.polarity) return c.polarity
  const l = c.level ?? ''
  if (l === 'GOOD') return 'POSITIVE'
  if (l === 'CAUTION') return 'CAUTION'
  return 'NEUTRAL'
}

/** 把卦中的三爻卦归一化为对象（后端若直接给代码字符串也能展示） */
export function asTrigram(v: MeihuaTrigram | string | null | undefined, dict: MeihuaTrigramInfo[] = FALLBACK_TRIGRAMS): MeihuaTrigram {
  if (v && typeof v === 'object') {
    const found = dict.find((t) => t.code === v.code || t.name === v.name || t.number === v.number)
    return { ...(found ?? {}), ...v, elementName: v.elementName ?? found?.elementName ?? ELEMENT_NAME[String(v.element)] ?? null }
  }
  const s = String(v ?? '')
  return dict.find((t) => t.code === s.toUpperCase() || t.name === s) ?? { code: s, number: 0, name: s || '—', element: '' }
}

/** 六爻自下而上；缺失时由上下卦 binary 拼出 */
export function hexLines(h: MeihuaHexagram | null | undefined, dict?: MeihuaTrigramInfo[]): number[] {
  if (!h) return []
  if (Array.isArray(h.lines) && h.lines.length === 6) return h.lines.map((x) => (Number(x) ? 1 : 0))
  const bin = (h as { binary?: string }).binary
  if (typeof bin === 'string' && /^[01]{6}$/.test(bin)) return [...bin].map(Number)
  const up = asTrigram(h.upperTrigram, dict)
  const lo = asTrigram(h.lowerTrigram, dict)
  if (up.binary && lo.binary) return [...lo.binary, ...up.binary].map(Number)
  return []
}

export function sectionOf(v: MeihuaSection | MeihuaConclusion[] | null | undefined, key: string, title: string): MeihuaSection {
  if (Array.isArray(v)) return { key, title, conclusions: v }
  if (v && typeof v === 'object') return { key: v.key ?? key, title: v.title ?? title, conclusions: Array.isArray(v.conclusions) ? v.conclusions : [], notes: v.notes ?? null }
  return { key, title, conclusions: [] }
}

export function toCitation(c: MeihuaCitation): Citation {
  return {
    book: c.book || '《梅花易数》',
    chapter: c.chapter ?? '',
    lineStart: c.lineStart ?? 0,
    lineEnd: c.lineEnd ?? c.lineStart ?? 0,
    quote: c.quote ?? null,
    note: c.note ?? null,
    source: c.source ?? null,
  }
}

export function nowLocalInput(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + 'T' + p(d.getHours()) + ':' + p(d.getMinutes())
}
