import type * as T from '../types'
import { BRANCHES, JIAZI, STEMS } from '@/utils/bazi'
import { computePillars } from './calendar'
import tables from './liuyao/tables.json'
import ruleData from './liuyao/rules.json'
import refWrap from './liuyao/backend-reference.json'
import topicsWrap from './liuyao/backend-topics.json'
import versionWrap from './liuyao/backend-version.json'
import b3Sample from './liuyao/b3-sample.json'

/**
 * 六爻纳甲开发环境 Mock。响应字段对齐 backend dto/Liuyao.java。
 * 时间、数字起卦沿用梅花易数口径；手动排卦不传动爻时为静卦。
 * 仅在 import.meta.env.DEV 且 Mock 模式下加载，生产构建会被整体移除。
 */

export class LiuyaoMockError extends Error {
  constructor(public code: number, message: string) { super(message) }
}
const bad = (msg: string): never => { throw new LiuyaoMockError(40001, msg) }

interface HexRow {
  id: string; name: string; shortName: string; upperTrigram: string; lowerTrigram: string; lines: number[]
  palace: string; palaceElement: string; palaceRole: string; shiPosition: number; yingPosition: number
  isYouhun: boolean; isGuihun: boolean; isLiuChong: boolean; isLiuHe: boolean
}
const HEXAGRAMS = tables.hexagrams as HexRow[]
const FUSHEN = tables.fushen as unknown as Record<string, [number, string, string, string][]>
const SPIRITS = tables.spirits as Record<string, string[]>
const GUASHEN = tables.guashen as Record<string, { 阳世: string; 阴世: string }>
const STAGES = tables.stages as Record<string, Record<string, string>>

interface Rule { id: string; title: string | null; level: string | null; text: string | null; plainText: string | null; sourceFile: string | null; sourceQuote: string | null; category?: string; topic?: string; ruleType?: string }
const RULES = ruleData as unknown as Record<'core' | 'coreB2' | 'topics' | 'topicsB2' | 'yingqi' | 'advanced' | 'xiangB2', Rule[]>

const unwrap = <V>(w: unknown): V => ((w as { data?: V }).data ?? w) as V
const LIVE_REF = unwrap<T.LiuyaoReference>(refWrap)
const LIVE_TOPICS = unwrap<T.LiuyaoTopicInfo[]>(topicsWrap)
const LIVE_VERSION = unwrap<T.LiuyaoVersion>(versionWrap)
const HEX_INFO = new Map(LIVE_REF.hexagrams.map((h) => [h.id, h]))
const TRIGRAMS = new Map(LIVE_REF.trigrams.map((t) => [t.name, t]))

const DISCLAIMER = '以上内容为「知微札记」依据六爻纳甲古籍文献整理的传统历法与古籍研习笔记，仅供文化研究与学习参考，不构成对现实事项的预测或建议。'

const TRIGRAM_LINES: Record<string, number[]> = { 乾: [1, 1, 1], 兑: [1, 1, 0], 离: [1, 0, 1], 震: [1, 0, 0], 巽: [0, 1, 1], 坎: [0, 1, 0], 艮: [0, 0, 1], 坤: [0, 0, 0] }
const NAJIA: Record<string, { inner: string[]; outer: string[] }> = {
  乾: { inner: ['甲子', '甲寅', '甲辰'], outer: ['壬午', '壬申', '壬戌'] },
  兑: { inner: ['丁巳', '丁卯', '丁丑'], outer: ['丁亥', '丁酉', '丁未'] },
  离: { inner: ['己卯', '己丑', '己亥'], outer: ['己酉', '己未', '己巳'] },
  震: { inner: ['庚子', '庚寅', '庚辰'], outer: ['庚午', '庚申', '庚戌'] },
  巽: { inner: ['辛丑', '辛亥', '辛酉'], outer: ['辛未', '辛巳', '辛卯'] },
  坎: { inner: ['戊寅', '戊辰', '戊午'], outer: ['戊申', '戊戌', '戊子'] },
  艮: { inner: ['丙辰', '丙午', '丙申'], outer: ['丙戌', '丙子', '丙寅'] },
  坤: { inner: ['乙未', '乙巳', '乙卯'], outer: ['癸丑', '癸亥', '癸酉'] },
}
const BRANCH_ELEMENT: Record<string, string> = { 子: '水', 丑: '土', 寅: '木', 卯: '木', 辰: '土', 巳: '火', 午: '火', 未: '土', 申: '金', 酉: '金', 戌: '土', 亥: '水' }
const GENERATES: Record<string, string> = { 木: '火', 火: '土', 土: '金', 金: '水', 水: '木' }
const CONTROLS: Record<string, string> = { 木: '土', 火: '金', 土: '水', 金: '木', 水: '火' }
const CHONG: Record<string, string> = { 子: '午', 丑: '未', 寅: '申', 卯: '酉', 辰: '戌', 巳: '亥', 午: '子', 未: '丑', 申: '寅', 酉: '卯', 戌: '辰', 亥: '巳' }
const HE: Record<string, string> = { 子: '丑', 丑: '子', 寅: '亥', 亥: '寅', 卯: '戌', 戌: '卯', 辰: '酉', 酉: '辰', 巳: '申', 申: '巳', 午: '未', 未: '午' }
const LIUQIN = ['父母', '兄弟', '子孙', '妻财', '官鬼']
const POS = ['初爻', '二爻', '三爻', '四爻', '五爻', '六爻']
const METHOD_NAME: Record<string, string> = { COIN: '摇钱起卦', AUTO: '自动摇卦', TIME: '时间起卦', NUMBER: '数字起卦', MANUAL: '手动排卦' }
/** 先天八卦数：1 乾 2 兑 3 离 4 震 5 巽 6 坎 7 艮 8 坤 */
const XIANTIAN = ['坤', '乾', '兑', '离', '震', '巽', '坎', '艮']
const NUM_OF: Record<string, number> = { 乾: 1, 兑: 2, 离: 3, 震: 4, 巽: 5, 坎: 6, 艮: 7, 坤: 8 }

function relative(palaceEl: string, el: string): string {
  if (palaceEl === el) return '兄弟'
  if (GENERATES[el] === palaceEl) return '父母'
  if (GENERATES[palaceEl] === el) return '子孙'
  if (CONTROLS[el] === palaceEl) return '官鬼'
  return '妻财'
}
function monthState(monthEl: string, el: string): string {
  if (monthEl === el) return '旺'
  if (GENERATES[monthEl] === el) return '相'
  if (GENERATES[el] === monthEl) return '休'
  if (CONTROLS[el] === monthEl) return '囚'
  return '死'
}
function dayRelation(dayEl: string, el: string): string {
  if (dayEl === el) return '比和'
  if (GENERATES[dayEl] === el) return '受生'
  if (GENERATES[el] === dayEl) return '泄气'
  if (CONTROLS[dayEl] === el) return '受克'
  return '耗'
}
function changsheng(el: string, branch: string): string {
  const row = STAGES[el]
  if (!row) return ''
  return Object.entries(row).find(([, b]) => b === branch)?.[0] ?? ''
}
const mod = (a: number, n: number) => ((a % n) + n) % n
const trigramByNumber = (n: number) => XIANTIAN[mod(n, 8)]
function hexOf(lines: number[]): HexRow {
  const key = lines.join('')
  return HEXAGRAMS.find((h) => h.lines.join('') === key) ?? bad('无法识别的卦画')
}
function najiaOf(h: HexRow): { stem: string; branch: string }[] {
  const lo = NAJIA[h.lowerTrigram]
  const up = NAJIA[h.upperTrigram]
  return [...lo.inner, ...up.outer].map((gz) => ({ stem: gz[0], branch: gz[1] }))
}
function keyOf(h: HexRow): string {
  return HEX_INFO.get(h.id)?.key ?? (NUM_OF[h.upperTrigram] + '-' + NUM_OF[h.lowerTrigram])
}

const pad = (n: number) => String(n).padStart(2, '0')
function parseDatetime(v: unknown): { solarDate: string; clock: string } {
  const now = new Date()
  if (v == null || v === '') return { solarDate: now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-' + pad(now.getDate()), clock: pad(now.getHours()) + ':' + pad(now.getMinutes()) }
  const m = /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?/.exec(String(v))
  if (!m) return bad('起卦时间格式应为 YYYY-MM-DDTHH:mm')
  return { solarDate: m[1] + '-' + m[2] + '-' + m[3], clock: (m[4] ?? '12') + ':' + (m[5] ?? '00') }
}
function nextDay(solarDate: string): string {
  const [y, m, d] = solarDate.split('-').map(Number)
  const dt = new Date(Date.UTC(y, m - 1, d + 1))
  return dt.getUTCFullYear() + '-' + pad(dt.getUTCMonth() + 1) + '-' + pad(dt.getUTCDate())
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
  return { year, month: LUNAR_NAMES.indexOf(base) + 1, day: Number(parts.find((p) => p.type === 'day')?.value), leap, yearGz: JIAZI[idx] ?? '甲子' }
}

function intParam(v: unknown, label: string): number | null {
  if (v == null || v === '') return null
  const n = Number(v)
  if (!Number.isInteger(n) || n < 1 || n > 999999999) return bad(label + '应为 1–999999999 的正整数')
  return n
}

function lookupManual(raw: string): HexRow {
  const k = raw.trim()
  if (!k) return bad('请选择本卦')
  const key = k.length > 1 && k.endsWith('卦') ? k.slice(0, -1) : k
  const up = key.toUpperCase()
  const byInfo = LIVE_REF.hexagrams.find((h) => h.key === key || h.id === up || h.name === key || h.fullName === key || h.binary === key)
  const row = byInfo ? HEXAGRAMS.find((h) => h.id === byInfo.id) : HEXAGRAMS.find((h) => h.id === up || h.name === key || h.shortName === key || h.lines.join('') === key)
  return row ?? bad('无法识别的卦')
}

interface Cast { values: number[]; notes: string[] }

function byNumbers(u: number, l: number, mv: number): number[] {
  const upper = TRIGRAM_LINES[trigramByNumber(u)]
  const lower = TRIGRAM_LINES[trigramByNumber(l)]
  const moving = mod(mv, 6) || 6
  const lines = [...lower, ...upper]
  return lines.map((bit, i) => (i + 1 === moving ? (bit === 1 ? 9 : 6) : bit === 1 ? 7 : 8))
}

function castValues(req: T.LiuyaoRequest, lunar: ReturnType<typeof lunarOf>, hourBranch: string): Cast {
  const method = String(req.method ?? '').toUpperCase()
  const yearNum = BRANCHES.indexOf(lunar.yearGz[1]) + 1
  const hourNum = BRANCHES.indexOf(hourBranch) + 1
  const notes: string[] = []
  if (method === 'COIN') {
    const coins = req.coins
    if (!Array.isArray(coins) || coins.length !== 6) return bad('摇钱结果须为 6 爻')
    const values = coins.map((c) => Number(c))
    if (values.some((v) => ![6, 7, 8, 9].includes(v))) return bad('每爻应为 6、7、8、9')
    return { values, notes }
  }
  if (method === 'AUTO') {
    const values = Array.from({ length: 6 }, () => 6 + [0, 1, 2].filter(() => Math.random() < 0.5).length)
    return { values, notes }
  }
  if (method === 'TIME') {
    const s = yearNum + lunar.month + lunar.day
    notes.push('时间起卦沿用梅花易数法：年支数 ' + yearNum + ' + 月数 ' + lunar.month + ' + 日数 ' + lunar.day + ' = ' + s + '，除八取上卦；加时支数 ' + hourNum + ' = ' + (s + hourNum) + '，除八取下卦、除六取动爻。')
    return { values: byNumbers(s, s + hourNum, s + hourNum), notes }
  }
  if (method === 'NUMBER') {
    const n1 = intParam(req.num1, '第一个数')
    const n2 = intParam(req.num2, '第二个数')
    const n3 = intParam(req.num3, '第三个数')
    if (n1 == null) return bad('请至少填写一个数字')
    const pre = '数字起卦沿用梅花易数口径：'
    if (n3 != null) {
      if (n2 == null) return bad('填写第三个数时需同时填写第二个数')
      notes.push(pre + '三数分别除八取上卦、除八取下卦、除六取动爻。')
      return { values: byNumbers(n1, n2, n3), notes }
    }
    if (n2 != null) {
      notes.push(pre + '两数分别除八取上、下卦，两数加时支数 ' + hourNum + ' 除六取动爻。')
      return { values: byNumbers(n1, n2, n1 + n2 + hourNum), notes }
    }
    notes.push(pre + '所报之数除八取上卦，时支数 ' + hourNum + ' 除八取下卦，两数之和除六取动爻。')
    return { values: byNumbers(n1, hourNum, n1 + hourNum), notes }
  }
  if (method === 'MANUAL') {
    const h = lookupManual(String(req.hexagramKey ?? ''))
    const mv = new Set<number>()
    if (req.movingLines != null) {
      for (const p of req.movingLines) {
        const n = Number(p)
        if (!Number.isInteger(n) || n < 1 || n > 6) return bad('动爻应为 1–6')
        if (mv.has(n)) return bad('动爻不能重复')
        mv.add(n)
      }
    }
    return { values: h.lines.map((l, i) => (mv.has(i + 1) ? (l === 1 ? 9 : 6) : l === 1 ? 7 : 8)), notes }
  }
  return bad('起卦方式应为 COIN、AUTO、TIME、NUMBER 或 MANUAL')
}

function xunkongOf(day: string): string[] {
  const si = STEMS.indexOf(day[0])
  const bi = BRANCHES.indexOf(day[1])
  const offset = mod(bi - si, 12)
  return [BRANCHES[mod(offset + 10, 12)], BRANCHES[mod(offset + 11, 12)]]
}

function trigramView(name: string): T.LiuyaoTrigram {
  const t = TRIGRAMS.get(name)
  if (t) return t
  return { number: NUM_OF[name] ?? 0, name, symbol: '', binary: (TRIGRAM_LINES[name] ?? []).join(''), element: '', nature: '' }
}

interface Built { gua: T.LiuyaoHexagram; row: HexRow }

function build(values: number[], day: string, monthBranch: string, kong: string[]): { ben: Built; bian: T.LiuyaoHexagram | null; moving: number[] } {
  const benLines = values.map((v) => (v === 7 || v === 9 ? 1 : 0))
  const moving = values.map((v, i) => (v === 6 || v === 9 ? i + 1 : 0)).filter(Boolean)
  const row = hexOf(benLines)
  const nj = najiaOf(row)
  const spirits = SPIRITS[day[0]] ?? SPIRITS['甲']
  const dayBranch = day[1]
  const dayEl = BRANCH_ELEMENT[dayBranch]
  const monthEl = BRANCH_ELEMENT[monthBranch]
  const fu = FUSHEN[row.id] ?? []
  const palaceHead = HEXAGRAMS.find((h) => h.palace === row.palace && h.palaceRole === '本宫')!
  const headNj = najiaOf(palaceHead)
  const bianLines = benLines.map((l, i) => (moving.includes(i + 1) ? 1 - l : l))
  const bianRow = moving.length ? hexOf(bianLines) : null
  const bianNj = bianRow ? najiaOf(bianRow) : null

  const yaos: T.LiuyaoYao[] = benLines.map((l, i) => {
    const pos = i + 1
    const branch = nj[i].branch
    const el = BRANCH_ELEMENT[branch]
    const isMoving = moving.includes(pos)
    const ms = monthState(monthEl, el)
    const dayChong = CHONG[dayBranch] === branch
    const f = fu.find((x) => x[0] === pos)
    let fushen: T.LiuyaoFushen | null = null
    if (f) {
      const fel = BRANCH_ELEMENT[f[2]]
      const hj = headNj.find((x) => x.branch === f[2])
      fushen = {
        position: pos, najiaStem: hj?.stem ?? '', branch: f[2], element: fel, liuqin: f[1],
        feishenBranch: branch, feishenElement: el, feishenLiuqin: relative(row.palaceElement, el),
        relation: f[3], tendency: '', isKong: kong.includes(f[2]), isYuePo: CHONG[monthBranch] === f[2],
        monthState: monthState(monthEl, fel), changsheng: changsheng(fel, dayBranch),
      }
    }
    let changeTo: T.LiuyaoChangeTo | null = null
    if (isMoving && bianNj) {
      const cb = bianNj[i].branch
      const ce = BRANCH_ELEMENT[cb]
      changeTo = {
        position: pos, yinYang: bianLines[i] === 1 ? '阳' : '阴', yinYangValue: bianLines[i],
        najiaStem: bianNj[i].stem, branch: cb, element: ce, liuqin: relative(row.palaceElement, ce),
        isKong: kong.includes(cb), isYuePo: CHONG[monthBranch] === cb, monthState: monthState(monthEl, ce),
        changsheng: changsheng(ce, dayBranch), relations: [],
      }
    }
    return {
      position: pos, name: POS[i], yinYang: l === 1 ? '阳' : '阴', yinYangValue: l, value: values[i],
      isMoving, changeTo, najiaStem: nj[i].stem, branch, element: el,
      liuqin: relative(row.palaceElement, el), liushen: spirits[i],
      isShi: row.shiPosition === pos, isYing: row.yingPosition === pos,
      isKong: kong.includes(branch), isYuePo: CHONG[monthBranch] === branch,
      isRiPo: !isMoving && dayChong && ['休', '囚', '死'].includes(ms),
      isAnDong: !isMoving && dayChong && ['旺', '相'].includes(ms),
      changsheng: changsheng(el, dayBranch), fushen,
      monthState: ms, dayRelation: dayRelation(dayEl, el),
      isLinMonth: branch === monthBranch, isLinDay: branch === dayBranch,
      isDayHe: HE[dayBranch] === branch, isDayChong: dayChong, changedFrom: false,
    }
  })

  const guaOf = (h: HexRow, ys: T.LiuyaoYao[], lines: number[]): T.LiuyaoHexagram => {
    const info = HEX_INFO.get(h.id)
    return {
      key: keyOf(h), id: h.id, name: info?.name ?? h.shortName, fullName: info?.fullName ?? h.name,
      binary: info?.binary ?? lines.join(''), lines,
      upperTrigram: trigramView(h.upperTrigram), lowerTrigram: trigramView(h.lowerTrigram),
      palace: h.palace, palaceName: h.palace + '宫', palaceElement: h.palaceElement, palaceRole: h.palaceRole,
      liuqinBasis: h.palace + '宫' + h.palaceElement,
      shiYao: h.shiPosition, yingYao: h.yingPosition,
      isLiuChong: h.isLiuChong, isLiuHe: h.isLiuHe,
      youhun: h.isYouhun, guihun: h.isGuihun, isYouhun: h.isYouhun, isGuihun: h.isGuihun,
      yaos: ys,
    }
  }
  const ben: Built = { gua: guaOf(row, yaos, benLines), row }
  let bian: T.LiuyaoHexagram | null = null
  if (bianRow && bianNj) {
    const bys: T.LiuyaoYao[] = bianLines.map((l, i) => {
      const branch = bianNj[i].branch
      const el = BRANCH_ELEMENT[branch]
      const ms = monthState(monthEl, el)
      return {
        position: i + 1, name: POS[i], yinYang: l === 1 ? '阳' : '阴', yinYangValue: l, value: null,
        isMoving: false, changeTo: null, najiaStem: bianNj[i].stem, branch, element: el,
        liuqin: relative(row.palaceElement, el), liushen: spirits[i],
        isShi: bianRow.shiPosition === i + 1, isYing: bianRow.yingPosition === i + 1,
        isKong: kong.includes(branch), isYuePo: CHONG[monthBranch] === branch, isRiPo: false, isAnDong: false,
        changsheng: changsheng(el, dayBranch), fushen: null,
        monthState: ms, dayRelation: dayRelation(dayEl, el),
        isLinMonth: branch === monthBranch, isLinDay: branch === dayBranch,
        isDayHe: HE[dayBranch] === branch, isDayChong: CHONG[dayBranch] === branch,
        changedFrom: moving.includes(i + 1),
      }
    })
    bian = guaOf(bianRow, bys, bianLines)
  }
  return { ben, bian, moving }
}

function genderOf(v: unknown): 'MALE' | 'FEMALE' | null {
  if (v == null || v === '') return null
  const s = String(v).trim().toUpperCase()
  if (s === 'MALE' || s === 'M' || s === '男') return 'MALE'
  if (s === 'FEMALE' || s === 'F' || s === '女') return 'FEMALE'
  return bad('性别应为 MALE 或 FEMALE')
}

function shenRole(role: string, liuqin: string, ben: Built): T.LiuyaoShenRole {
  const hits = ben.gua.yaos.filter((y) => y.liuqin === liuqin)
  const hidden = hits.length === 0
  const fu = hidden ? ben.gua.yaos.filter((y) => y.fushen?.liuqin === liuqin) : []
  const positions = hidden ? fu.map((y) => y.position) : hits.map((y) => y.position)
  const el = hits[0]?.element ?? fu[0]?.fushen?.element ?? ''
  return { role, liuqin, element: el, positions, present: hits.length > 0, hidden: hidden && fu.length > 0, wangshuai: hits[0]?.monthState ?? fu[0]?.fushen?.monthState ?? '' }
}

function resolveYongshen(topic: T.LiuyaoTopicInfo, override: string | null | undefined, gender: 'MALE' | 'FEMALE' | null, ben: Built, notes: string[]): T.LiuyaoYongshen {
  const yaos = ben.gua.yaos
  const shi = ben.row.shiPosition
  const ying = ben.row.yingPosition
  const ov = (override ?? '').trim()
  let target = ov || topic.defaultYongshen
  if (!ov && topic.code === 'MARRIAGE') {
    if (gender === 'MALE') target = '妻财'
    else if (gender === 'FEMALE') target = '官鬼'
    else {
      target = '应爻'
      notes.push('未指明求测性别，按「关系未明时兼看世应」暂以应爻为用神，可改取妻财或官鬼。')
    }
  }
  if (!ov && topic.code === 'AUSPICIOUS_DATE') {
    target = '世爻'
    notes.push('择吉用神随所择之事而定，未指定时暂以世爻为用神。')
  }
  let position = shi
  let isFushen = false
  let liuqin = ''
  if (target.includes('世') && !LIUQIN.some((x) => target === x)) {
    position = shi
    target = ov || '世爻'
  } else if (target.includes('应') && !LIUQIN.some((x) => target === x)) {
    position = ying
    target = ov || '应爻'
  } else {
    const lq = LIUQIN.find((x) => target.includes(x))
    if (lq) {
      target = lq
      const hit = yaos.find((y) => y.liuqin === lq)
      const fu = yaos.find((y) => y.fushen?.liuqin === lq)
      if (hit) position = hit.position
      else if (fu) { position = fu.position; isFushen = true }
      liuqin = lq
    } else {
      position = shi
      target = '世爻'
    }
  }
  const line = yaos[position - 1]
  const fu = isFushen ? line.fushen : null
  liuqin = liuqin || (fu?.liuqin ?? line.liuqin)
  const branch = fu?.branch ?? line.branch
  const element = fu?.element ?? line.element
  const ms = fu?.monthState ?? line.monthState
  const yuan = GENERATES_OF(element, 1)
  const ji = CONTROLS_OF(element)
  const chouEl = GENERATES[ji] ?? ''
  const qinOf = (el: string) => relative(ben.row.palaceElement, el)
  const where = isFushen ? '伏于' + POS[position - 1] + '之下' : '居' + POS[position - 1]
  const basis = (ov ? '指定以' + target + '为用神' : topic.title + '专题默认以' + target + '为用神') + (isFushen ? '；本卦不现，取本宫首卦同位伏神' : '')
  return {
    target, liuqin, defaultTarget: topic.defaultYongshen, defaultRule: topic.defaultYongshenText,
    overridden: !!ov, basis, position, source: isFushen ? 'FUSHEN' : 'BEN_GUA', isFushen,
    branch, element, liushen: line.liushen,
    candidates: isFushen ? [] : yaos.filter((y) => y.liuqin === liuqin).map((y) => y.position),
    yuanshen: shenRole('原神', qinOf(yuan), ben),
    jishen: shenRole('忌神', qinOf(ji), ben),
    choushen: shenRole('仇神', qinOf(chouEl), ben),
    wangshuai: ms, strength: ms, state: ms, monthState: ms, dayRelation: line.dayRelation, score: 0,
    summary: '用神' + liuqin + branch + element + where + '，月令' + ms + '，日辰' + line.dayRelation + '，综合为' + ms + '。',
  }
}
function GENERATES_OF(el: string, _n: number): string {
  return Object.entries(GENERATES).find(([, v]) => v === el)?.[0] ?? el
}
function CONTROLS_OF(el: string): string {
  return Object.entries(CONTROLS).find(([, v]) => v === el)?.[0] ?? el
}

const LEVEL_MAP: Record<string, T.LiuyaoLevel> = {
  GOOD: 'GOOD', auspicious: 'GOOD',
  FAIR: 'FAIR', neutral: 'FAIR', reference: 'FAIR', core: 'FAIR', advanced: 'FAIR',
  MIXED: 'MIXED', mixed: 'MIXED',
  CAUTION: 'CAUTION', caution: 'CAUTION',
}
function bookOf(file: string | null): string {
  if (!file) return '六爻古籍文献'
  const parts = file.split('/')
  const name = (parts[parts.length - 1] ?? file).replace(/\.txt$/i, '').replace(/[.\s]+$/g, '').replace(/^[《_]+|[》_]+$/g, '').trim()
  return name || '六爻古籍文献'
}
function toConclusion(r: Rule, section: string, school: string): T.LiuyaoConclusion {
  const srcLevel = r.level ?? 'FAIR'
  const level = LEVEL_MAP[srcLevel] ?? 'FAIR'
  const zhu = school === 'ZHU_CHENBIN'
  return {
    ruleId: r.id,
    title: r.title ?? '条文',
    level,
    text: r.text ?? '',
    plainText: r.plainText,
    source: '《' + bookOf(r.sourceFile) + '》',
    quote: r.sourceQuote,
    category: r.category ?? r.ruleType ?? null,
    section,
    school: zhu ? 'ZHU_CHENBIN' : 'COMMON',
    schoolLabel: zhu ? '朱辰彬' : '通行',
    sourceLevel: srcLevel,
    positions: [],
    timing: null,
    timingRule: null,
    condition: null,
  }
}
const pick = (list: Rule[], cats: string[], n: number, offset = 0) => {
  const hit = list.filter((r) => r.category && cats.includes(r.category))
  const src = hit.length ? hit : list
  return Array.from({ length: Math.min(n, src.length) }, (_, i) => src[(i + offset) % src.length])
}

export function mockLiuyaoVersion() {
  return { ...LIVE_VERSION, loadedAt: new Date().toISOString() }
}
export function mockLiuyaoTopics() {
  return LIVE_TOPICS
}
export function mockLiuyaoReference() {
  return LIVE_REF
}

const B3 = b3Sample as unknown as {
  subsceneKeywords: Record<string, string[]>
  subsceneDefaults: Record<string, string[]>
  subsceneStable: string[]
  rules: T.LiuyaoConclusion[]
}
const DOMINANT = ['年', '月', '日', '时']
const HORIZONS = ['一日内', '数日', '一日至一月', '一月至一年', '一年以上', '近期', '远期']

function askContext(req: T.LiuyaoRequest, topic: T.LiuyaoTopicInfo, question: string | null): T.LiuyaoAskContext {
  const given = req.subscene?.trim() || null
  const dom = req.dominantValue || null
  const hz = req.horizon || null
  if (given && !LIVE_TOPICS.some((t) => t.subscenes?.includes(given))) return bad('不支持的细分场景')
  if (dom && !DOMINANT.includes(dom)) return bad('主事四值应为年、月、日或时')
  if (hz && !HORIZONS.includes(hz)) return bad('不支持的时间跨度')
  const own = topic.subscenes ?? []
  const base = { dominantValue: dom, isMajorMatter: req.isMajorMatter ?? null, horizon: hz }
  if (given) return { subscenes: [given], subsceneSource: 'REQUEST', ...base }
  if (req.yongshenOverride && req.yongshenOverride !== '世爻' && own.includes('行人')) return { subscenes: ['行人'], subsceneSource: 'TOPIC', ...base }
  if (question) {
    const pairs = own.flatMap((v) => (B3.subsceneKeywords[v] ?? []).map((k) => [k, v] as const)).sort((a, b) => b[0].length - a[0].length)
    const hit: string[] = []
    let rest = question
    for (const [k, v] of pairs) {
      if (!rest.includes(k)) continue
      if (!hit.includes(v)) hit.push(v)
      rest = rest.split(k).join(' ')
    }
    if (hit.length) return { subscenes: hit, subsceneSource: 'QUESTION', ...base }
  }
  const def = (B3.subsceneDefaults[topic.topic.toLowerCase()] ?? []).filter((v) => !question || B3.subsceneStable.includes(v))
  return { subscenes: def, subsceneSource: def.length ? 'TOPIC' : 'NONE', ...base }
}

/** 第三批示例条目：覆盖页码、行号、篇章、互参、另说、分歧与变卦侧爻位 */
function attachB3(sections: T.LiuyaoSections, seed: number, yongPos: number, moving: number[]) {
  const main: Record<string, T.LiuyaoConclusion[]> = {}
  for (const c of B3.rules) {
    if (c.boardSide === 'CHANGED' && !moving.length) continue
    const item = { ...c, positions: c.boardSide === 'CHANGED' ? moving.slice(0, 2) : [yongPos] }
    const key = c.school === 'OTHER' ? 'alternatives' : c.section ?? 'advanced'
    ;(main[key] ??= []).push(item)
  }
  for (const [key, list] of Object.entries(main)) {
    const k = key as keyof T.LiuyaoSections
    const take = k === 'alternatives' ? list : [list[seed % list.length]]
    sections[k] = [...take, ...sections[k]].slice(0, 24)
  }
}

export function mockLiuyaoDivine(req: T.LiuyaoRequest): T.LiuyaoResult {
  if (!req || typeof req !== 'object') return bad('请求体不能为空')
  const method = String(req.method ?? '').toUpperCase() as T.LiuyaoMethod
  const topicRaw = String(req.topic ?? 'GENERAL').trim()
  const topic = LIVE_TOPICS.find((t) => t.code === topicRaw.toUpperCase() || t.topic === topicRaw.toLowerCase() || t.title === topicRaw)
  if (!topic) return bad('未知的研习专题')
  const school: T.LiuyaoSchool = String(req.school ?? 'STANDARD').toUpperCase() === 'ZHU_CHENBIN' ? 'ZHU_CHENBIN' : 'STANDARD'
  const question = req.question == null ? null : String(req.question).trim()
  if (question && [...question].length > 100) return bad('备忘问题不能超过 100 字')
  const gender = genderOf(req.gender)
  const context = askContext(req, topic, question || null)

  const dt = parseDatetime(req.datetime)
  const lateZi = Number(dt.clock.slice(0, 2)) === 23
  const pillarDate = lateZi ? nextDay(dt.solarDate) : dt.solarDate
  const p = computePillars(
    { solarDate: pillarDate, clock: dt.clock, lunar: { year: 0, month: 0, day: 0, leap: false } } as Parameters<typeof computePillars>[0],
    { calendarType: 'SOLAR', solarDate: pillarDate, birthTime: dt.clock, hourUnknown: false } as Parameters<typeof computePillars>[1],
    {} as Parameters<typeof computePillars>[2],
  )
  const lunar = lunarOf(pillarDate)
  const hour = p.hour ?? '甲子'
  const notes: string[] = []
  if (lateZi) notes.push('23 时后属次日子时，日辰按次日计。')
  const cast = castValues({ ...req, method }, lunar, hour[1])
  notes.push(...cast.notes)
  const kong = xunkongOf(p.day)
  const monthBranch = p.month[1]
  const { ben, bian, moving } = build(cast.values, p.day, monthBranch, kong)
  const ys = resolveYongshen(topic, req.yongshenOverride, gender, ben, notes)

  const shiYao = ben.gua.yaos[ben.row.shiPosition - 1]
  const yangShi = shiYao.yinYangValue === 1
  const gsBranch = GUASHEN[String(ben.row.shiPosition)]?.[yangShi ? '阳世' : '阴世'] ?? ''
  const gsPos = gsBranch ? ben.gua.yaos.filter((y) => y.branch === gsBranch).map((y) => y.position) : []
  const guaShen: T.LiuyaoGuaShen = {
    name: '月卦身', branch: gsBranch, element: BRANCH_ELEMENT[gsBranch] ?? '', positions: gsPos,
    status: gsPos.length === 0 ? '不上卦' : gsPos.length === 1 ? '单现' : '双现',
    present: gsPos.length > 0, basis: yangShi ? '阳世' : '阴世',
  }

  const seed = ben.gua.yaos.reduce((s, y) => s + y.position * (y.yinYangValue === 1 ? 2 : 1), 0) + moving.length
  const core = [...RULES.core, ...RULES.coreB2]
  const wsCats = ['yuejian_richen', 'xunkong', 'yuepo_ripo_andong', 'quyong', 'shiyong_guanxi', 'wangshuai']
  const dbCats = ['dongbian_shengke', 'jintuishen', 'dufa_duodong', 'jinggua_dufa', 'fanyin_fuyin', 'rumu_chumu', 'feifu', 'sanhe', 'liuhe_liuchong']
  const topicRules = [...RULES.topics, ...RULES.topicsB2].filter((r) => (r.topic ?? '').toLowerCase() === topic.topic)
  const generalTopic = RULES.topics.filter((r) => r.topic === 'general')
  const topicList = topicRules.length ? topicRules : generalTopic
  const zhu = [...RULES.coreB2, ...RULES.topicsB2].filter((r) => (r.sourceFile ?? '').includes('摇钱古卜'))
  const altPool = zhu.length ? zhu : RULES.coreB2

  const xiang: T.LiuyaoConclusion[] = []
  const matrix = LIVE_REF.liushenLiuqin as { liushen?: string; liuqin?: string; text?: string; plainText?: string; source?: string; sourceQuote?: string; sourceFile?: string }[]
  const focus = [...new Set([ys.position, ben.row.shiPosition])]
  for (const pos of focus) {
    const y = ben.gua.yaos[pos - 1]
    const m = matrix.find((x) => x.liushen === y.liushen && x.liuqin === y.liuqin)
    if (m) xiang.push(toConclusion({ id: 'LY-XIANG-' + pos, title: '第' + pos + '爻 ' + m.liushen + '临' + m.liuqin, level: 'FAIR', text: m.text ?? '', plainText: m.plainText ?? '', sourceFile: m.sourceFile ?? null, sourceQuote: m.sourceQuote ?? null }, 'xiangInsights', 'STANDARD'))
  }
  xiang.push(...pick(RULES.xiangB2, [], 2, seed).map((r) => toConclusion(r, 'xiangInsights', 'STANDARD')))

  const mainSchool = school === 'ZHU_CHENBIN' ? 'ZHU_CHENBIN' : 'STANDARD'
  const altSchool = school === 'ZHU_CHENBIN' ? 'STANDARD' : 'ZHU_CHENBIN'
  const wangshuai = pick(core, wsCats, 4, seed).map((r) => toConclusion(r, 'wangshuai', mainSchool))
  const dongbian = pick(core, moving.length ? dbCats : ['jinggua_dufa', ...dbCats], 4, seed + 1).map((r) => toConclusion(r, 'dongbian', mainSchool))
  const topicReadings = Array.from({ length: Math.min(4, topicList.length) }, (_, i) => toConclusion(topicList[(i + seed) % topicList.length], 'topicReadings', mainSchool))
  const alternatives = pick(altPool, [], 3, seed).map((r) => toConclusion(r, 'alternatives', altSchool))
  const sections: T.LiuyaoSections = {
    wangshuai: school === 'ZHU_CHENBIN' ? alternatives.map((c) => ({ ...c, section: 'wangshuai' })) : wangshuai,
    dongbian,
    topicReadings,
    yingqi: pick(RULES.yingqi, [], 3, seed).map((r) => toConclusion(r, 'yingqi', mainSchool)),
    advanced: pick(RULES.advanced, [], 3, seed).map((r) => toConclusion(r, 'advanced', mainSchool)),
    xiangInsights: xiang.slice(0, 24),
    alternatives: school === 'ZHU_CHENBIN' ? wangshuai.map((c) => ({ ...c, section: 'alternatives' })) : alternatives,
  }

  attachB3(sections, seed, ys.position, moving)

  const patterns: T.LiuyaoPatterns = {
    movingLines: moving,
    kongPositions: ben.gua.yaos.filter((y) => y.isKong).map((y) => y.position),
    yuePoPositions: ben.gua.yaos.filter((y) => y.isYuePo).map((y) => y.position),
    anDongPositions: ben.gua.yaos.filter((y) => y.isAnDong).map((y) => y.position),
    riPoPositions: ben.gua.yaos.filter((y) => y.isRiPo).map((y) => y.position),
    movingActions: [], tombs: [], sanhe: [], fanyinFuyin: [], chongheTransition: null,
  }

  return {
    ruleSetVersion: LIVE_VERSION.ruleSetVersion,
    method,
    methodName: METHOD_NAME[method] ?? method,
    topic: topic.code,
    topicTitle: topic.title,
    question: question || null,
    castTime: dt.solarDate + 'T' + dt.clock,
    school,
    schoolName: school === 'ZHU_CHENBIN' ? '朱辰彬古卜体系' : '通行口径',
    ganzhi: {
      year: p.year, month: p.month, day: p.day, hour,
      yearGanZhi: p.year, monthGanZhi: p.month, dayGanZhi: p.day, hourGanZhi: hour,
      yueJian: monthBranch, riChen: p.day, xunKong: kong,
      yearBranch: p.year[1], monthBranch, dayStem: p.day[0], dayBranch: p.day[1], hourBranch: hour[1],
      yueJianElement: BRANCH_ELEMENT[monthBranch], riChenElement: BRANCH_ELEMENT[p.day[1]],
      xun: '', xunKongText: kong.join(''), jieqi: '', lunarText: '农历' + lunar.yearGz + '年' + (lunar.leap ? '闰' : '') + lunar.month + '月' + lunar.day + '日',
    },
    coins: cast.values,
    benGua: ben.gua,
    bianGua: bian,
    guaShen,
    yongshen: ys,
    sections,
    patterns,
    castingNotes: notes,
    disclaimer: DISCLAIMER,
    context,
  }
}
