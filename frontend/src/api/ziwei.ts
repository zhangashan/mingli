import { request } from './http'
import type { Citation, Gender, Polarity } from './types'

/** 紫微斗数接口，字段以 docs/ziwei/api-contract.md 为准。 */
export type ZiweiCalendar = 'SOLAR' | 'LUNAR'

export const ZIWEI_HOUR_BRANCHES = ['子', '丑', '寅', '卯', '辰', '巳', '午', '未', '申', '酉', '戌', '亥'] as const
export type ZiweiHourBranch = (typeof ZIWEI_HOUR_BRANCHES)[number]

export const ZIWEI_HOUR_RANGES: Record<ZiweiHourBranch, string> = {
  子: '23:00–01:00', 丑: '01:00–03:00', 寅: '03:00–05:00', 卯: '05:00–07:00',
  辰: '07:00–09:00', 巳: '09:00–11:00', 午: '11:00–13:00', 未: '13:00–15:00',
  申: '15:00–17:00', 酉: '17:00–19:00', 戌: '19:00–21:00', 亥: '21:00–23:00',
}

export interface ZiweiRequest {
  calendarType: ZiweiCalendar
  gender: Gender
  hourBranch: ZiweiHourBranch
  solarDate?: string | null
  lunarYear?: number | null
  lunarMonth?: number | null
  lunarDay?: number | null
  lunarLeapMonth?: boolean
}

export interface ZiweiTopicInfo { code: string; label: string }

export interface ZiweiMeta {
  ruleSetVersion: string
  ruleCount: number | null
  topics: ZiweiTopicInfo[]
}

export type ZiweiStarKind = 'major' | 'minor' | 'malefic' | 'misc'

export interface ZiweiStar {
  name: string
  kind: ZiweiStarKind
  brightness: string
  mutagen: string
}

export interface ZiweiPalace {
  index: number
  name: string
  stem: string
  branch: string
  branchIndex: number
  isMing: boolean
  isShen: boolean
  majorStars: ZiweiStar[]
  minorStars: ZiweiStar[]
  decade: string
  /** 后端给出的三方四正地支；缺失时由前端按地支推算 */
  sanFang: { self: string; opposite: string; trine: string[] } | null
}

export interface ZiweiReadingItem {
  id: string
  title: string
  text: string
  plainText: string
  polarity: Polarity | ''
  tags: string[]
  palaceIndex: number | null
  palaceName: string
  citations: Citation[]
}

export interface ZiweiReadingGroup {
  key: string
  title: string
  items: ZiweiReadingItem[]
}

export interface ZiweiPalaceReading {
  palaceIndex: number | null
  palaceName: string
  items: ZiweiReadingItem[]
}

export interface ZiweiChart {
  solarText: string
  lunarText: string
  genderText: string
  hourName: string
  pillars: { label: string; value: string }[]
  bureau: string
  mingZhu: string
  shenZhu: string
  palaces: ZiweiPalace[]
  summary: string
  disclaimer: string
  mingCore: ZiweiReadingItem[]
  palaceReadings: ZiweiPalaceReading[]
  patterns: ZiweiReadingItem[]
  topics: ZiweiReadingGroup[]
  notes: string[]
  ruleVersion: string
}

type Dict = Record<string, unknown>
const BRANCHES = ZIWEI_HOUR_BRANCHES
const isDict = (v: unknown): v is Dict => !!v && typeof v === 'object' && !Array.isArray(v)
const arr = (v: unknown): unknown[] => (Array.isArray(v) ? v : [])

function str(v: unknown): string {
  if (v === undefined || v === null) return ''
  if (typeof v === 'string') return v.trim()
  if (typeof v === 'number' || typeof v === 'boolean') return String(v)
  return ''
}

function pick(obj: Dict, keys: string[]): unknown {
  for (const k of keys) {
    const v = obj[k]
    if (v !== undefined && v !== null && v !== '') return v
  }
  return undefined
}

const MUTAGEN: Record<string, string> = {
  LU: '禄', QUAN: '权', KE: '科', JI: '忌',
  化禄: '禄', 化权: '权', 化科: '科', 化忌: '忌',
  禄: '禄', 权: '权', 科: '科', 忌: '忌',
}

function mutagenOf(v: unknown): string {
  const s = str(v)
  if (!s) return ''
  return MUTAGEN[s] ?? MUTAGEN[s.toUpperCase()] ?? ''
}

function branchIndexOf(branch: string, fallback: unknown): number {
  const i = BRANCHES.indexOf(branch.replace(/宫$/, '') as ZiweiHourBranch)
  if (i >= 0) return i
  const n = typeof fallback === 'number' ? fallback : Number(fallback)
  return Number.isInteger(n) && n >= 0 && n < 12 ? n : -1
}

function starOf(raw: unknown, kind: ZiweiStarKind): ZiweiStar | null {
  if (typeof raw === 'string') {
    const name = raw.trim()
    return name ? { name, kind, brightness: '', mutagen: '' } : null
  }
  if (!isDict(raw)) return null
  const name = str(pick(raw, ['name', 'star', 'starName']))
  if (!name) return null
  const cat = str(raw.category).toUpperCase()
  let k = kind
  if (cat === 'MAIN') k = 'major'
  else if (cat === 'AUX') k = 'minor'
  else if (cat === 'SHA') k = 'malefic'
  else if (cat === 'MISC') k = 'misc'
  return {
    name,
    kind: k,
    brightness: str(raw.brightness),
    mutagen: mutagenOf(pick(raw, ['sihua', 'mutagen'])),
  }
}

function starsOf(list: unknown, kind: ZiweiStarKind): ZiweiStar[] {
  return arr(list).map((s) => starOf(s, kind)).filter((s): s is ZiweiStar => !!s)
}

function citationOf(raw: unknown): Citation | null {
  if (!isDict(raw)) return null
  const book = str(raw.book)
  const quote = raw.quote == null ? null : str(raw.quote)
  if (!book && !quote) return null
  const lineStart = typeof raw.lineStart === 'number' ? raw.lineStart : null
  const lineEnd = typeof raw.lineEnd === 'number' ? raw.lineEnd : lineStart
  return {
    book,
    chapter: str(raw.chapter),
    lineStart: lineStart as number,
    lineEnd: lineEnd as number,
    quote,
    note: raw.note == null ? null : str(raw.note),
    source: raw.source == null ? null : str(raw.source),
    volume: raw.volume == null ? null : str(raw.volume),
  }
}

const POLARITIES: Polarity[] = ['POSITIVE', 'NEUTRAL', 'NEGATIVE', 'CAUTION']

interface RawConclusion {
  item: ZiweiReadingItem
  section: string
  category: string
  topics: string[]
}

function conclusionOf(raw: unknown): RawConclusion | null {
  if (!isDict(raw)) return null
  if (raw.hidden === true || raw.visible === false) return null
  const title = str(raw.title)
  const text = str(pick(raw, ['text', 'content']))
  const plainText = str(pick(raw, ['plainText', 'plain']))
  if (!title && !text && !plainText) return null
  const pol = str(raw.polarity).toUpperCase() as Polarity
  return {
    section: str(raw.section),
    category: str(raw.category),
    topics: arr(raw.topics).map(str).filter(Boolean),
    item: {
      id: str(pick(raw, ['ruleId', 'id'])),
      title,
      text,
      plainText,
      polarity: POLARITIES.includes(pol) ? pol : '',
      tags: arr(raw.tags).map(str).filter(Boolean),
      palaceIndex: null,
      palaceName: '',
      citations: arr(raw.citations).map(citationOf).filter((c): c is Citation => !!c),
    },
  }
}

const PALACE_BY_KEY: Record<string, string> = {
  ming: '命宫', siblings: '兄弟宫', marriage: '夫妻宫', children: '子女宫',
  wealth: '财帛宫', health: '疾厄宫', migration: '迁移宫', friends: '交友宫',
  career: '官禄宫', property: '田宅宫', fortune: '福德宫', parents: '父母宫',
}

const TOPIC_TITLE: Record<string, string> = {
  female: '女命参考',
  child: '小儿参考',
  sihua: '四化',
  limit: '限运',
}

function palaceNameFrom(section: string, category: string): string {
  const s = section.toLowerCase()
  if (PALACE_BY_KEY[s]) return PALACE_BY_KEY[s]
  const tail = category.toLowerCase().split('.').pop() ?? ''
  if (category.toLowerCase().includes('star.') && PALACE_BY_KEY[tail]) return PALACE_BY_KEY[tail]
  if (PALACE_BY_KEY[tail] && /star|palace|gong/.test(category.toLowerCase())) return PALACE_BY_KEY[tail]
  return ''
}

function palaceIndexByName(palaces: ZiweiPalace[], name: string): number | null {
  if (!name) return null
  const norm = (n: string) => n.replace(/宫$/, '').replace(/^奴仆$/, '交友')
  const at = palaces.findIndex((p) => norm(p.name) === norm(name))
  return at >= 0 ? palaces[at].index : null
}

function palaceOf(raw: unknown, order: number): ZiweiPalace | null {
  if (!isDict(raw)) return null
  const branch = str(raw.branch).replace(/宫$/, '')
  const limit = isDict(raw.majorLimit) ? raw.majorLimit : null
  const decade = limit ? [str(limit.startAge), str(limit.endAge)].filter(Boolean).join('–') : ''
  const sf = isDict(raw.sanFangSiZheng) ? raw.sanFangSiZheng : null
  const index = typeof raw.index === 'number' ? raw.index : order
  return {
    index,
    name: str(raw.name),
    stem: str(raw.stem),
    branch,
    branchIndex: branchIndexOf(branch, raw.index),
    isMing: raw.isMing === true || str(raw.name) === '命宫',
    isShen: raw.isShen === true,
    majorStars: starsOf(raw.mainStars, 'major'),
    minorStars: [
      ...starsOf(raw.auxStars, 'minor'),
      ...starsOf(raw.shaStars, 'malefic'),
      ...starsOf(raw.miscStars, 'misc'),
    ],
    decade,
    sanFang: sf ? { self: str(sf.self), opposite: str(sf.opposite), trine: arr(sf.trine).map(str).filter(Boolean) } : null,
  }
}

function toBirth(req: ZiweiRequest): Dict {
  const birth: Dict = {
    calendarType: req.calendarType,
    hourBranch: req.hourBranch,
    gender: req.gender,
    leapMonth: req.calendarType === 'LUNAR' ? !!req.lunarLeapMonth : false,
  }
  if (req.calendarType === 'SOLAR') {
    const [y, m, d] = String(req.solarDate ?? '').split('-').map(Number)
    birth.year = y
    birth.month = m
    birth.day = d
  } else {
    birth.year = req.lunarYear
    birth.month = req.lunarMonth
    birth.day = req.lunarDay
  }
  return birth
}

export function normalizeZiweiReading(payload: unknown): ZiweiChart {
  const root: Dict = isDict(payload) ? payload : {}
  const chart: Dict = isDict(root.chart) ? root.chart : root
  const palaces = arr(chart.palaces).map(palaceOf).filter((p): p is ZiweiPalace => !!p)

  const sections = arr(root.sections)
  const collected: { sectionKey: string; sectionTitle: string; raw: RawConclusion }[] = []
  if (sections.length) {
    for (const s of sections) {
      if (!isDict(s)) continue
      const sectionKey = str(s.key)
      const sectionTitle = str(s.title)
      for (const c of arr(s.conclusions)) {
        const raw = conclusionOf(c)
        if (raw) collected.push({ sectionKey, sectionTitle, raw })
      }
    }
  } else {
    for (const c of arr(root.conclusions)) {
      const raw = conclusionOf(c)
      if (raw) collected.push({ sectionKey: raw.section, sectionTitle: '', raw })
    }
  }

  const mingCore: ZiweiReadingItem[] = []
  const patterns: ZiweiReadingItem[] = []
  const palaceMap = new Map<string, ZiweiPalaceReading>()
  const topicMap = new Map<string, ZiweiReadingGroup>()

  const pushPalace = (name: string, item: ZiweiReadingItem) => {
    const key = name || '宫位'
    const g = palaceMap.get(key) ?? { palaceIndex: palaceIndexByName(palaces, key), palaceName: key, items: [] }
    item.palaceIndex = g.palaceIndex
    item.palaceName = key
    g.items.push(item)
    palaceMap.set(key, g)
  }
  const pushTopic = (key: string, title: string, item: ZiweiReadingItem) => {
    const g = topicMap.get(key) ?? { key, title, items: [] }
    g.items.push(item)
    topicMap.set(key, g)
  }

  for (const { sectionKey, sectionTitle, raw } of collected) {
    const sec = (raw.section || sectionKey).toLowerCase()
    const cat = raw.category.toLowerCase()
    const item = raw.item
    const palaceName = palaceNameFrom(raw.section || sectionKey, raw.category)

    if (sec === 'pattern' || sectionKey === 'pattern' || cat === 'pattern' || /格局/.test(sectionTitle)) {
      patterns.push(item)
      continue
    }
    if (sec === 'star' || cat === 'star.ming' || cat.endsWith('.star.ming') && sec === 'star') {
      mingCore.push(item)
      continue
    }
    if (palaceName) {
      pushPalace(palaceName, item)
      continue
    }
    if (TOPIC_TITLE[sec] || ['female', 'child', 'sihua', 'limit'].includes(sectionKey)) {
      const key = TOPIC_TITLE[sec] ? sec : sectionKey
      pushTopic(key, sectionTitle || TOPIC_TITLE[key] || '专题', item)
      continue
    }
    if (/命宫/.test(sectionTitle) && /核心|总论/.test(sectionTitle)) {
      mingCore.push(item)
      continue
    }
    pushTopic(sectionKey || sec || 'topic', sectionTitle || '专题', item)
  }

  const order = ['命宫', '兄弟宫', '夫妻宫', '子女宫', '财帛宫', '疾厄宫', '迁移宫', '交友宫', '官禄宫', '田宅宫', '福德宫', '父母宫']
  const palaceReadings = [...palaceMap.values()].sort((a, b) => {
    const ia = order.findIndex((n) => n.replace(/宫$/, '') === a.palaceName.replace(/宫$/, ''))
    const ib = order.findIndex((n) => n.replace(/宫$/, '') === b.palaceName.replace(/宫$/, ''))
    return (ia < 0 ? 99 : ia) - (ib < 0 ? 99 : ib)
  })

  const gender = str(chart.gender).toUpperCase()
  const yinYang = str(chart.yinYangGender)
  const genderText = yinYang || (gender === 'MALE' ? '男' : gender === 'FEMALE' ? '女' : '')
  const hour = str(chart.hourBranch)
  const pillars = [
    { label: '年柱', value: str(chart.yearGanZhi) },
    { label: '月柱', value: str(chart.monthGanZhi) },
    { label: '日柱', value: str(chart.dayGanZhi) },
    { label: '时柱', value: str(chart.hourGanZhi) },
  ].filter((p) => p.value)

  return {
    solarText: str(chart.solarDate),
    lunarText: str(chart.lunarDate),
    genderText,
    hourName: hour ? hour + '时' : '',
    pillars,
    bureau: str(chart.fiveElementBureau),
    mingZhu: str(chart.mingZhu),
    shenZhu: str(chart.shenZhu),
    palaces,
    summary: str(root.summary),
    disclaimer: str(root.disclaimer),
    mingCore,
    palaceReadings,
    patterns,
    topics: [...topicMap.values()].filter((g) => g.items.length),
    notes: arr(root.notes).map(str).filter(Boolean),
    ruleVersion: str(pick(root, ['ruleSetVersion', 'ruleVersion'])) || str(chart.ruleSetVersion),
  }
}

export const ziweiApi = {
  meta: async (): Promise<ZiweiMeta> => {
    const raw = await request<unknown>({ method: 'GET', url: '/ziwei/meta', anonymous: true, silent: true })
    const d: Dict = isDict(raw) ? raw : {}
    return {
      ruleSetVersion: str(d.ruleSetVersion),
      ruleCount: typeof d.ruleCount === 'number' ? d.ruleCount : null,
      topics: arr(d.topics).filter(isDict).map((t) => ({ code: str(t.code), label: str(t.label) })).filter((t) => t.code),
    }
  },
  /** 排盘并返回规则断语。隐藏类别由后端过滤，前端只渲染返回内容。 */
  reading: async (data: ZiweiRequest): Promise<ZiweiChart> => {
    const raw = await request<unknown>({
      method: 'POST',
      url: '/ziwei/reading',
      data: { birth: toBirth(data), topics: [] },
      silent: true,
    })
    return normalizeZiweiReading(raw)
  },
}
