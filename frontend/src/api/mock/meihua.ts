import type * as T from '../types'
import { BRANCHES, JIAZI, LUNAR_DAYS, LUNAR_MONTHS, STEMS } from '@/utils/bazi'
import { computePillars } from './calendar'
import trigramData from './meihua/trigrams.json'
import hexagramData from './meihua/hexagrams.json'
import topicData from './meihua/topics.json'
import ruleData from './meihua/rules.json'

/**
 * 《梅花易数》开发环境 Mock：按 docs/meihua/rules 中的起卦算法真实演算本卦、互卦、变卦、动爻与体用，
 * 并从 401 条规则中按条件匹配断语。仅在 import.meta.env.DEV 且 Mock 模式下由 ./index 动态加载。
 */

export const MEIHUA_VERSION = '1.1.0'
export const MEIHUA_DISCLAIMER = '以上内容为「知微札记」依据《梅花易数》整理的传统历法与古籍研习笔记，仅供文化研究与学习参考，不构成对现实事项的预测或建议。'

type Code = T.MeihuaTrigramCode
const CODES: Code[] = ['QIAN', 'DUI', 'LI', 'ZHEN', 'XUN', 'KAN', 'GEN', 'KUN']
const TRIGRAMS = trigramData as unknown as T.MeihuaTrigramInfo[]
const HEXAGRAMS = hexagramData as unknown as Record<string, { key: string; kingWenNumber: number; name: string; fullName: string; binary: string; guaci: string; summary: string; plainText: string; level: string }>
const TOPICS = topicData as unknown as { order: number; topicCode: string; topic: string; chapter: string; usesTiYong: boolean; plainText: string; ruleCount: number }[]

interface Rule {
  ruleId: string
  title: string
  text: string
  plainText: string | null
  level: string | null
  category: string | null
  topicCode: string | null
  when: unknown
  citations: T.MeihuaCitation[]
}
const RULES = ruleData as unknown as Rule[]

const DIRECTION_TO_TRIGRAM: Record<string, Code> = { NW: 'QIAN', W: 'DUI', S: 'LI', E: 'ZHEN', SE: 'XUN', N: 'KAN', NE: 'GEN', SW: 'KUN' }
const DIRECTION_NAME: Record<string, string> = { NW: '西北', W: '西', S: '南', E: '东', SE: '东南', N: '北', NE: '东北', SW: '西南' }
const COLOR_NAME: Record<string, string> = { GREEN: '青绿色', RED: '红赤色', YELLOW: '黄色', WHITE: '白色', BLACK: '黑色' }
const STATE_NAME: Record<string, string> = { WALKING: '行', RUNNING: '走', STANDING: '立', SITTING: '坐', LYING: '卧' }
const STATE_CONTEXT: Record<string, string> = { WALKING: 'WALK', RUNNING: 'RUN', STANDING: 'STAND', SITTING: 'SIT', LYING: 'LIE' }
const METHOD_NAME: Record<string, string> = { TIME: '时间起卦', NUMBER: '数字起卦', TEXT: '字占起卦', DIRECTION: '方位物象起卦', MANUAL: '手动排卦' }
const RELATION_NAME: Record<string, string> = { TI_KE_YONG: '体克用', YONG_KE_TI: '用克体', TI_SHENG_YONG: '体生用', YONG_SHENG_TI: '用生体', BI_HE: '比和' }
const RELATION_LEVEL: Record<string, string> = { TI_KE_YONG: 'GOOD', YONG_KE_TI: 'CAUTION', TI_SHENG_YONG: 'MIXED', YONG_SHENG_TI: 'GOOD', BI_HE: 'GOOD' }
const STRENGTH_NAME: Record<string, string> = { WANG: '旺', SHUAI: '衰', PING: '平' }
const GENERATES: Record<string, string> = { WOOD: 'FIRE', FIRE: 'EARTH', EARTH: 'METAL', METAL: 'WATER', WATER: 'WOOD' }
const CONTROLS: Record<string, string> = { WOOD: 'EARTH', EARTH: 'WATER', WATER: 'FIRE', FIRE: 'METAL', METAL: 'WOOD' }
const SEASON_BY_BRANCH: Record<string, T.MeihuaSeason> = { 寅: 'SPRING', 卯: 'SPRING', 巳: 'SUMMER', 午: 'SUMMER', 申: 'AUTUMN', 酉: 'AUTUMN', 亥: 'WINTER', 子: 'WINTER', 辰: 'EARTH_MONTH', 戌: 'EARTH_MONTH', 丑: 'EARTH_MONTH', 未: 'EARTH_MONTH' }
const SEASON_NAME: Record<string, string> = { SPRING: '春', SUMMER: '夏', AUTUMN: '秋', WINTER: '冬', EARTH_MONTH: '四季月' }
const RULING: Record<string, string> = { SPRING: 'WOOD', SUMMER: 'FIRE', AUTUMN: 'METAL', WINTER: 'WATER', EARTH_MONTH: 'EARTH' }
const LEVEL_POLARITY: Record<string, T.Polarity> = { GOOD: 'POSITIVE', FAIR: 'NEUTRAL', MIXED: 'NEUTRAL', CAUTION: 'CAUTION', CORE: 'NEUTRAL', REFERENCE: 'NEUTRAL', SUPPLEMENTARY: 'NEUTRAL' }
const LINE_NAMES = ['初爻', '二爻', '三爻', '四爻', '五爻', '上爻']

export class MeihuaMockError extends Error {
  constructor(public code: number, message: string) { super(message) }
}
const bad = (message: string): never => { throw new MeihuaMockError(40001, message) }

const trigram = (code: string): T.MeihuaTrigramInfo => TRIGRAMS.find((t) => t.code === code) ?? TRIGRAMS[0]
const byNumber = (n: number): T.MeihuaTrigramInfo => TRIGRAMS.find((t) => t.number === n) ?? TRIGRAMS[0]
const mod8 = (n: number) => (n % 8 === 0 ? 8 : n % 8)
const mod6 = (n: number) => (n % 6 === 0 ? 6 : n % 6)
const bits = (t: T.MeihuaTrigramInfo) => [...(t.binary ?? '000')].map(Number)
const fromBits = (b: number[]) => TRIGRAMS.find((t) => t.binary === b.join('')) ?? TRIGRAMS[0]

function relation(ti: T.MeihuaTrigramInfo, other: T.MeihuaTrigramInfo): T.MeihuaRelation {
  const a = String(ti.element)
  const b = String(other.element)
  if (a === b) return 'BI_HE'
  if (CONTROLS[a] === b) return 'TI_KE_YONG'
  if (CONTROLS[b] === a) return 'YONG_KE_TI'
  if (GENERATES[a] === b) return 'TI_SHENG_YONG'
  return 'YONG_SHENG_TI'
}
const relationInfo = (code: T.MeihuaRelation): T.MeihuaTiYongRelation => ({ code, name: RELATION_NAME[code], level: RELATION_LEVEL[code] })

function strength(t: T.MeihuaTrigramInfo, term: string): T.MeihuaStrength {
  const ruling = RULING[term]
  if (t.element === ruling) return 'WANG'
  if (CONTROLS[ruling] === t.element) return 'SHUAI'
  return 'PING'
}

function hexagram(upper: T.MeihuaTrigramInfo, lower: T.MeihuaTrigramInfo): T.MeihuaHexagram {
  const key = upper.number + '-' + lower.number
  const h = HEXAGRAMS[key]
  const strip = (t: T.MeihuaTrigramInfo): T.MeihuaTrigram => ({ code: t.code, number: t.number, name: t.name, symbol: t.symbol, binary: t.binary, element: t.element, elementName: t.elementName, houtianDirection: t.houtianDirection, nature: t.nature, familyRole: t.familyRole })
  return {
    key,
    name: h?.name ?? upper.name + lower.name,
    fullName: h?.fullName ?? '',
    kingWenNumber: h?.kingWenNumber ?? null,
    upperTrigram: strip(upper),
    lowerTrigram: strip(lower),
    lines: [...bits(lower), ...bits(upper)],
    guaci: h?.guaci ?? null,
    summary: h?.summary ?? null,
    plainText: h?.plainText ?? null,
    level: h?.level ?? null,
  }
}

/* ---------- 时间 ---------- */
const pad = (n: number) => String(n).padStart(2, '0')
function parseDatetime(v: unknown): { solarDate: string; clock: string } {
  const now = new Date()
  if (v == null || v === '') return { solarDate: now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-' + pad(now.getDate()), clock: pad(now.getHours()) + ':' + pad(now.getMinutes()) }
  const m = /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?/.exec(String(v))
  if (!m) return bad('起卦时间格式应为 YYYY-MM-DDTHH:mm')
  return { solarDate: m[1] + '-' + m[2] + '-' + m[3], clock: (m[4] ?? '12') + ':' + (m[5] ?? '00') }
}

function lunarInfo(dt: { solarDate: string; clock: string }): T.MeihuaLunarInfo {
  const p = computePillars(
    { solarDate: dt.solarDate, clock: dt.clock, lunar: { year: 0, month: 0, day: 0, leap: false } } as Parameters<typeof computePillars>[0],
    { calendarType: 'SOLAR', solarDate: dt.solarDate, birthTime: dt.clock, hourUnknown: false } as Parameters<typeof computePillars>[1],
    {} as Parameters<typeof computePillars>[2],
  )
  // 农历以公历日期为准（子时不换日），年支数按农历年
  const lunar = lunarOf(dt.solarDate)
  const yearBranch = lunar.yearGz[1]
  const hourBranch = p.hour ? p.hour[1] : '子'
  return {
    solarDateTime: dt.solarDate + 'T' + dt.clock,
    lunarYear: lunar.year,
    lunarMonth: lunar.month,
    lunarDay: lunar.day,
    leap: lunar.leap,
    lunarText: '农历' + lunar.yearGz + '年' + (lunar.leap ? '闰' : '') + LUNAR_MONTHS[lunar.month - 1] + LUNAR_DAYS[lunar.day - 1],
    yearGanZhi: lunar.yearGz,
    monthGanZhi: p.month,
    dayGanZhi: p.day,
    hourGanZhi: p.hour,
    yearNum: BRANCHES.indexOf(yearBranch) + 1,
    monthNum: lunar.month,
    dayNum: lunar.day,
    hourNum: BRANCHES.indexOf(hourBranch) + 1,
    hourName: hourBranch + '时',
    monthBranch: p.month[1],
  }
}

const lunarFmt = new Intl.DateTimeFormat('en-u-ca-chinese', { year: 'numeric', month: 'long', day: 'numeric', timeZone: 'UTC' })
const LUNAR_NAMES = ['First', 'Second', 'Third', 'Fourth', 'Fifth', 'Sixth', 'Seventh', 'Eighth', 'Ninth', 'Tenth', 'Eleventh', 'Twelfth']
function lunarOf(solarDate: string) {
  const [y, m, d] = solarDate.split('-').map(Number)
  const parts = lunarFmt.formatToParts(new Date(Date.UTC(y, m - 1, d))) as { type: string; value: string }[]
  const monthText = parts.find((p) => p.type === 'month')?.value ?? ''
  const leap = /bis/i.test(monthText)
  const base = monthText.replace(/bis/i, '').trim().split(/\s+/)[0]
  const year = Number(parts.find((p) => p.type === 'relatedYear')?.value ?? y)
  const idx = ((year - 4) % 60 + 60) % 60
  return { year, month: LUNAR_NAMES.indexOf(base) + 1, day: Number(parts.find((p) => p.type === 'day')?.value), leap, yearGz: JIAZI[idx] ?? STEMS[0] + BRANCHES[0] }
}

/* ---------- 条件匹配 ---------- */
type Ctx = Record<string, unknown>
function getPath(ctx: Ctx, path: string): unknown {
  return path.split('.').reduce<unknown>((o, k) => (o && typeof o === 'object' ? (o as Record<string, unknown>)[k] : undefined), ctx)
}
function evalCond(c: unknown, ctx: Ctx): boolean {
  if (!c || typeof c !== 'object') return true
  const o = c as Record<string, unknown>
  if (Array.isArray(o.all)) return o.all.every((x) => evalCond(x, ctx))
  if (Array.isArray(o.any)) return o.any.some((x) => evalCond(x, ctx))
  if (o.not) return !evalCond(o.not, ctx)
  if (typeof o.path !== 'string') return true
  const v = getPath(ctx, o.path)
  const want = o.value
  switch (o.op) {
    case 'eq': return v === want
    case 'ne': return v !== want
    case 'in': return Array.isArray(want) && want.includes(v)
    case 'contains': return Array.isArray(v) && v.includes(want)
    case 'gte': return typeof v === 'number' && typeof want === 'number' && v >= want
    case 'lt': return typeof v === 'number' && typeof want === 'number' && v < want
    case 'exists': return want === false ? v == null : v != null
    default: return false
  }
}

function toConclusion(r: Rule, tags: string[] = []): T.MeihuaConclusion {
  return {
    ruleId: r.ruleId,
    title: r.title,
    text: r.text,
    plainText: r.plainText,
    polarity: LEVEL_POLARITY[r.level ?? ''] ?? 'NEUTRAL',
    level: r.level,
    tags,
    category: r.category,
    citations: r.citations.map((c) => ({ ...c, book: '《梅花易数》' })),
  }
}

/* ---------- 主流程 ---------- */
function positiveInt(v: unknown, label: string): number {
  const n = Number(v)
  if (!Number.isInteger(n) || n <= 0) return bad(label + '须为正整数')
  return n
}
function code(v: unknown, label: string): Code {
  const c = String(v ?? '').toUpperCase() as Code
  if (!CODES.includes(c)) return bad('请选择' + label)
  return c
}

export function mockMeihuaTopics() {
  return [
    { order: 0, topicCode: 'GENERAL', topic: '综合', chapter: '卷二·体用总诀', usesTiYong: true, plainText: '不限定具体事项，以体用生克、互变演变与卦气旺衰作综合研习。', ruleCount: 84 },
    ...TOPICS,
  ]
}

export function mockMeihuaTrigrams() {
  return TRIGRAMS
}

export function mockMeihuaVersion() {
  return { ruleSetVersion: MEIHUA_VERSION, version: MEIHUA_VERSION, ruleCount: 401, trigramCount: 8, hexagramCount: 64, topicCount: 18, loadedAt: new Date().toISOString() }
}

export function mockMeihuaDivine(req: T.MeihuaRequest): T.MeihuaResult {
  const method = String(req?.method ?? '').toUpperCase()
  if (!METHOD_NAME[method]) bad('起卦方式无效')
  const topicCode = String(req.topic || 'GENERAL').toUpperCase()
  const topicInfo = mockMeihuaTopics().find((t) => t.topicCode === topicCode) ?? bad('专题无效')
  const dt = parseDatetime(req.datetime)
  const lunar = lunarInfo(dt)
  const hourNum = lunar.hourNum ?? 1
  const notes: string[] = []

  let upperN = 1
  let lowerN = 1
  let moving = 1
  let monthBranch = lunar.monthBranch ?? '子'

  if (method === 'TIME') {
    const y = lunar.yearNum ?? 1
    const m = lunar.monthNum ?? 1
    const d = lunar.dayNum ?? 1
    upperN = mod8(y + m + d)
    lowerN = mod8(y + m + d + hourNum)
    moving = mod6(y + m + d + hourNum)
    notes.push('年月日时起卦：年支数 ' + y + ' + 月数 ' + m + ' + 日数 ' + d + ' = ' + (y + m + d) + '，除八取上卦；加时支数 ' + hourNum + ' = ' + (y + m + d + hourNum) + '，除八取下卦、除六取动爻。')
  } else if (method === 'NUMBER') {
    const n1 = positiveInt(req.num1, '第一个数')
    const has2 = req.num2 != null && String(req.num2) !== ''
    const has3 = req.num3 != null && String(req.num3) !== ''
    if (has3 && !has2) bad('填写第三个数前请先填写第二个数')
    if (has3) {
      const n2 = positiveInt(req.num2, '第二个数')
      const n3 = positiveInt(req.num3, '第三个数')
      upperN = mod8(n1); lowerN = mod8(n2); moving = mod6(n3)
      notes.push('三数起卦：' + n1 + ' 除八取上卦，' + n2 + ' 除八取下卦，' + n3 + ' 除六取动爻。')
    } else if (has2) {
      const n2 = positiveInt(req.num2, '第二个数')
      upperN = mod8(n1); lowerN = mod8(n2); moving = mod6(n1 + n2 + hourNum)
      notes.push('两数起卦：' + n1 + ' 除八取上卦，' + n2 + ' 除八取下卦；两数之和加时支数 ' + hourNum + ' = ' + (n1 + n2 + hourNum) + '，除六取动爻。')
    } else {
      upperN = mod8(n1); lowerN = mod8(hourNum); moving = mod6(n1 + hourNum)
      notes.push('一数起卦：' + n1 + ' 除八取上卦，时支数 ' + hourNum + ' 除八取下卦；二者之和除六取动爻。')
    }
  } else if (method === 'TEXT') {
    const chars = [...String(req.text ?? '').replace(/[\s\p{P}]/gu, '')]
    if (!chars.length) bad('请输入所占之字')
    if ([...String(req.text ?? '').trim()].length > 20) bad('起卦文字应为 1–20 个字')
    const n = chars.length
    if (n >= 11) {
      const up = Math.floor(n / 2)
      upperN = mod8(up); lowerN = mod8(n - up); moving = mod6(n)
      notes.push('十一字以上以字数起卦：前 ' + up + ' 字除八取上卦，后 ' + (n - up) + ' 字除八取下卦，总字数 ' + n + ' 除六取动爻。')
    } else {
      const up = Math.max(1, Math.floor(n / 2))
      const vals = chars.map((c) => (c.codePointAt(0) ?? 1) % 29 + 1)
      const us = vals.slice(0, n === 1 ? 0 : up).reduce((a, b) => a + b, 0)
      const ls = vals.slice(n === 1 ? 0 : up).reduce((a, b) => a + b, 0)
      if (n === 1) {
        const v = vals[0]
        upperN = mod8(Math.ceil(v / 2)); lowerN = mod8(Math.floor(v / 2) || 1); moving = mod6(v)
      } else {
        upperN = mod8(us); lowerN = mod8(ls); moving = mod6(us + ls)
      }
      notes.push('字占（演示模式按字形编码近似笔画/声调数，真实后端按原典笔画与平仄计算）：前段合计 ' + (n === 1 ? Math.ceil(vals[0] / 2) : us) + ' 除八取上卦，后段合计 ' + (n === 1 ? Math.floor(vals[0] / 2) || 1 : ls) + ' 除八取下卦，合计除六取动爻。')
    }
  } else if (method === 'DIRECTION') {
    const obj = code(req.objectTrigram, '所见物象对应的八卦')
    const dir = String(req.direction ?? '').toUpperCase()
    if (!DIRECTION_TO_TRIGRAM[dir]) bad('请选择方位')
    const upper = trigram(obj)
    const lower = trigram(DIRECTION_TO_TRIGRAM[dir])
    upperN = upper.number; lowerN = lower.number
    moving = mod6(upperN + lowerN + hourNum)
    notes.push('后天端法：以物象为上卦（' + upper.name + ' ' + upperN + '），方位' + DIRECTION_NAME[dir] + '为下卦（' + lower.name + ' ' + lowerN + '）；两卦数加时支数 ' + hourNum + ' = ' + (upperN + lowerN + hourNum) + '，除六取动爻。')
  } else {
    upperN = trigram(code(req.upperTrigram, '上卦')).number
    lowerN = trigram(code(req.lowerTrigram, '下卦')).number
    moving = positiveInt(req.movingLine, '动爻')
    if (moving > 6) bad('动爻须为 1 至 6')
    if (req.monthBranch) {
      if (!BRANCHES.includes(String(req.monthBranch))) bad('月建地支无效')
      monthBranch = String(req.monthBranch)
    }
    notes.push('手动排卦：上' + byNumber(upperN).name + '下' + byNumber(lowerN).name + '，' + LINE_NAMES[moving - 1] + '动，月建' + monthBranch + '。')
  }

  const upper = byNumber(upperN)
  const lower = byNumber(lowerN)
  const benLines = [...bits(lower), ...bits(upper)]
  const bianLines = benLines.map((b, i) => (i === moving - 1 ? 1 - b : b))
  const bianUpper = fromBits(bianLines.slice(3))
  const bianLower = fromBits(bianLines.slice(0, 3))
  const pure = upper.number === lower.number && (upper.code === 'QIAN' || upper.code === 'KUN')
  const huBase = pure ? bianLines : benLines
  const huLower = fromBits(huBase.slice(1, 4))
  const huUpper = fromBits(huBase.slice(2, 5))

  const yongLower = moving <= 3
  const ti = yongLower ? upper : lower
  const yong = yongLower ? lower : upper
  const rel = relation(ti, yong)
  const bianChanged = yongLower ? bianLower : bianUpper
  const bianRel = relation(ti, bianChanged)
  const huTi = ti === upper ? huUpper : huLower
  const huYong = ti === upper ? huLower : huUpper
  const huTiRel = relation(ti, huTi)
  const huYongRel = relation(ti, huYong)

  const term = SEASON_BY_BRANCH[monthBranch] ?? 'SPRING'
  const tiStr = strength(ti, term)
  const yongStr = strength(yong, term)

  const others = [huTi, huYong, bianChanged]
  const rels = others.map((o) => relation(ti, o))
  const count = (r: string) => rels.filter((x) => x === r).length + (rel === r ? 1 : 0)
  const trigramCount = (c: string) => [upper, lower, huUpper, huLower, bianUpper, bianLower].filter((t) => t.code === c).length
  const generatesTi = others.filter((o) => relation(ti, o) === 'YONG_SHENG_TI').map((o) => o.code)
  const state = req.waiyingState ? String(req.waiyingState).toUpperCase() : ''
  const hasExternal = !!(state || req.waiyingDirection || req.waiyingColor)

  const ctx: Ctx = {
    yong: { relation: rel, trigram: yong.code, strength: yongStr },
    ti: { trigram: ti.code, strength: tiStr },
    ben: { movingLine: moving },
    bian: { relation: bianRel, trigram: bianChanged.code, shengTi: bianRel === 'YONG_SHENG_TI' },
    hu: { shengTi: huTiRel === 'YONG_SHENG_TI' || huYongRel === 'YONG_SHENG_TI' },
    month: { term, season: term === 'EARTH_MONTH' ? 'SUMMER' : term },
    season: { rulingElement: RULING[term] },
    others: {
      count: { YONG_SHENG_TI: count('YONG_SHENG_TI'), YONG_KE_TI: count('YONG_KE_TI'), TI_KE_YONG: count('TI_KE_YONG'), TI_SHENG_YONG: count('TI_SHENG_YONG'), BI_HE: count('BI_HE') },
      generatesTiTrigrams: generatesTi,
    },
    chart: {
      complete: true, hasBian: true, hasHu: true,
      hasShengTi: count('YONG_SHENG_TI') > 0, hasKeTi: count('YONG_KE_TI') > 0,
      count: Object.fromEntries(CODES.map((c) => [c, trigramCount(c)])),
    },
    casting: { system: method === 'DIRECTION' ? 'HOUTIAN' : 'XIANTIAN', method: method === 'DIRECTION' ? 'HOUTIAN_DUANFA' : method, quietRoom: !hasExternal },
    question: { topic: topicCode },
    querent: { posture: state || undefined },
    context: { posture: state ? STATE_CONTEXT[state] : undefined, hasExternal },
    waiying: { present: hasExternal },
    timing: {},
  }

  const matched = (cats: string[], topic?: string) => RULES.filter((r) => cats.includes(r.category ?? '') && (topic === undefined || r.topicCode === topic) && evalCond(r.when, ctx))

  const tiYongRules = [
    ...matched(['ti_yong_relation']).filter((r) => r.ruleId.startsWith('ty_relation_')),
    ...matched(['seasonal_strength']).slice(0, 2),
    ...matched(['ben_hu_bian_evolution']).slice(0, 3),
    ...matched(['trigram_influence']).slice(0, 2),
    ...matched(['inner_outer_motion']).slice(0, 1),
    ...matched(['tiyong_advanced']).slice(0, 2),
  ]
  const tiYong: T.MeihuaConclusion[] = [
    {
      ruleId: 'mh_chart_overview',
      title: '本卦' + hexagram(upper, lower).fullName + '，' + LINE_NAMES[moving - 1] + '动',
      text: '动者为用，静者为体。体为主，用为事。',
      plainText: '本卦上' + upper.name + '下' + lower.name + '，' + LINE_NAMES[moving - 1] + '动，故' + (yongLower ? '下' : '上') + '卦' + yong.name + '为用、' + (yongLower ? '上' : '下') + '卦' + ti.name + '为体。互卦上' + huUpper.name + '下' + huLower.name + (pure ? '（纯' + upper.name + '无互，互其变卦）' : '') + '，变卦为' + hexagram(bianUpper, bianLower).fullName + '。体' + ti.name + '属' + ti.elementName + '，用' + yong.name + '属' + yong.elementName + '，体用关系为' + RELATION_NAME[rel] + '。',
      polarity: 'NEUTRAL', level: 'CORE', tags: ['卦象'], category: 'overview',
      citations: [{ book: '《梅花易数》', chapter: '卷二·占卜总决', lineStart: 559, lineEnd: 559, quote: '体用即动静之说。体为主，用为事。', note: null, source: '梅花易数-宋-邵雍.txt' }],
    },
    ...tiYongRules.map((r) => toConclusion(r, ['体用'])),
    {
      ruleId: 'mh_hu_bian_relation',
      title: '互变与体卦的生克',
      text: '大凡占卜，以体为其主，互用变皆为应。',
      plainText: '体互' + huTi.name + '与体卦为' + RELATION_NAME[huTiRel] + '，用互' + huYong.name + '与体卦为' + RELATION_NAME[huYongRel] + '；变卦中变化的' + bianChanged.name + '与体卦为' + RELATION_NAME[bianRel] + '。原典以用为即应、互为中间之应、变为终应。',
      polarity: 'NEUTRAL', level: 'REFERENCE', tags: ['互卦', '变卦'], category: 'evolution',
      citations: [{ book: '《梅花易数》', chapter: '卷三·体用互变之诀', lineStart: 820, lineEnd: 820, quote: '大凡占卜，以体为其主，互用变皆为应。', note: null, source: '梅花易数-宋-邵雍.txt' }],
    },
  ]

  let topicReadings: T.MeihuaConclusion[]
  if (topicCode === 'GENERAL') {
    topicReadings = matched(['ti_yong_relation']).filter((r) => !r.ruleId.startsWith('ty_relation_')).slice(0, 4).map((r) => toConclusion(r, ['综合']))
    if (!topicReadings.length) topicReadings = matched(['ti_yong_relation']).map((r) => toConclusion(r, ['综合']))
  } else {
    topicReadings = RULES.filter((r) => r.topicCode === topicCode && evalCond(r.when, ctx)).map((r) => toConclusion(r, [topicInfo.topic]))
  }

  const xiantian = method !== 'DIRECTION'
  const yingqiRules = RULES.filter((r) => r.category === 'yingqi' && (xiantian || r.ruleId !== 'MH-YQ-001') && (!xiantian || r.ruleId !== 'MH-YQ-015'))
  const yingqi: T.MeihuaConclusion[] = yingqiRules.filter((r) => !state || !['MH-YQ-003', 'MH-YQ-004', 'MH-YQ-005'].includes(r.ruleId) || true).slice(0, 6).map((r) => toConclusion(r, ['应期']))

  const waiyingRules = RULES.filter((r) => r.category === 'waiying_keying')
  const waiying: T.MeihuaConclusion[] = []
  const waiyingNotes: string[] = []
  if (hasExternal) {
    const parts: string[] = []
    if (state) parts.push('自身动静为「' + (STATE_NAME[state] ?? state) + '」')
    if (req.waiyingDirection) parts.push('外应方位在' + (DIRECTION_NAME[String(req.waiyingDirection).toUpperCase()] ?? req.waiyingDirection))
    if (req.waiyingColor) parts.push('外应颜色为' + (COLOR_NAME[String(req.waiyingColor).toUpperCase()] ?? req.waiyingColor))
    waiyingNotes.push('已记录外应：' + parts.join('，') + '。外应只作卦象之外的辅助观察，仍以体用为主。')
    if (state) {
      const fast = state === 'WALKING' || state === 'RUNNING'
      waiying.push({
        ruleId: 'mh_posture',
        title: '自身动静：' + (STATE_NAME[state] ?? state),
        text: '坐则事应迟，行则事应速，走则愈速，卧则愈迟之类。',
        plainText: fast ? '原典认为起卦时行走，事情的应期相对较快；这是古籍中的迟速参考。' : state === 'STANDING' ? '原典认为站立时事情的应期不快不慢，以成卦之数参看。' : '原典认为坐、卧时事情的应期相对较迟；这是古籍中的迟速参考。',
        polarity: 'NEUTRAL', level: 'REFERENCE', tags: ['外应'], category: 'waiying_keying',
        citations: [{ book: '《梅花易数》', chapter: '卷二·占卜总决', lineStart: 561, lineEnd: 561, quote: '坐则事应迟，行则事应速，走则愈速，卧则愈迟之类。', note: null, source: '梅花易数-宋-邵雍.txt' }],
      })
    }
    if (req.waiyingDirection) {
      const d = String(req.waiyingDirection).toUpperCase()
      const t = trigram(DIRECTION_TO_TRIGRAM[d] ?? 'QIAN')
      const r = relation(ti, t)
      waiying.push({
        ruleId: 'mh_waiying_direction',
        title: '外应方位' + (DIRECTION_NAME[d] ?? d) + '属' + t.name,
        text: t.name + '为' + (t.nature ?? '') + '，后天居' + (t.houtianDirection ?? '') + '。',
        plainText: '后天方位' + (DIRECTION_NAME[d] ?? d) + '对应' + t.name + '卦，五行属' + t.elementName + '，与体卦' + ti.name + '的关系为' + RELATION_NAME[r] + '。',
        polarity: 'NEUTRAL', level: 'REFERENCE', tags: ['外应', '方位'], category: 'waiying_keying',
        citations: t.citations?.slice(0, 1) ?? [],
      })
    }
    waiying.push(...waiyingRules.slice(0, 3).map((r) => toConclusion(r, ['外应'])))
  } else {
    waiyingNotes.push('本次未填写外应与行坐立状态。可展开起卦工作台中的「外应与行坐立状态」补充记录。')
    waiying.push(...waiyingRules.slice(0, 2).map((r) => toConclusion(r, ['外应'])))
  }

  const insight = (role: 'TI' | 'YONG', t: T.MeihuaTrigramInfo): T.MeihuaTrigramInsight => ({
    role, roleName: role === 'TI' ? '体卦' : '用卦',
    trigram: { code: t.code, number: t.number, name: t.name, symbol: t.symbol, binary: t.binary, element: t.element, elementName: t.elementName, houtianDirection: t.houtianDirection, nature: t.nature, familyRole: t.familyRole },
    categories: t.categories ?? null, text: t.text ?? null, plainText: t.plainText ?? null, citations: t.citations ?? [],
  })

  const ben = hexagram(upper, lower)
  const question = req.question ? String(req.question).slice(0, 100) : null
  return {
    ruleSetVersion: MEIHUA_VERSION,
    method,
    methodName: METHOD_NAME[method],
    topic: topicCode,
    topicTitle: topicInfo.topic,
    question,
    castTime: lunar.solarDateTime,
    lunarInfo: { ...lunar, monthBranch },
    chart: {
      movingLine: moving,
      tiPosition: yongLower ? 'UPPER' : 'LOWER',
      yongPosition: yongLower ? 'LOWER' : 'UPPER',
      tiTrigram: ben.upperTrigram.number === ti.number ? ben.upperTrigram : ben.lowerTrigram,
      yongTrigram: ben.upperTrigram.number === yong.number ? ben.upperTrigram : ben.lowerTrigram,
      tiYongRelation: relationInfo(rel),
      monthSeason: {
        monthBranch, term, name: SEASON_NAME[term] + '（' + monthBranch + '月）', rulingElement: RULING[term],
        tiStrength: tiStr, tiStrengthName: STRENGTH_NAME[tiStr], yongStrength: yongStr, yongStrengthName: STRENGTH_NAME[yongStr],
      },
      benGua: ben,
      huGua: hexagram(huUpper, huLower),
      bianGua: hexagram(bianUpper, bianLower),
      bianRelation: relationInfo(bianRel),
      huTiRelation: relationInfo(huTiRel),
      huYongRelation: relationInfo(huYongRel),
      huFromBian: pure,
      notes,
    },
    sections: {
      tiYong,
      topicReadings,
      yingqi,
      waiying,
    },
    trigramInsights: { ti: insight('TI', ti), yong: insight('YONG', yong) },
    castingNotes: notes,
    disclaimer: MEIHUA_DISCLAIMER,
  }
}
