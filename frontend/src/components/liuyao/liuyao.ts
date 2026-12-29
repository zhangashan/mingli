import type { Citation, LiuyaoConclusion, LiuyaoHexagramInfo, LiuyaoMethod, LiuyaoReference, LiuyaoTopicInfo } from '@/api'

/** 六爻页面共用的展示常量与工具（字段以 backend dto/Liuyao.java 为准） */

export const LINE_NAMES = ['初爻', '二爻', '三爻', '四爻', '五爻', '六爻']
export const lineName = (p: number) => LINE_NAMES[p - 1] ?? `第${p}爻`

export const METHODS: { id: LiuyaoMethod; label: string; hint: string }[] = [
  { id: 'COIN', label: '三钱摇卦', hint: '自下而上逐爻点选三枚铜钱的字、背' },
  { id: 'AUTO', label: '自动摇卦', hint: '模拟三枚铜钱逐爻摇出六爻' },
  { id: 'TIME', label: '时间起卦', hint: '沿用梅花易数法，以年支、农历月日与时支数起卦' },
  { id: 'NUMBER', label: '数字起卦', hint: '沿用梅花易数口径，报一至三个正整数起卦' },
  { id: 'MANUAL', label: '手动排卦', hint: '直接选定本卦并勾选动爻，不勾选即为静卦' },
]

export const COIN_VALUE_NAME: Record<number, string> = { 6: '老阴', 7: '少阳', 8: '少阴', 9: '老阳' }

export interface TopicOption { code: string; title: string; defaultYongshen: string; description: string }

/** 兜底专题（code 大写，与 GET /meta/liuyao/topics 一致） */
export const FALLBACK_TOPICS: TopicOption[] = [
  { code: 'GENERAL', title: '综合', defaultYongshen: '世爻（按所问之事另取用神）', description: '' },
  { code: 'WEALTH', title: '求财', defaultYongshen: '妻财', description: '' },
  { code: 'CAREER', title: '事业功名', defaultYongshen: '官鬼', description: '' },
  { code: 'MARRIAGE', title: '婚姻感情', defaultYongshen: '男占妻财，女占官鬼；关系未明时兼看世应', description: '' },
  { code: 'HOUSING', title: '家宅阳宅', defaultYongshen: '父母（兼看二爻、世爻）', description: '' },
  { code: 'TRAVEL', title: '出行', defaultYongshen: '世爻（自占出行）', description: '' },
  { code: 'LOST_ITEM', title: '失物', defaultYongshen: '妻财（一般财物）；文书契券取父母', description: '' },
  { code: 'STUDY', title: '学业考试', defaultYongshen: '父母', description: '' },
  { code: 'COOPERATION', title: '合作谋事', defaultYongshen: '应爻（对方）', description: '' },
  { code: 'HEALTH', title: '健康参考', defaultYongshen: '世爻（自占）', description: '' },
  { code: 'AUSPICIOUS_DATE', title: '择吉', defaultYongshen: '随所择之事而定', description: '' },
  { code: 'ANNUAL', title: '流年', defaultYongshen: '世爻', description: '' },
]

export const YONGSHEN_OVERRIDES = ['世爻', '应爻', '父母', '兄弟', '子孙', '妻财', '官鬼']

export function normalizeTopics(list: LiuyaoTopicInfo[] | null | undefined): TopicOption[] {
  if (!Array.isArray(list)) return FALLBACK_TOPICS
  const out = list
    .filter((t) => t && t.code && t.title)
    .sort((a, b) => a.order - b.order)
    .map((t) => ({ code: t.code.toUpperCase(), title: t.title, defaultYongshen: t.defaultYongshenText || t.defaultYongshen, description: t.description ?? '' }))
  return out.length ? out : FALLBACK_TOPICS
}

/** 后端 yinYang 为「阳」/「阴」，同时提供 yinYangValue 0/1 */
export const isYang = (y: { yinYangValue: number }) => y.yinYangValue === 1

export const LEVEL_LABEL: Record<string, string> = { GOOD: '偏顺', FAIR: '平参', MIXED: '参半', CAUTION: '宜慎' }
export function levelTone(c: LiuyaoConclusion): string {
  const l = String(c.level)
  return l === 'GOOD' ? 'POSITIVE' : l === 'MIXED' ? 'CAUTION' : l === 'CAUTION' ? 'NEGATIVE' : 'NEUTRAL'
}
export function levelGlyph(c: LiuyaoConclusion): string {
  const l = String(c.level)
  return l === 'GOOD' ? '顺' : l === 'MIXED' ? '参' : l === 'CAUTION' ? '慎' : '平'
}

function cleanBook(file: string): { book: string; chapter: string } {
  const parts = file.split('/')
  const group = parts.length > 1 ? parts[0] : ''
  const name = (parts[parts.length - 1] ?? file).replace(/\.txt$/i, '').replace(/[.\s]+$/g, '').replace(/^[《_]+|[》_]+$/g, '').trim()
  return { book: name || '六爻古籍文献', chapter: group ? `六爻文献 · ${group}` : '六爻文献' }
}

/** 出处卡片：后端 source 已是「《书名》」形式，quote 为原文摘录 */
export function citationsOf(c: LiuyaoConclusion): Citation[] {
  const src = (c.source ?? '').trim()
  const quote = (c.quote ?? '').trim()
  if (!src && !quote) return []
  const book = src.replace(/^《|》$/g, '') || '六爻古籍文献'
  return [{ book, chapter: '六爻文献', lineStart: 0, lineEnd: 0, quote: quote || c.text, note: null, source: src || null }]
}

export function nowLocalInput(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}

/* ---------- 速查面板 ---------- */
export interface RefItem { title: string; meta: string[]; text: string; plainText: string; source: string; quote: string; group?: string }
export interface RefGroup { key: string; label: string; items: RefItem[]; searchable?: boolean; grouped?: boolean }

const str = (v: unknown) => (v == null ? '' : String(v))
const arr = (v: unknown) => (Array.isArray(v) ? v.map(str).filter(Boolean) : [])
const rows = (v: unknown): Record<string, unknown>[] => (Array.isArray(v) ? (v.filter((x) => x && typeof x === 'object') as Record<string, unknown>[]) : [])
const obj = (v: unknown): Record<string, unknown> => (v && typeof v === 'object' && !Array.isArray(v) ? (v as Record<string, unknown>) : {})
const srcOf = (x: Record<string, unknown>) => str(x.source) || (x.sourceFile ? '《' + cleanBook(str(x.sourceFile)).book + '》' : '')

const SECTION_LABEL: Record<string, string> = {
  wangshuai: '用神与旺衰', dongbian: '动变分析', topicReadings: '专题断语', yingqi: '应期参考', advanced: '高层要诀', xiangInsights: '类象取象',
}
export const sectionLabel = (s: string | null | undefined) => (s ? SECTION_LABEL[s] ?? s : '')

function numbersItems(n: Record<string, unknown>): RefItem[] {
  const out: RefItem[] = []
  for (const s of rows(n.systems)) {
    const mapping = obj(s.mapping)
    out.push({ title: str(s.name), meta: Object.entries(mapping).map(([k, v]) => `${k}${str(v)}`), text: [str(s.summary), str(s.usage)].filter(Boolean).join(' '), plainText: '', source: srcOf(s), quote: str(s.sourceQuote), group: '取数体系' })
  }
  for (const g of rows(n.guaNumbers)) {
    out.push({
      title: `${str(g.gua)}卦取数`,
      meta: [`先天 ${str(g.xiantian)}`, `后天 ${str(g.houtian)}`, `五行 ${str(g.wuxing)}`, arr(g.wuxingNumbers).length ? '五行数 ' + arr(g.wuxingNumbers).join('、') : '', arr(g.combined).length ? '综合 ' + arr(g.combined).join('') : '', arr(g.commonlyUsed).length ? '常用 ' + arr(g.commonlyUsed).join('') : ''].filter(Boolean),
      text: '', plainText: '', source: srcOf(obj(n.guaNumbersSource)), quote: str(obj(n.guaNumbersSource).sourceQuote), group: '八卦卦数',
    })
  }
  for (const r of rows(n.rules)) out.push({ title: str(r.title), meta: [], text: str(r.summary), plainText: str(r.plainText), source: srcOf(r), quote: str(r.sourceQuote), group: '取数规则' })
  return out
}

function guashenItems(g: Record<string, unknown>): RefItem[] {
  const out: RefItem[] = []
  const c = obj(g.calculation)
  if (Object.keys(c).length) {
    const table = obj(c.table)
    const meta: string[] = []
    for (const [k, v] of Object.entries(table)) meta.push(k + '：' + Object.entries(obj(v)).map(([p, b]) => p + b).join(' '))
    out.push({ title: str(c.name) || '月卦身起法', meta, text: [str(c.rule), ...arr(c.steps)].join(' '), plainText: '', source: srcOf(c), quote: str(c.sourceQuote), group: '起法' })
    for (const o of rows(c.otherScopes)) out.push({ title: str(o.name), meta: [], text: str(o.summary), plainText: '', source: srcOf(c), quote: str(o.sourceQuote), group: '起法' })
  }
  for (const r of rows(g.rules)) out.push({ title: str(r.title), meta: [], text: str(r.summary), plainText: str(r.plainText), source: srcOf(r), quote: str(r.sourceQuote), group: '卦身条文' })
  return out
}

function hexagramItems(list: LiuyaoHexagramInfo[]): RefItem[] {
  return list.map((h) => ({
    title: `${h.fullName}（${h.id}）`,
    meta: [`卦键 ${h.key}`, `${h.upper}上${h.lower}下`, `${h.palace}宫${h.palaceElement}`, h.palaceRole, `世${lineName(h.shiYao)}`, `应${lineName(h.yingYao)}`, h.isLiuChong ? '六冲' : '', h.isLiuHe ? '六合' : '', h.youhun ? '游魂' : '', h.guihun ? '归魂' : ''].filter(Boolean),
    text: '', plainText: '', source: '', quote: '', group: h.palace + '宫',
  }))
}

export function referenceGroups(ref: LiuyaoReference | null | undefined): RefGroup[] {
  if (!ref) return []
  return [
    { key: 'liushen', label: '六神临六亲', items: rows(ref.liushenLiuqin).map((x) => ({ title: `${str(x.liushen)}临${str(x.liuqin)}`, meta: arr(x.keywords), text: str(x.text), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'yaowei', label: '爻位取象', items: rows(ref.yaowei).map((x) => ({ title: str(x.name) || lineName(Number(x.position)), meta: [str(x.trigramLevel), str(x.yinYangPosition), ...arr(x.keywords)].filter(Boolean), text: str(x.text), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'dizhi', label: '地支类象', items: rows(ref.dizhi).map((x) => ({ title: `${str(x.branch)}${str(x.wuxing)}`, meta: [str(x.direction), str(x.season), str(x.zodiac) ? '生肖' + str(x.zodiac) : '', str(x.colors)].filter(Boolean), text: str(x.text), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'wuxing', label: '五行行业', items: rows(ref.wuxingIndustries).map((x) => ({ title: `${str(x.wuxing)}行`, meta: arr(x.industries), text: str(x.coreNature), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'numbers', label: '取数参考', items: numbersItems(obj(ref.numbers)), grouped: true },
    { key: 'guashen', label: '卦身', items: guashenItems(obj(ref.guashen)), grouped: true },
    { key: 'hexagrams', label: '六十四卦', items: hexagramItems(Array.isArray(ref.hexagrams) ? ref.hexagrams : []), grouped: true, searchable: true },
    {
      key: 'methodNotes', label: '方法参考', searchable: true, grouped: true,
      items: (Array.isArray(ref.methodNotes) ? ref.methodNotes : []).map((c) => ({
        title: c.title, meta: [sectionLabel(c.section), c.schoolLabel ?? ''].filter(Boolean), text: c.text, plainText: c.plainText ?? '', source: c.source ?? '', quote: c.quote ?? '', group: sectionLabel(c.section) || '其他',
      })),
    },
  ]
}
