import type { BirthInput, Chart, ChartOptions, Citation, Conclusion, Decade, DecadeTrend, Gender, HiddenStem, Level, Pillar, Province, Report, TiaoHouEffect, TiaoHouGrade, TiaoHouLuck, TiaoHouStem, Topic } from '../types'
import matrix from './tiaohou-matrix.json'
import { BRANCHES, JIAZI, STEMS, TOPICS } from '@/utils/bazi'
import { computePillars, resolveBirth } from './calendar'
import samples from './conclusions.json'

export const RULE_VERSION = '0.1.0'

const PLACES: [string, string, [string, string, number][]][] = [
  ['110000', '北京市', [['110100', '北京市', 116.4]]],
  ['120000', '天津市', [['120100', '天津市', 117.2]]],
  ['310000', '上海市', [['310100', '上海市', 121.47]]],
  ['500000', '重庆市', [['500100', '重庆市', 106.55]]],
  ['130000', '河北省', [['130100', '石家庄市', 114.51], ['130200', '唐山市', 118.18]]],
  ['140000', '山西省', [['140100', '太原市', 112.55]]],
  ['150000', '内蒙古自治区', [['150100', '呼和浩特市', 111.75]]],
  ['210000', '辽宁省', [['210100', '沈阳市', 123.43], ['210200', '大连市', 121.61]]],
  ['220000', '吉林省', [['220100', '长春市', 125.32]]],
  ['230000', '黑龙江省', [['230100', '哈尔滨市', 126.53]]],
  ['320000', '江苏省', [['320100', '南京市', 118.8], ['320500', '苏州市', 120.58]]],
  ['330000', '浙江省', [['330100', '杭州市', 120.16], ['330200', '宁波市', 121.55]]],
  ['340000', '安徽省', [['340100', '合肥市', 117.23]]],
  ['350000', '福建省', [['350100', '福州市', 119.3], ['350200', '厦门市', 118.09], ['350500', '泉州市', 118.68]]],
  ['360000', '江西省', [['360100', '南昌市', 115.86]]],
  ['370000', '山东省', [['370100', '济南市', 117.12], ['370200', '青岛市', 120.38]]],
  ['410000', '河南省', [['410100', '郑州市', 113.63]]],
  ['420000', '湖北省', [['420100', '武汉市', 114.3]]],
  ['430000', '湖南省', [['430100', '长沙市', 112.94]]],
  ['440000', '广东省', [['440100', '广州市', 113.26], ['440300', '深圳市', 114.06], ['441200', '肇庆市', 112.47]]],
  ['450000', '广西壮族自治区', [['450100', '南宁市', 108.37]]],
  ['460000', '海南省', [['460100', '海口市', 110.2]]],
  ['510000', '四川省', [['510100', '成都市', 104.07]]],
  ['520000', '贵州省', [['520100', '贵阳市', 106.71], ['520300', '遵义市', 106.93], ['520500', '毕节市', 105.29]]],
  ['530000', '云南省', [['530100', '昆明市', 102.83]]],
  ['540000', '西藏自治区', [['540100', '拉萨市', 91.14]]],
  ['610000', '陕西省', [['610100', '西安市', 108.94]]],
  ['620000', '甘肃省', [['620100', '兰州市', 103.83]]],
  ['630000', '青海省', [['630100', '西宁市', 101.78]]],
  ['640000', '宁夏回族自治区', [['640100', '银川市', 106.23]]],
  ['650000', '新疆维吾尔自治区', [['650100', '乌鲁木齐市', 87.62]]],
]

export const BIRTHPLACES: Province[] = PLACES.map(([code, name, children]) => ({
  code,
  name,
  children: children.map(([c, n, longitude]) => ({ code: c, name: n, longitude })),
}))

const HIDDEN = ['癸', '己癸辛', '甲丙戊', '乙', '戊乙癸', '丙庚戊', '丁己', '己丁乙', '庚壬戊', '辛', '戊辛丁', '壬甲']
const NAYIN = '海中金 炉中火 大林木 路旁土 剑锋金 山头火 涧下水 城头土 白蜡金 杨柳木 泉中水 屋上土 霹雳火 松柏木 长流水 沙中金 山下火 平地木 壁上土 金箔金 覆灯火 天河水 大驿土 钗钏金 桑柘木 大溪水 沙中土 天上火 石榴木 大海水'.split(' ')
const ZODIAC = '鼠牛虎兔龙蛇马羊猴鸡狗猪'
const GODS = ['比肩', '劫财', '食神', '伤官', '偏财', '正财', '七煞', '正官', '偏印', '正印']

function god(day: number, other: number): string {
  const rel = (Math.floor(other / 2) - Math.floor(day / 2) + 5) % 5
  return GODS[rel * 2 + (day % 2 === other % 2 ? 0 : 1)]
}

function pillar(gz: string, day: number, palace: string, isDay = false): Pillar {
  const gan = gz[0]
  const zhi = gz[1]
  const weights: HiddenStem['weight'][] = ['MAIN', 'MIDDLE', 'RESIDUAL']
  return {
    gan,
    zhi,
    ganZhi: gz,
    ganTenGod: isDay ? '日主' : god(day, STEMS.indexOf(gan)),
    hiddenStems: [...HIDDEN[BRANCHES.indexOf(zhi)]].map((g, i) => ({ gan: g, tenGod: god(day, STEMS.indexOf(g)), weight: weights[i] })),
    naYin: NAYIN[Math.floor(JIAZI.indexOf(gz) / 2)],
    palace,
  }
}

export const yearGanZhi = (year: number) => JIAZI[(((year - 4) % 60) + 60) % 60]

const LUNAR_MONTH_TEXT = ['正', '二', '三', '四', '五', '六', '七', '八', '九', '十', '冬', '腊']
const LUNAR_DAY_TEXT = ['初一', '初二', '初三', '初四', '初五', '初六', '初七', '初八', '初九', '初十', '十一', '十二', '十三', '十四', '十五', '十六', '十七', '十八', '十九', '二十', '廿一', '廿二', '廿三', '廿四', '廿五', '廿六', '廿七', '廿八', '廿九', '三十']
const CN_DIGITS = '〇一二三四五六七八九'
const cnYear = (y: number) => String(y).split('').map((c) => CN_DIGITS[Number(c)]).join('')
const HOUR_NAMES: Record<string, string> = { 子: '子时', 丑: '丑时', 寅: '寅时', 卯: '卯时', 辰: '辰时', 巳: '巳时', 午: '午时', 未: '未时', 申: '申时', 酉: '酉时', 戌: '戌时', 亥: '亥时' }

function lunarTextOf(l: { year: number; month: number; day: number; leap: boolean }, hourZhi: string | null): string {
  const month = (l.leap ? '闰' : '') + LUNAR_MONTH_TEXT[l.month - 1] + '月'
  return cnYear(l.year) + '年' + month + (LUNAR_DAY_TEXT[l.day - 1] ?? '') + (hourZhi ? ' ' + HOUR_NAMES[hourZhi] : '')
}

/**
 * Mock 排盘：直接输入八字时沿用用户所选干支；公历 / 农历输入按年月日时推算四柱
 * （年柱以立春为界、月柱以节为界、日柱按日、时柱按时辰；真太阳时按经度校正）。
 */
export function mockChart(birth: BirthInput, options: ChartOptions): Chart {
  const calc = birth.calendarType === 'PILLARS' ? null : computePillars(resolveBirth(birth), birth, options)
  const p = birth.calendarType === 'PILLARS' && birth.pillars
    ? birth.pillars
    : calc
      ? { year: calc.year, month: calc.month, day: calc.day, hour: calc.hour }
      : { year: '戊寅', month: '甲子', day: '甲辰', hour: '甲戌' }
  const day = STEMS.indexOf(p.day[0])
  const yearIdx = JIAZI.indexOf(p.year)
  const monthIdx = JIAZI.indexOf(p.month)
  const forward = (yearIdx % 2 === 0) === (birth.gender === 'MALE')
  const birthYear = birth.calendarType === 'SOLAR' ? Number(birth.solarDate!.slice(0, 4)) : birth.calendarType === 'LUNAR' ? birth.lunarYear : birth.birthYear
  const dt = calc ? `${calc.beijing}:00+08:00` : null
  const applied = !!calc?.trueSolarApplied
  const decades: Decade[] = Array.from({ length: 8 }, (_, i) => {
    const gz = JIAZI[(monthIdx + (forward ? i + 1 : -(i + 1)) + 120) % 60]
    const start = birthYear ? birthYear + 5 + i * 10 : null
    return { index: i + 1, ganZhi: gz, startYear: start, endYear: start ? start + 9 : null, startAge: 5 + i * 10, ganTenGod: god(day, STEMS.indexOf(gz[0])) }
  })
  return {
    pillars: {
      year: pillar(p.year, day, '祖基'),
      month: pillar(p.month, day, '父母'),
      day: pillar(p.day, day, '夫妻', true),
      hour: birth.hourUnknown || !p.hour ? null : pillar(p.hour, day, '子女'),
    },
    dayMaster: p.day[0],
    gender: birth.gender,
    zodiac: ZODIAC[BRANCHES.indexOf(p.year[1])],
    threePillarsOnly: !!birth.hourUnknown,
    calendar: {
      solarDateTime: dt,
      lunarText: calc ? lunarTextOf(calc.lunar, birth.hourUnknown || !p.hour ? null : p.hour[1]) : null,
      beijingTime: dt,
      trueSolarTimeApplied: applied,
      trueSolarDateTime: applied && calc ? `${calc.effective}:00+08:00` : null,
      birthplace: applied ? options.birthplace : null,
      lateZiDayPolicy: 'NO_CHANGE',
    },
    monthCommand: { monthZhi: p.month[1], solarTerm: calc ? calc.solarTerm : null, daysAfterTerm: calc ? calc.daysAfterTerm : null, rulingStem: HIDDEN[BRANCHES.indexOf(p.month[1])][0] },
    luck: { direction: forward ? 'FORWARD' : 'BACKWARD', startAgeText: '4年5月5天13时', startDateTime: birthYear ? `${birthYear + 5}-05-29T09:30:00+08:00` : null, decades },
    features: {
      dayMasterStrength: 'STRONG',
      strengthScore: 62,
      pattern: '建禄月劫',
      usefulGod: '食神',
      favorable: ['食神', '偏财'],
      unfavorable: ['正印', '劫财'],
      relations: [{ type: 'CHONG', positions: ['day', 'hour'], members: [p.day[1], (p.hour ?? p.day)[1]], resolved: false }].filter(() => !birth.hourUnknown) as Chart['features']['relations'],
    },
  }
}

const SECTION_TITLE: Record<string, string> = {
  strength: '日主旺衰', pattern: '格局成败', fortune: '吉凶大势', year: '岁运参看', palace: '宫分', star: '星神',
  hour: '时干', decade: '大运气象', migration: '迁移外出', career: '出身地位', wealth: '财星', health: '五行气血', nature: '性情气象',
}
const LEVELS: Level[] = ['GOOD', 'FAIR', 'MIXED', 'CAUTION']
const levelFor = (y: number) => LEVELS[(y * 7) % 4]

interface Sample { topic: Topic; section: string; gender: 'ANY' | Gender; hour: boolean; c: Conclusion }

const decadeLevel = (_gz: string, i: number) => LEVELS[i % 4]

const DECADE_TEXT: Record<Level, { title: string; text: string; plain: string; polarity: Conclusion['polarity'] }> = {
  GOOD: { title: '大运助喜用', text: '此步大运扶助命中喜用，十年之间气机顺遂，宜乘势进取。', plain: '这十年的大运在扶助命中的喜用神，整体比较顺遂，适合把握机会、积极进取。', polarity: 'POSITIVE' },
  FAIR: { title: '大运平和', text: '此步大运与命局相安，无大冲克，十年之间平稳渐进。', plain: '这十年的大运和命局相处平和，没有明显的冲克，整体平稳，适合循序渐进。', polarity: 'NEUTRAL' },
  MIXED: { title: '大运喜忌相杂', text: '此步大运喜忌互见，吉凶参半，须看流年配合，分别取舍。', plain: '这十年的大运里喜神和忌神都有出现，好坏参半，要结合每一年的流年来分别判断。', polarity: 'NEUTRAL' },
  CAUTION: { title: '大运逢忌神', text: '此步大运助起命中忌神，或与命局冲战，十年之间宜守不宜攻，多加留意。', plain: '这十年的大运会助长命中的忌神，或者与命局相冲，适合稳守、谨慎行事，多加留意。', polarity: 'CAUTION' },
}

function decadeCitations(): Conclusion['citations'] {
  const src = (samples as Sample[]).find((x) => x.c.ruleId === 'ZPZQ-25-LN-XI-001')
  return src ? structuredClone(src.c.citations) : []
}

/** Mock 十年大运：按 chart.luck.decades 生成 8 步走势，并给出所选步的差异化结论 */
function fillDecade(report: Report, chart: Chart, decadeIndex: number | null) {
  const decades = chart.luck.decades
  const now = new Date(Date.now() + 8 * 3600_000).getUTCFullYear()
  const trend: DecadeTrend[] = decades.map((d, i) => ({
    index: d.index,
    ganZhi: d.ganZhi,
    startAge: d.startAge,
    endAge: d.startAge != null ? d.startAge + 9 : null,
    startYear: d.startYear,
    endYear: d.endYear,
    level: decadeLevel(d.ganZhi, i),
  }))
  let sel = decadeIndex != null ? trend.find((t) => t.index === decadeIndex) : undefined
  if (!sel) {
    sel = trend.find((t) => t.startYear != null && t.endYear != null && now >= t.startYear && now <= t.endYear)
      ?? (trend.length && trend[0].startYear != null && now < trend[0].startYear ? trend[0] : trend[trend.length - 1])
  }
  if (!sel) return
  report.decadeInfo = { index: sel.index, ganZhi: sel.ganZhi, startAge: sel.startAge, endAge: sel.endAge, startYear: sel.startYear, endYear: sel.endYear, trend }
  const level = sel.level ?? 'FAIR'
  const t = DECADE_TEXT[level]
  const ageText = sel.startAge != null && sel.endAge != null ? `${sel.startAge}–${sel.endAge}岁` : ''
  const yearText = sel.startYear != null && sel.endYear != null ? `（${sel.startYear}–${sel.endYear}年）` : ''
  const head = `第${sel.index}步大运${sel.ganZhi}${ageText ? '，' + ageText : ''}${yearText}`
  const cites = decadeCitations()
  const god = decades.find((d) => d.index === sel!.index)?.ganTenGod
  const conclusions: Conclusion[] = [
    { ruleId: `MOCK-DY-${level}-01`, title: t.title, text: `${head}：${t.text}`, plainText: `${head}：${t.plain}`, polarity: t.polarity, level, tags: ['大运', sel.ganZhi], school: 'ANY', citations: cites },
  ]
  if (god) conclusions.push({
    ruleId: `MOCK-DY-GOD-${sel.index}`, title: `运干为${god}`,
    text: `此运天干${sel.ganZhi[0]}为${god}，须配命中干支统观，为喜则助，为忌则损。`,
    plainText: `这步大运的天干是${sel.ganZhi[0]}，对应十神为${god}，要和命局中的干支一起看：若是喜用则有帮助，若是忌神则有损耗。`,
    polarity: 'NEUTRAL', level: null, tags: ['大运', god], school: 'ANY', citations: cites,
  })
  report.sections = [{ key: 'decade', title: '大运气象', conclusions }]
  report.summary = { level, text: `${head}，此运${{ GOOD: '顺遂', FAIR: '平稳', MIXED: '吉凶参半', CAUTION: '宜谨慎' }[level]}。` }
  report.notices = report.notices.filter((n) => n !== '本专项暂无匹配的文档规则')
}


interface MatrixRow {
  dayStem: string
  monthBranch: string
  monthName: string
  climate: string
  primaryStems: string[]
  secondaryStems: string[]
  tabooStems: string[]
  classical: string
  plain: string
  citation: Citation | null
}

const HIDDEN_OF: Record<string, string[]> = {
  子: ['癸'], 丑: ['己', '癸', '辛'], 寅: ['甲', '丙', '戊'], 卯: ['乙'], 辰: ['戊', '乙', '癸'],
  巳: ['丙', '庚', '戊'], 午: ['丁', '己'], 未: ['己', '丁', '乙'], 申: ['庚', '壬', '戊'],
  酉: ['辛'], 戌: ['戊', '辛', '丁'], 亥: ['壬', '甲'],
}
const STEM_EL: Record<string, string> = { 甲: '木', 乙: '木', 丙: '火', 丁: '火', 戊: '土', 己: '土', 庚: '金', 辛: '金', 壬: '水', 癸: '水' }
const KE: Record<string, string> = { 木: '土', 土: '水', 水: '火', 火: '金', 金: '木' }

function gradeOf(score: number): TiaoHouGrade {
  if (score >= 75) return '吉'
  if (score >= 50) return '平'
  if (score >= 30) return '慎'
  return '凶'
}
function levelOfGrade(g: TiaoHouGrade): Level {
  if (g === '吉') return 'GOOD'
  if (g === '平') return 'FAIR'
  if (g === '慎') return 'MIXED'
  return 'CAUTION'
}
function polarityOfGrade(g: TiaoHouGrade): Conclusion['polarity'] {
  if (g === '吉') return 'POSITIVE'
  if (g === '平') return 'NEUTRAL'
  if (g === '慎') return 'CAUTION'
  return 'NEGATIVE'
}

function locate(chart: Chart, stem: string): { status: TiaoHouStem['status']; rooted: boolean; positions: TiaoHouStem['positions'] } {
  const keys = ['year', 'month', 'day', 'hour'] as const
  const revealed: TiaoHouStem['positions'] = []
  const hidden: TiaoHouStem['positions'] = []
  const hiddenAll: string[] = []
  for (const k of keys) {
    const p = chart.pillars[k]
    if (!p) continue
    if (k !== 'day' && p.gan === stem) revealed.push(k)
    const hs = p.hiddenStems.map((h) => h.gan)
    hiddenAll.push(...hs)
    if (hs.includes(stem)) hidden.push(k)
  }
  const rooted = hiddenAll.some((h) => STEM_EL[h] === STEM_EL[stem])
  if (revealed.length) return { status: 'REVEALED', rooted, positions: revealed }
  if (hidden.length) return { status: 'HIDDEN', rooted, positions: hidden }
  return { status: 'ABSENT', rooted: false, positions: [] }
}

function luckEffects(row: MatrixRow, stems: TiaoHouStem[], ganZhi: string): TiaoHouEffect[] {
  const L = ganZhi[0]
  const Z = HIDDEN_OF[ganZhi[1]]?.[0]
  const effects: TiaoHouEffect[] = []
  const primary = stems.filter((s) => s.role === 'PRIMARY')
  const revealedPrimary = primary.filter((s) => s.status === 'REVEALED')
  const missingReveal = primary.filter((s) => s.status !== 'REVEALED')
  if (missingReveal.some((s) => s.stem === L)) effects.push({ type: 'SUPPLEMENT', stem: L })
  else if (Z && primary.some((s) => s.stem === Z && s.status === 'ABSENT') && !missingReveal.some((s) => s.stem === L)) effects.push({ type: 'SUPPLEMENT', stem: Z })
  const taboo = row.tabooStems.includes(L)
  const breaks = taboo && revealedPrimary.some((s) => KE[STEM_EL[L]] === STEM_EL[s.stem])
  if (breaks) effects.push({ type: 'BREAK', stem: L })
  else if (row.secondaryStems.includes(L) && !stems.some((s) => s.stem === L && s.status === 'REVEALED')) effects.push({ type: 'ASSIST', stem: L })
  else if (taboo) effects.push({ type: 'DISTURB', stem: L })
  return effects
}

function luckScore(natal: number, effects: TiaoHouEffect[]) {
  let n = natal
  for (const e of effects) {
    if (e.type === 'SUPPLEMENT') n += 8
    if (e.type === 'ASSIST') n += 3
    if (e.type === 'BREAK') n -= 10
    if (e.type === 'DISTURB') n -= 4
  }
  return Math.max(0, Math.min(100, Math.round(n)))
}

function fillTiaoHou(report: Report, chart: Chart, targetYear: number | null) {
  const dayStem = chart.dayMaster
  const monthBranch = chart.pillars.month.zhi
  const row = (matrix as MatrixRow[]).find((e) => e.dayStem === dayStem && e.monthBranch === monthBranch)
  if (!row) return
  const stems: TiaoHouStem[] = []
  const push = (list: string[], role: TiaoHouStem['role']) => {
    list.forEach((stem, i) => stems.push({ stem, role, order: i + 1, ...locate(chart, stem) }))
  }
  push(row.primaryStems, 'PRIMARY')
  push(row.secondaryStems, 'SECONDARY')
  push(row.tabooStems, 'TABOO')
  let score = 50
  row.primaryStems.forEach((stem, i) => {
    const w = i === 0 ? 20 : 10
    const st = stems.find((s) => s.stem === stem && s.role === 'PRIMARY')!
    if (st.status === 'REVEALED') score += w
    else if (st.status === 'HIDDEN') score += w / 2
    else score -= w / 2
  })
  for (const s of stems) {
    if (s.role === 'SECONDARY' && s.status === 'REVEALED') score += 4
    if (s.role === 'TABOO' && s.status === 'REVEALED') score -= 8
  }
  score = Math.max(0, Math.min(100, Math.round(score)))
  const grade = gradeOf(score)
  const decades: TiaoHouLuck[] = chart.luck.decades.map((d) => {
    const effects = luckEffects(row, stems, d.ganZhi)
    const sc = luckScore(score, effects)
    return { index: d.index, ganZhi: d.ganZhi, startAge: d.startAge, endAge: d.startAge != null ? d.startAge + 9 : null, startYear: d.startYear, endYear: d.endYear, score: sc, grade: gradeOf(sc), effects, ruleIds: [] }
  })
  let year: TiaoHouLuck | null = null
  if (targetYear) {
    const ganZhi = yearGanZhi(targetYear)
    const effects = luckEffects(row, stems, ganZhi)
    const sc = luckScore(score, effects)
    year = { year: targetYear, ganZhi, score: sc, grade: gradeOf(sc), effects, ruleIds: [] }
  }
  const cite = row.citation ? [row.citation] : []
  const conclusion: Conclusion = {
    ruleId: `QT-MATRIX-${dayStem}-${monthBranch}`,
    title: '调候总纲',
    text: row.classical,
    plainText: row.plain,
    classicalText: row.classical,
    polarity: polarityOfGrade(grade),
    level: levelOfGrade(grade),
    tags: ['穷通调候'],
    school: 'ANY',
    citations: cite,
  }
  report.ruleSetVersion = '1.0.0'
  report.targetYear = targetYear
  report.summary = { level: levelOfGrade(grade), text: `${dayStem}日生于${row.monthName}${monthBranch}月，${row.climate}。` }
  report.sections = [
    { key: 'principle', title: '调候总纲', conclusions: [conclusion] },
    { key: 'natal', title: '原局调候', conclusions: [] },
    { key: 'luck', title: '岁运配合', conclusions: [] },
  ]
  report.notices = ['穷通调候为传统文化参考，评分仅反映用神配合程度']
  if (chart.threePillarsOnly) report.notices.unshift('时辰不详，调候仅按三柱计算')
  report.tiaoHou = {
    mode: 'TIAO_HOU',
    dayStem,
    monthBranch,
    monthName: row.monthName,
    monthHalf: null,
    climate: row.climate,
    score,
    grade,
    corePrinciple: { classical: row.classical, plain: row.plain },
    stems,
    decades,
    year,
  }
}

export function mockReport(topic: Topic, chart: Chart, options: ChartOptions, targetYear: number | null, decadeIndex: number | null = null): Report {
  const topicName = TOPICS.find((t) => t.topic === topic)!.name
  const notices: string[] = []
  if (chart.threePillarsOnly) notices.push('时辰不详，时柱相关结论未计算')
  if (topic === 'CHILDREN' && chart.gender === 'FEMALE') notices.push('女命子女以食伤为子星')
  let list = (samples as Sample[]).filter(
    (s) => s.topic === topic && (s.gender === 'ANY' || s.gender === chart.gender) && (s.c.school === 'ANY' || s.c.school === options.childrenSchool) && !(s.hour && chart.threePillarsOnly),
  )
  let level: Level | null = null
  if (topic === 'YEAR' && targetYear) {
    level = levelFor(targetYear)
    const want = level === 'FAIR' ? 'GOOD' : level
    list = list.filter((s) => s.c.level === want).map((s) => ({ ...s, c: { ...s.c, level } }))
  }
  const sections: Report['sections'] = []
  for (const s of list) {
    let sec = sections.find((x) => x.key === s.section)
    if (!sec) sections.push((sec = { key: s.section, title: SECTION_TITLE[s.section] ?? s.section, conclusions: [] }))
    sec.conclusions.push(s.c)
  }
  if (!sections.length) notices.push('本专项暂无匹配的文档规则')
  const report: Report = {
    topic,
    topicName,
    targetYear: topic === 'YEAR' ? targetYear : null,
    childrenSchool: options.childrenSchool,
    ruleSetVersion: RULE_VERSION,
    summary: { level, text: list.length ? list.map((s) => s.c.title).join('、') + '。' + list[0].c.text : '本专项暂无匹配的文档规则' },
    sections,
    notices,
  }
  if (topic === 'YEAR' && targetYear) {
    const d = chart.luck.decades.find((x) => x.startYear !== null && x.endYear !== null && targetYear >= x.startYear && targetYear <= x.endYear)
    report.yearInfo = {
      year: targetYear,
      ganZhi: yearGanZhi(targetYear),
      decade: d ? { ganZhi: d.ganZhi, startYear: d.startYear, endYear: d.endYear } : null,
      trend: Array.from({ length: 9 }, (_, i) => targetYear - 4 + i).map((year) => ({ year, ganZhi: yearGanZhi(year), level: levelFor(year) })),
    }
  }
  if (topic === 'DECADE') fillDecade(report, chart, decadeIndex)
  if (topic === 'TIAO_HOU') fillTiaoHou(report, chart, targetYear)
  return report
}
