import type { LiuyaoAskContext, LiuyaoBoardSide, LiuyaoConclusion, LiuyaoDominantValue, LiuyaoHexagramInfo, LiuyaoHorizon, LiuyaoMethod, LiuyaoReference, LiuyaoRequest, LiuyaoSubsceneSource, LiuyaoTopicInfo } from '@/api'

import { HIDDEN_QUOTE_NOTE, MODERN_BOOK, isModernSource, formatBookTitle, formatSourceText, normalizeBookTitle } from '@/utils/bookTitle'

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

export interface TopicOption { code: string; title: string; defaultYongshen: string; description: string; subscenes: string[] }

/** 兜底专题（code 大写，与 GET /meta/liuyao/topics 一致） */
export const FALLBACK_TOPICS: TopicOption[] = [
  { code: 'GENERAL', title: '综合', defaultYongshen: '世爻（按所问之事另取用神）', description: '', subscenes: [] },
  { code: 'WEALTH', title: '求财', defaultYongshen: '妻财', description: '', subscenes: [] },
  { code: 'CAREER', title: '事业功名', defaultYongshen: '官鬼', description: '', subscenes: [] },
  { code: 'MARRIAGE', title: '婚姻感情', defaultYongshen: '男占妻财，女占官鬼；关系未明时兼看世应', description: '', subscenes: [] },
  { code: 'HOUSING', title: '家宅阳宅', defaultYongshen: '父母（兼看二爻、世爻）', description: '', subscenes: [] },
  { code: 'TRAVEL', title: '出行', defaultYongshen: '世爻（自占出行）', description: '', subscenes: [] },
  { code: 'LOST_ITEM', title: '失物', defaultYongshen: '妻财（一般财物）；文书契券取父母', description: '', subscenes: [] },
  { code: 'STUDY', title: '学业考试', defaultYongshen: '父母', description: '', subscenes: [] },
  { code: 'COOPERATION', title: '合作谋事', defaultYongshen: '应爻（对方）', description: '', subscenes: [] },
  { code: 'HEALTH', title: '健康参考', defaultYongshen: '世爻（自占）', description: '', subscenes: [] },
  { code: 'AUSPICIOUS_DATE', title: '择吉', defaultYongshen: '随所择之事而定', description: '', subscenes: [] },
  { code: 'ANNUAL', title: '流年', defaultYongshen: '世爻', description: '', subscenes: [] },
]

export const YONGSHEN_OVERRIDES = ['世爻', '应爻', '父母', '兄弟', '子孙', '妻财', '官鬼']

export function normalizeTopics(list: LiuyaoTopicInfo[] | null | undefined): TopicOption[] {
  if (!Array.isArray(list)) return FALLBACK_TOPICS
  const out = list
    .filter((t) => t && t.code && t.title)
    .sort((a, b) => a.order - b.order)
    .map((t) => ({ code: t.code.toUpperCase(), title: t.title, defaultYongshen: t.defaultYongshenText || t.defaultYongshen, description: t.description ?? '', subscenes: Array.isArray(t.subscenes) ? t.subscenes : [] }))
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

/** 是否显示出处卡片 */
export const hasSource = (c: LiuyaoConclusion) => Boolean((c.source ?? '').trim() || (c.quote ?? '').trim() || c.book || c.page)

/* ---------- 细化问事 ---------- */
export const DOMINANT_VALUES: LiuyaoDominantValue[] = ['年', '月', '日', '时']
export const DOMINANT_HINT: Record<LiuyaoDominantValue, string> = {
  年: '宜持续一年以上之事', 月: '宜一年内或一月内之事', 日: '宜短期或只问一次结果之事', 时: '宜一日内之事',
}
export const HORIZONS: LiuyaoHorizon[] = ['一日内', '数日', '一日至一月', '一月至一年', '一年以上', '近期', '远期']

export interface AskDetail { subscene: string; dominantValue: LiuyaoDominantValue | ''; isMajorMatter: boolean; horizon: LiuyaoHorizon | '' }
export const emptyAskDetail = (): AskDetail => ({ subscene: '', dominantValue: '', isMajorMatter: false, horizon: '' })

/** 只带出已填写的细化字段 */
export function askDetailParams(d: AskDetail): Pick<LiuyaoRequest, 'subscene' | 'dominantValue' | 'isMajorMatter' | 'horizon'> {
  const out: Pick<LiuyaoRequest, 'subscene' | 'dominantValue' | 'isMajorMatter' | 'horizon'> = {}
  if (d.subscene) out.subscene = d.subscene
  if (d.dominantValue) out.dominantValue = d.dominantValue
  if (d.isMajorMatter) out.isMajorMatter = true
  if (d.horizon) out.horizon = d.horizon
  return out
}

const SOURCE_TEXT: Record<LiuyaoSubsceneSource, string> = { REQUEST: '据所选', QUESTION: '据问题推断', TOPIC: '据专题', NONE: '' }
export function contextTags(ctx: LiuyaoAskContext | null | undefined): { label: string; value: string }[] {
  if (!ctx) return []
  const out: { label: string; value: string }[] = []
  const src = SOURCE_TEXT[ctx.subsceneSource]
  if (src && ctx.subscenes?.length) out.push({ label: '细分场景', value: ctx.subscenes.join('、') + '（' + src + '）' })
  if (ctx.dominantValue) out.push({ label: '主事四值', value: ctx.dominantValue })
  if (ctx.isMajorMatter != null) out.push({ label: '重大事项', value: ctx.isMajorMatter ? '是' : '否' })
  if (ctx.horizon) out.push({ label: '时间跨度', value: ctx.horizon })
  return out
}

/* ---------- 第三批条目 ---------- */
export const DEFAULT_OCR_NOTICE = '据扫描本识别，个别字或有讹误'
export const hasPagedSource = (c: LiuyaoConclusion) => Boolean(c.book || c.page)
const LIUYAO_BOOK = '六爻古籍文献'
export const bookName = (c: LiuyaoConclusion) => normalizeBookTitle(c.book || c.source, LIUYAO_BOOK).name
export const bookTitle = (c: LiuyaoConclusion) => formatBookTitle(c.book || c.source, LIUYAO_BOOK)

/** 「12」→ 第 12 页；「12-13」→ 第 12–13 页；「L5-18」→ 第 5–18 行 */
export function formatPage(page: string | number | null | undefined, pageType?: string | null): string {
  const raw = page == null ? '' : String(page).trim()
  if (!raw) return ''
  const unit = pageType === 'LINE' || (pageType !== 'PDF' && /^L/i.test(raw)) ? '行' : '页'
  const m = /^L?(\d+)(?:\s*[-–—~至]\s*L?(\d+))?$/i.exec(raw)
  if (!m) return raw
  const span = m[2] && m[2] !== m[1] ? m[1] + '–' + m[2] : m[1]
  return '第 ' + span + ' ' + unit
}

export function pagedSourceText(c: LiuyaoConclusion): string {
  return [bookTitle(c), c.chapter?.trim() ?? '', formatPage(c.page, c.pageType)].filter(Boolean).join(' · ')
}

/** 第三批中的古籍两组由 ruleId 判定，不依赖书名 */
export const isClassicRule = (c: LiuyaoConclusion) => /^LY-B3D[12]-/.test(c.ruleId ?? '')
/** 古籍专属印章只在已判定为古籍条目后选用 */
const CLASSIC_SEALS: Record<string, [string, string]> = {
  增删卜易: ['增删', ''], 卜筮正宗: ['正宗', 'ink'], 卜筮全书: ['卜筮', ''], 火珠林: ['火珠', ''],
  易冒: ['易冒', 'jade'], 易隐: ['易隐', 'ink'], 易林补遗: ['易林', 'jade'], 黄金策: ['金策', 'jade'],
}
export function sealOf(c: LiuyaoConclusion): { text: string; tone: string } {
  if (!isClassicRule(c)) return { text: '研习', tone: 'anon' }
  const hit = CLASSIC_SEALS[bookName(c)]
  return hit ? { text: hit[0], tone: hit[1] } : { text: '六爻', tone: 'gold' }
}
/** 现代著作条目：不展示原文 */
export const isModernRule = (c: LiuyaoConclusion) => !isClassicRule(c) && isModernSource(c.book, c.source)
/** 古籍条目保留「古文原典」，其余整理类条目正文为要义 */
export const textLabel = (c: LiuyaoConclusion) => ((hasPagedSource(c) && !isClassicRule(c)) || isModernRule(c) ? '条文要义' : '古文原典')
/** 速查面板出处行 */
export function sourceLine(source: string): string {
  if (!isModernSource(source)) return source
  const rest = source.replace(formatBookTitle(MODERN_BOOK), '').replace(MODERN_BOOK, '').replace(/^[\s·]+/, '')
  return MODERN_BOOK + HIDDEN_QUOTE_NOTE + (rest ? ' · ' + rest : '')
}

/** 体系名与起卦工作台的选项统一 */
export const ZHU_SCHOOL_LABEL = '某知名大师体系'
export const schoolText = (school: string | null | undefined, label: string | null | undefined) => (school === 'ZHU_CHENBIN' ? ZHU_SCHOOL_LABEL : label ?? '')

export const RELATIONS: Record<string, { badge: string; desc: string }> = {
  variant: { badge: '互参', desc: '与已有条文同源或相近，另有补充、收窄或调整' },
  alternative: { badge: '另说', desc: '与已有条文说法不同，并列以供对照' },
}

export interface TitleRef { key: string; title: string }
/** 标题与编号一一对应，以编号为 key；只略过缺标题的项，不按文字去重 */
export function titleRefs(titles: string[] | undefined, ids: string[] | undefined): TitleRef[] {
  if (!Array.isArray(titles)) return []
  const out: TitleRef[] = []
  titles.forEach((t, i) => {
    const title = typeof t === 'string' ? t.trim() : ''
    if (title) out.push({ key: (ids?.[i] ?? '') + '#' + i, title })
  })
  return out
}

export const boardSideOf = (c: LiuyaoConclusion): LiuyaoBoardSide => (c.boardSide === 'CHANGED' ? 'CHANGED' : 'MAIN')
export const sideText = (side: LiuyaoBoardSide) => (side === 'CHANGED' ? '变卦' : '本卦')

export function nowLocalInput(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}

/* ---------- 速查面板 ---------- */
export interface RefItem { title: string; meta: string[]; text: string; plainText: string; source: string; quote: string; group?: string; label?: string; category?: string; id?: string; links?: TitleRef[] }
export interface RefGroup { key: string; label: string; items: RefItem[]; searchable?: boolean; grouped?: boolean; categorized?: boolean; paged?: boolean }

const str = (v: unknown) => (v == null ? '' : String(v))
const arr = (v: unknown) => (Array.isArray(v) ? v.map(str).filter(Boolean) : [])
const rows = (v: unknown): Record<string, unknown>[] => (Array.isArray(v) ? (v.filter((x) => x && typeof x === 'object') as Record<string, unknown>[]) : [])
const obj = (v: unknown): Record<string, unknown> => (v && typeof v === 'object' && !Array.isArray(v) ? (v as Record<string, unknown>) : {})
const srcOf = (x: Record<string, unknown>) => formatSourceText(str(x.source))

const SECTION_LABEL: Record<string, string> = {
  wangshuai: '用神与旺衰', dongbian: '动变分析', topicReadings: '专题断语', yingqi: '应期参考', advanced: '高层要诀', xiangInsights: '类象取象',
}
export const sectionLabel = (s: string | null | undefined) => (s ? SECTION_LABEL[s] ?? s : '')

/** methodNotes.category 多为规则库的拼音代码，译为中文；近义者合并 */
const CATEGORY_LABEL: Record<string, string> = {
  advanced: '进阶要诀', andong: '月破日破与暗动', yuepo_ripo_andong: '月破日破与暗动', career: '专题断法', topic: '专题断法', chengbai: '专题断法',
  core_methodology: '断卦步骤与通则', general: '断卦步骤与通则', dongbian: '动变生克', dongbian_shengke: '动变生克', duoduan: '一卦多断',
  feifu: '飞神伏神', ganzhi_wuxing: '五行干支类象', guagong_pingheng: '卦宫平衡法', guashen: '卦身', guashen_gua: '卦体卦象', guaxiang: '卦体卦象',
  jinggua_dufa: '静卦断法', jintuishen: '进退神', liuhe: '六合六冲', liuhe_liuchong: '六合六冲', liuqin_xiang: '六亲类象', liushen: '六神',
  quxiang_fangfa: '取象方法', quyong: '用神选取', yongshen: '用神选取', riyue: '月建日辰', yuejian: '月建日辰', yuejian_richen: '月建日辰',
  rumu_chumu: '入墓出墓', sanhe: '三合局', shengke_cengci: '旺衰与生克', wangshuai: '旺衰与生克', shengwang: '生旺墓绝', shikong_dingwei: '时空方位',
  shiying: '世应与世用', shiyong_guanxi: '世应与世用', sizhi_duangua: '太岁与四值', sizhi_nian_shi: '太岁与四值', taishui: '太岁与四值',
  tedian: '专题断法', xifen_zhishi: '细分场景', xinghai: '三刑', xunkong: '旬空', yaowei: '爻位', yili_xiang: '易理状态取象',
  yinan_bianxi: '疑难辨析', yingqi: '应期推算', zhaiju_xiang: '家宅取象', zhanguifa: '占问规范', zhuanggua_qiyi: '装卦起例', zhuanti_xiang: '专题取象',
  伏神飞伏: '飞神伏神', 世应关系: '世应与世用', 四值: '太岁与四值', 总纲: '断卦步骤与通则',
}
function categoryLabel(cat: string | null | undefined): string {
  if (!cat) return '其他'
  return CATEGORY_LABEL[cat] ?? (/^[a-z_]+$/i.test(cat) ? '其他' : cat)
}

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
  for (const r of rows(n.rules)) out.push({ id: str(r.ruleId ?? r.id) || undefined, title: str(r.title), meta: [], text: str(r.summary), plainText: str(r.plainText), source: srcOf(r), quote: str(r.sourceQuote), group: '取数规则' })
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
  for (const r of rows(g.rules)) out.push({ id: str(r.ruleId ?? r.id) || undefined, title: str(r.title), meta: [], text: str(r.summary), plainText: str(r.plainText), source: srcOf(r), quote: str(r.sourceQuote), group: '卦身条文' })
  return out
}

function hexagramItems(list: LiuyaoHexagramInfo[]): RefItem[] {
  return list.map((h) => ({
    title: `${h.fullName}（${h.id}）`,
    meta: [`卦键 ${h.key}`, `${h.upper}上${h.lower}下`, `${h.palace}宫${h.palaceElement}`, h.palaceRole, `世${lineName(h.shiYao)}`, `应${lineName(h.yingYao)}`, h.isLiuChong ? '六冲' : '', h.isLiuHe ? '六合' : '', h.youhun ? '游魂' : '', h.guihun ? '归魂' : ''].filter(Boolean),
    text: '', plainText: '', source: '', quote: '', group: h.palace + '宫',
  }))
}

export function referenceGroups(ref: LiuyaoReference | null | undefined, known?: Map<string, string>): RefGroup[] {
  if (!ref) return []
  const notes = (Array.isArray(ref.methodNotes) ? ref.methodNotes : []).filter((c) => c.title || c.text || c.plainText)
  const titles = new Map([...notes.map((c): [string, string] => [c.ruleId, c.title]), ...(known ?? [])])
  return [
    { key: 'liushen', label: '六神临六亲', items: rows(ref.liushenLiuqin).map((x) => ({ title: `${str(x.liushen)}临${str(x.liuqin)}`, meta: arr(x.keywords), text: str(x.text), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'yaowei', label: '爻位取象', items: rows(ref.yaowei).map((x) => ({ title: str(x.name) || lineName(Number(x.position)), meta: [str(x.trigramLevel), str(x.yinYangPosition), ...arr(x.keywords)].filter(Boolean), text: str(x.text), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'dizhi', label: '地支类象', items: rows(ref.dizhi).map((x) => ({ title: `${str(x.branch)}${str(x.wuxing)}`, meta: [str(x.direction), str(x.season), str(x.zodiac) ? '生肖' + str(x.zodiac) : '', str(x.colors)].filter(Boolean), text: str(x.text), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'wuxing', label: '五行行业', items: rows(ref.wuxingIndustries).map((x) => ({ title: `${str(x.wuxing)}行`, meta: arr(x.industries), text: str(x.coreNature), plainText: str(x.plainText), source: srcOf(x), quote: str(x.sourceQuote) })) },
    { key: 'numbers', label: '取数参考', items: numbersItems(obj(ref.numbers)), grouped: true },
    { key: 'guashen', label: '卦身', items: guashenItems(obj(ref.guashen)), grouped: true },
    { key: 'hexagrams', label: '六十四卦', items: hexagramItems(Array.isArray(ref.hexagrams) ? ref.hexagrams : []), grouped: true, searchable: true },
    {
      key: 'methodNotes', label: '方法参考', searchable: true, grouped: true, categorized: true, paged: true,
      items: notes.map((c) => ({
        id: c.ruleId, title: c.title, category: categoryLabel(c.category),
        meta: [sectionLabel(c.section), categoryLabel(c.category), c.lineage || schoolText(c.school, c.schoolLabel)].filter(Boolean),
        label: textLabel(c) === '条文要义' ? '要义' : '古文', text: c.text, plainText: c.plainText ?? '', source: hasPagedSource(c) ? pagedSourceText(c) : formatSourceText(c.source), quote: c.quote ?? '', group: sectionLabel(c.section) || '其他',
      })),
    },
    {
      key: 'conflicts', label: '诸家分歧',
      items: (Array.isArray(ref.conflicts) ? ref.conflicts : []).filter((x) => x.point || x.note).map((x, idx) => ({
        id: 'conflict#' + idx, title: x.point, meta: x.ruleIds?.length ? ['关联条文 ' + x.ruleIds.length + ' 条'] : [], text: '', plainText: x.note ?? '', source: '', quote: '',
        links: titleRefs(x.ruleTitles?.length ? x.ruleTitles : (x.ruleIds ?? []).map((id) => titles.get(id) ?? ''), x.ruleIds),
      })),
    },
  ]
}
