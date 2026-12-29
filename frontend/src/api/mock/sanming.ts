/**
 * 开发环境 Mock：《三命通会》独立接口与专题增强。
 * 规则数据复制自 docs/sanming/rules，特征计算参照 verify_sanming.py 的 features()（sanming.* 精确，phase2 特征为简化近似）。
 * 本目录仅被 mock/index.ts 引用，生产构建中随 mock 一起被移除。
 */
import type * as T from '../types'
import dayHourRules from './sanming/day_hour_60.json'
import nayinRules from './sanming/nayin.json'
import specialRules from './sanming/special_patterns.json'
import nayinTable from './sanming/nayin-table.json'
import monthStemRules from './sanming/topics/month_stem.json'
import dayMasterRules from './sanming/topics/day_master.json'
import patternRules from './sanming/topics/pattern.json'
import wealthRules from './sanming/topics/wealth.json'
import kinshipRules from './sanming/topics/kinship.json'
import personalityRules from './sanming/topics/personality.json'
import luckRules from './sanming/topics/luck.json'
import { BRANCHES, STEMS } from '@/utils/bazi'

export const SANMING_VERSION = 'sanming-1.0.0'

interface Cond { all?: Cond[]; any?: Cond[]; not?: Cond; path?: string; op?: string; value?: unknown; relation?: unknown }
interface Rule {
  id: string
  module: string
  category: string
  title: string
  gender: string
  requiresHourPillar: boolean
  when: Cond
  level: T.Level
  priority: number
  topics: string[]
  then: { title: string; textTemplate: string; plainTextTemplate: string; polarity: T.Polarity; level: T.Level; tags: string[] }
  citations: { source: string; book: string; volume: string; chapter: string; lineStart: number; lineEnd: number; quote: string; note: string | null }[]
}

const DAY_HOUR = dayHourRules as unknown as Rule[]
const NAYIN = nayinRules as unknown as Rule[]
const SPECIAL = specialRules as unknown as Rule[]
const TOPIC_RULES = [monthStemRules, dayMasterRules, patternRules, wealthRules, kinshipRules, personalityRules, luckRules].flat() as unknown as Rule[]
const NY = new Map((nayinTable as { name: string; element: string; ganZhi: string[] }[]).flatMap((n) => n.ganZhi.map((gz) => [gz, n] as const)))

const ELS = ['WOOD', 'FIRE', 'EARTH', 'METAL', 'WATER']
const GE: Record<string, string> = Object.fromEntries(STEMS.map((g, i) => [g, ELS[Math.floor(i / 2)]]))
const ZE: Record<string, string> = Object.fromEntries([...BRANCHES].map((z, i) => [z, ['WATER', 'EARTH', 'WOOD', 'WOOD', 'EARTH', 'FIRE', 'FIRE', 'EARTH', 'METAL', 'METAL', 'EARTH', 'WATER'][i]]))
const HID: Record<string, string> = Object.fromEntries([...BRANCHES].map((z, i) => [z, ['癸', '己癸辛', '甲丙戊', '乙', '戊乙癸', '丙庚戊', '丁己', '己丁乙', '庚壬戊', '辛', '戊辛丁', '壬甲'][i]]))
const GODS = ['比肩', '劫财', '食神', '伤官', '偏财', '正财', '七煞', '正官', '偏印', '正印']
const GROUPS = ['比劫', '食伤', '财', '官煞', '印']
const GRP: Record<string, string> = Object.fromEntries(GODS.map((g, i) => [g, GROUPS[Math.floor(i / 2)]]))
const SEASON: Record<string, string> = Object.fromEntries([...BRANCHES].map((z, i) => [z, ['WINTER', 'WINTER', 'SPRING', 'SPRING', 'SPRING', 'SUMMER', 'SUMMER', 'SUMMER', 'AUTUMN', 'AUTUMN', 'AUTUMN', 'WINTER'][i]]))
const FRAMES: Record<string, string> = { 申子辰: 'WATER', 亥卯未: 'WOOD', 寅午戌: 'FIRE', 巳酉丑: 'METAL' }
const PURE: Record<string, string> = { 寅申巳亥: '四生', 子午卯酉: '四正', 辰戌丑未: '四库' }
const POS = ['year', 'month', 'day', 'hour'] as const

const tenGod = (dm: string, x: string) => {
  const a = STEMS.indexOf(dm)
  const b = STEMS.indexOf(x)
  return GODS[(((Math.floor(b / 2) - Math.floor(a / 2)) % 5) + 5) % 5 * 2 + (a % 2 === b % 2 ? 0 : 1)]
}
const nayinRel = (y: string, o: string): T.SanmingNayinRelation =>
  (['SAME', 'GENERATED_BY_YEAR', 'CONTROLLED_BY_YEAR', 'CONTROLS_YEAR', 'GENERATES_YEAR'] as T.SanmingNayinRelation[])[(((ELS.indexOf(o) - ELS.indexOf(y)) % 5) + 5) % 5]

type Feat = Record<string, unknown>

function features(chart: T.Chart, luck: string | null, year: string | null): Feat {
  const p = chart.pillars
  const pl: Record<string, string | null> = { year: p.year.ganZhi, month: p.month.ganZhi, day: p.day.ganZhi, hour: p.hour?.ganZhi ?? null }
  const dm = pl.day![0]
  const present = POS.filter((k) => pl[k])
  const f: Feat = { dayMaster: dm, dayMasterElement: GE[dm], gender: chart.gender, 'month.zhi': pl.month![1], 'month.season': SEASON[pl.month![1]] }
  for (const k of present) {
    const gz = pl[k]!
    f[`sanming.pillar.${k}`] = gz
    f[`sanming.pillar.${k}Zhi`] = gz[1]
    f[`sanming.nayin.${k}`] = NY.get(gz)?.name ?? null
    f[`sanming.nayin.${k}Element`] = NY.get(gz)?.element ?? null
  }
  const ye = NY.get(pl.year!)?.element ?? ''
  const chars = present.map((k) => pl[k]!).join('')
  const br = present.map((k) => pl[k]![1])
  for (const c of [...STEMS, ...BRANCHES]) f[`sanming.count.${c}`] = chars.split(c).length - 1
  f['sanming.branchFrame'] = Object.entries(FRAMES).find(([k]) => [...k].every((b) => br.includes(b)))?.[1] ?? null
  f['sanming.pureBranches'] = Object.entries(PURE).find(([k]) => new Set(br).size === 4 && [...k].every((b) => br.includes(b)))?.[1] ?? null
  f['sanming.same.monthDayStem'] = pl.month![0] === dm
  f['sanming.same.allStems'] = new Set(present.map((k) => pl[k]![0])).size === 1
  f['sanming.same.allBranches'] = new Set(br).size === 1
  const mains = br.map((b) => tenGod(dm, HID[b][0]))
  if (pl.hour) {
    const others = [pl.month!, pl.day!, pl.hour]
    f['sanming.otherPillars'] = others
    for (const k of ['month', 'day', 'hour']) f[`sanming.nayin.relation.${k}`] = nayinRel(ye, NY.get(pl[k]!)?.element ?? '')
    f['sanming.pillar.hourStemElement'] = GE[pl.hour[0]]
    f['sanming.dayHour'] = pl.day + '-' + pl.hour
    f['sanming.stemHour'] = dm + '-' + pl.hour
    for (const e of ELS) f[`sanming.nayin.otherCount.${e}`] = others.filter((o) => NY.get(o)?.element === e).length
    f['sanming.same.dayHourBranch'] = pl.day![1] === pl.hour[1]
    f['sanming.foodSameNest'] = pl.hour[1] === pl.year![1] && tenGod(pl.year![0], pl.hour[0]) === '食神'
  } else {
    // 缺时柱：依赖时柱的特征为 null
    for (const k of ['sanming.otherPillars', 'sanming.dayHour', 'sanming.stemHour', 'sanming.pillar.hourStemElement', 'sanming.same.dayHourBranch', 'sanming.foodSameNest']) f[k] = null
  }
  for (const e of ELS) {
    f[`sanming.branchElement.${e}`] = br.filter((b) => ZE[b] === e).length
    f[`sanming.charElement.${e}`] = [...chars].filter((c) => (GE[c] ?? ZE[c]) === e).length
  }
  const stems = (['year', 'month', 'hour'] as const).filter((k) => pl[k]).map((k) => tenGod(dm, pl[k]![0]))
  for (const x of GODS) f[`sanming.stemGod.${x}`] = stems.filter((s) => s === x).length
  for (const g of GROUPS) f[`sanming.stemGroup.${g}`] = stems.filter((s) => GRP[s] === g).length
  if (year) {
    f['sanming.year.fuYinDay'] = year === pl.day
    const d = (((Math.floor(STEMS.indexOf(year[0]) / 2) - Math.floor(STEMS.indexOf(dm) / 2)) % 5) + 5) % 5
    f['sanming.year.fanYinDay'] = (d === 2 || d === 3) && (((BRANCHES.indexOf(year[1]) - BRANCHES.indexOf(pl.day![1])) % 12) + 12) % 12 === 6
    f['year.dayOffendsYear'] = (((Math.floor(STEMS.indexOf(year[0]) / 2) - Math.floor(STEMS.indexOf(dm) / 2)) % 5) + 5) % 5 === 2
    f['year.rescued'] = stems.some((s) => GRP[s] === '官煞' || GRP[s] === '食伤')
  }
  if (luck) {
    f['luck.ganTenGod'] = tenGod(dm, luck[0])
    f['luck.zhiMainTenGod'] = tenGod(dm, HID[luck[1]][0])
  }
  // 简化 phase2 特征
  const allg = [...stems, ...mains]
  for (const x of GODS) {
    const n = allg.filter((g) => g === x).length
    f[`tenGods.${x}.count`] = n
    f[`tenGods.${x}.stemCount`] = stems.filter((s) => s === x).length
    f[`tenGods.${x}.transparent`] = stems.includes(x)
    f[`tenGods.${x}.level`] = ['NONE', 'WEAK', 'MODERATE', 'STRONG'][Math.min(n, 3)]
  }
  GROUPS.forEach((g, i) => {
    const n = allg.filter((x) => GRP[x] === g).length
    f[`groups.${g}.transparent`] = stems.some((s) => GRP[s] === g)
    f[`groups.${g}.present`] = n > 0
    f[`groups.${g}.mixed`] = stems.includes(GODS[2 * i]) && stems.includes(GODS[2 * i + 1])
    f[`groups.${g}.level`] = ['NONE', 'WEAK', 'MODERATE', 'STRONG', 'EXCESS'][Math.min(n, 4)]
  })
  const chong = (a: string, b: string) => (((BRANCHES.indexOf(a) - BRANCHES.indexOf(b)) % 12) + 12) % 12 === 6
  present.forEach((k) => {
    const gz = pl[k]!
    if (k !== 'day') {
      f[`pillars.${k}Gan.mainTenGod`] = tenGod(dm, gz[0])
      f[`pillars.${k}Gan.group`] = GRP[tenGod(dm, gz[0])]
    }
    const mt = tenGod(dm, HID[gz[1]][0])
    f[`pillars.${k}Zhi.mainTenGod`] = mt
    f[`pillars.${k}Zhi.group`] = GRP[mt]
    f[`pillars.${k}Zhi.clashed`] = br.some((b, j) => present[j] !== k && chong(gz[1], b))
    f[`pillars.${k}Zhi.punished`] = false
  })
  let cc = 0
  let cb = 0
  for (let i = 0; i < br.length; i++) for (let j = i + 1; j < br.length; j++) {
    if (chong(br[i], br[j])) cc++
    if ((((BRANCHES.indexOf(br[i]) + BRANCHES.indexOf(br[j])) % 12) + 12) % 12 === 1) cb++
  }
  f['rel.chongCount'] = cc
  f['rel.combineCount'] = cb
  const mg = tenGod(dm, HID[pl.month![1]][0])
  f['pattern.god'] = mg
  f['pattern.name'] = ({ 正官: '正官', 七煞: '七煞', 正财: '财', 偏财: '财', 正印: '印', 偏印: '印', 食神: '食神', 伤官: '伤官' } as Record<string, string>)[mg] ?? '建禄月劫'
  f['pattern.isZaQi'] = '辰戌丑未'.includes(pl.month![1])
  f['pattern.outer'] = null
  const help = allg.filter((x) => GRP[x] === '比劫' || GRP[x] === '印').length
  f['strength.level'] = help >= 4 ? 'STRONG' : help === 3 ? 'BALANCED' : 'WEAK'
  return f
}

function ev(c: Cond, f: Feat): boolean {
  if (c.all) return c.all.every((x) => ev(x, f))
  if (c.any) return c.any.some((x) => ev(x, f))
  if (c.not) return !ev(c.not, f)
  if (c.relation) return false
  const v = f[c.path ?? '']
  const op = c.op ?? ''
  if (op === 'exists') return v !== null && v !== undefined
  if (v === null || v === undefined) return false
  const e = c.value
  switch (op) {
    case 'eq': return v === e
    case 'ne': return v !== e
    case 'in': return Array.isArray(e) && e.includes(v)
    case 'notIn': return Array.isArray(e) && !e.includes(v)
    case 'contains': return Array.isArray(v) && v.includes(e)
  }
  if (typeof v !== 'number' || typeof e !== 'number') return false
  return ({ gt: v > e, gte: v >= e, lt: v < e, lte: v <= e } as Record<string, boolean>)[op] ?? false
}

function hits(rules: Rule[], f: Feat, chart: T.Chart): Rule[] {
  return rules
    .filter((r) => (r.gender === 'ANY' || r.gender === chart.gender) && !(r.requiresHourPillar && !chart.pillars.hour) && ev(r.when, f))
    .sort((a, b) => b.priority - a.priority)
}

function toConclusion(r: Rule): T.SanmingConclusion {
  return {
    ruleId: r.id,
    title: r.then.title ?? r.title,
    text: r.then.textTemplate,
    plainText: r.then.plainTextTemplate,
    polarity: r.then.polarity,
    level: r.then.level,
    tags: r.then.tags ?? [],
    school: 'ANY',
    citations: r.citations.map((c) => ({ book: c.book, chapter: c.chapter, lineStart: c.lineStart, lineEnd: c.lineEnd, quote: c.quote, note: c.note, source: c.source, volume: c.volume })),
    module: r.module,
    category: r.category,
  }
}

const ALL_MODULES: T.SanmingModuleKey[] = ['day_hour', 'nayin', 'special_patterns']

export function mockSanming(chart: T.Chart, modules?: unknown): T.SanmingResult {
  const wanted = Array.isArray(modules) && modules.length ? ALL_MODULES.filter((m) => modules.includes(m)) : ALL_MODULES
  const f = features(chart, null, null)
  const noHour = !chart.pillars.hour
  const notices: string[] = []
  if (noHour) notices.push('出生时辰不详，六十甲子日时断与依赖时柱的特殊外格暂无法对照，请补充出生时辰后重新排盘。')
  const out: T.SanmingModule[] = []
  for (const m of wanted) {
    if (m === 'day_hour') {
      const layers: T.SanmingDayHourLayer[] = (['stem_hour', 'combo', 'combo_cond'] as T.SanmingLayerKey[]).map((layer) => ({
        layer,
        title: { stem_hour: '总论', combo: '分论', combo_cond: '条件分论' }[layer],
        conclusions: noHour ? [] : hits(DAY_HOUR.filter((r) => r.category === 'day_hour.' + layer), f, chart).map(toConclusion),
      }))
      out.push({
        module: 'day_hour', title: '六十甲子日时断', form: 'MODE', available: !noHour,
        key: noHour ? null : String(f['sanming.dayHour']), layers,
      })
    } else if (m === 'nayin') {
      const ye = NY.get(chart.pillars.year.ganZhi)?.element ?? ''
      const pillars: T.SanmingNayinPillar[] = POS.filter((k) => chart.pillars[k]).map((k) => {
        const gz = chart.pillars[k]!.ganZhi
        const n = NY.get(gz)
        return { position: k, ganZhi: gz, nayin: n?.name ?? '', element: (n?.element ?? 'EARTH') as T.SanmingElement, relation: k === 'year' ? null : nayinRel(ye, n?.element ?? '') }
      })
      out.push({ module: 'nayin', title: '纳音五行', form: 'DIMENSION', pillars, conclusions: hits(NAYIN, f, chart).map(toConclusion) })
    } else {
      out.push({ module: 'special_patterns', title: '特殊外格', form: 'DIMENSION', conclusions: hits(SPECIAL, f, chart).slice(0, 3).map(toConclusion) })
    }
  }
  return { ruleSetVersion: SANMING_VERSION, modules: out, notices }
}

/** 专题增强：命中且 topics 包含当前专题的 ENHANCE 规则，进入 sanming_topics 分区 */
export function mockSanmingTopics(topic: T.Topic, chart: T.Chart, report: T.Report): T.SanmingConclusion[] {
  let luck: string | null = null
  let year: string | null = null
  if (topic === 'YEAR' && report.yearInfo) {
    year = report.yearInfo.ganZhi
    luck = report.yearInfo.decade?.ganZhi ?? null
  } else if (topic === 'DECADE' && report.decadeInfo) {
    luck = report.decadeInfo.ganZhi
  }
  const f = features(chart, luck, year)
  const list = hits(TOPIC_RULES.filter((r) => r.topics.includes(topic)), f, chart).map(toConclusion)
  // 演示「另说」折叠：若本专题有子平结论且有增强条文，将最后一条标为与首条子平结论口径相反的另说
  const base = report.sections.find((s) => s.key !== 'sanming_topics' && s.conclusions.length)?.conclusions[0]
  if (base && list.length) {
    const last = list[list.length - 1]
    list[list.length - 1] = { ...last, alternative: true, alternativeOf: base.ruleId, tags: ['另说', ...last.tags] }
  }
  return list
}
