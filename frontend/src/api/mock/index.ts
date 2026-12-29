import { AxiosError, AxiosHeaders, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import type * as T from '../types'
import { JIAZI, TOPICS, defaultOptions, normalizeBirth, pillarsText } from '@/utils/bazi'
import { validatePassword } from '@/utils/password'
import { readStore, writeStore } from '@/utils/storage'
import { BIRTHPLACES, RULE_VERSION, mockChart, mockReport } from './fixtures'
import { CalendarError } from './calendar'
import { mockXlrDivine, mockXlrMeta, mockXlrStrokes } from './xiaoliuren'
import { handleNotices, mockNoticeSummary } from './announcements'
import { handleT25, mockExtras } from './t25'
import { ensureAdminSeed, handleAdmin, mockSiteConfig } from './admin'
import { SANMING_VERSION, mockSanming, mockSanmingTopics } from './sanming'
import { LiuyaoMockError, mockLiuyaoDivine, mockLiuyaoReference, mockLiuyaoTopics, mockLiuyaoVersion } from './liuyao'
import { mockCeziDivine, mockCeziMeta } from './cezi'
import { MeihuaMockError, mockMeihuaDivine, mockMeihuaTopics, mockMeihuaTrigrams, mockMeihuaVersion } from './meihua'

interface MockUser extends T.UserMe { password: string; defaultProfileId: number | null; registerDeviceId?: string | null; phoneRaw?: string | null; cancelled?: boolean; cancelReason?: string }
interface Owned<X> { owner: string; value: X }
interface MockRecord { owner: string; id: number; profileId: number | null; chart: T.Chart; report: T.Report; createdAt: string; favorite: boolean; shareToken: string | null; showBirth: boolean; birth?: T.BirthInput; options?: T.ChartOptions }
interface Db {
  seq: number
  users: MockUser[]
  guests: Record<string, { claimedBy: number | null; result: T.ClaimResult | null }>
  profiles: Owned<T.Profile>[]
  records: MockRecord[]
}

const KEY = 'foresight.mock.db'
const now = (offsetDays = 0) => new Date(Date.now() + 8 * 3600_000 + offsetDays * 86400_000).toISOString().slice(0, 19) + '+08:00'
const token = (p: string) => p + Math.random().toString(36).slice(2, 10) + Date.now().toString(36)

class Fail extends Error {
  constructor(public code: number, message: string, public data: unknown = null) { super(message) }
}
const fail = (code: number, message: string, data: unknown = null): never => { throw new Fail(code, message, data) }

function load(): Db {
  const db = readStore<Db | null>(KEY, null)
  if (db) {
    ensureAdminSeed(db as unknown as Parameters<typeof ensureAdminSeed>[0])
    return db
  }
  const fresh: Db = { seq: 100, users: [], guests: {}, profiles: [], records: [] }
  const demo: MockUser = { id: 1, username: 'demo', password: '123456', nickname: '演示用户', createdAt: now(), preferences: defaultOptions(), defaultProfile: null, defaultProfileId: null }
  fresh.users.push(demo)
  const birth = normalizeBirth({ calendarType: 'LUNAR', gender: 'MALE', lunarYear: 1998, lunarMonth: 11, lunarDay: 5, birthTime: '20:30' })
  const p = buildProfile(fresh, { name: '本人', relation: 'SELF', birth, options: defaultOptions(), remark: '演示档案' })
  p.isDefault = true
  demo.defaultProfileId = p.id
  fresh.profiles.push({ owner: 'u:1', value: p })
  ensureAdminSeed(fresh as unknown as Parameters<typeof ensureAdminSeed>[0])
  return fresh
}

function checkBirth(raw: Partial<T.BirthInput> | null | undefined): T.BirthInput {
  if (!raw) return fail(40001, '缺少出生信息')
  const b = normalizeBirth(raw)
  if (!raw.gender) fail(b.calendarType === 'PILLARS' ? 40005 : 40001, '请选择性别')
  if (b.calendarType === 'SOLAR' && !/^\d{4}-\d{2}-\d{2}$/.test(b.solarDate ?? '')) fail(40001, '参数校验失败', { errors: [{ field: 'birth.solarDate', reason: '日期格式错误' }] })
  if (b.calendarType === 'LUNAR' && !(b.lunarYear && b.lunarMonth && b.lunarDay)) fail(40002, '农历日期无效')
  if (b.calendarType === 'PILLARS') {
    const p = b.pillars
    if (!p) return fail(40003, '八字非法')
    const all = [p.year, p.month, p.day, ...(b.hourUnknown ? [] : [p.hour ?? ''])]
    if (all.some((x) => !JIAZI.includes(x))) fail(40003, '八字非法：干支组合不存在')
  }
  return b
}

function checkOptions(raw: Partial<T.ChartOptions> | undefined, fallback: T.ChartOptions): T.ChartOptions {
  const o = { ...fallback, ...(raw ?? {}) }
  if (o.trueSolarTime && !o.birthplace) fail(40004, '开启真太阳时但未提供出生地')
  return o
}

function birthText(b: T.BirthInput, chart: T.Chart): string {
  if (b.calendarType === 'PILLARS') return '直接输入八字' + (b.birthYear ? `（${b.birthYear}年生）` : '')
  if (b.calendarType === 'LUNAR') return '农历' + (chart.calendar.lunarText ?? '')
  return `公历 ${b.solarDate} ${b.hourUnknown ? '时辰不详' : b.birthTime}`
}

function buildProfile(db: Db, payload: T.ProfilePayload, prev?: T.Profile): T.Profile {
  if (!payload.name?.trim()) fail(40001, '参数校验失败', { errors: [{ field: 'name', reason: '请填写档案名称' }] })
  const birth = checkBirth(payload.birth)
  const options = checkOptions(payload.options, defaultOptions())
  const chart = mockChart(birth, options)
  return {
    id: prev?.id ?? ++db.seq,
    name: payload.name.trim(),
    relation: payload.relation ?? 'OTHER',
    gender: birth.gender,
    birth,
    options,
    pillarsText: pillarsText(chart),
    birthText: birthText(birth, chart),
    isDefault: prev?.isDefault ?? false,
    remark: payload.remark || null,
    createdAt: prev?.createdAt ?? now(),
    updatedAt: now(),
  }
}

function page<X>(list: X[], q: Record<string, unknown>): T.Page<X> {
  const p = Math.max(1, Number(q.page) || 1)
  const size = Math.min(100, Math.max(1, Number(q.size) || 20))
  return { list: list.slice((p - 1) * size, p * size), page: p, size, total: list.length }
}

/** Recompute stored display texts so profiles saved before dynamic mock conversion show the converted 八字. */
function refresh(p: T.Profile): T.Profile {
  try {
    const chart = mockChart(p.birth, p.options)
    p.pillarsText = pillarsText(chart)
    p.birthText = birthText(p.birth, chart)
  } catch { /* keep stored text if the saved birth can no longer be converted */ }
  return p
}

function me(db: Db, u: MockUser): T.UserMe {
  const found = db.profiles.find((x) => x.value.id === u.defaultProfileId && x.owner === `u:${u.id}`)?.value
  const p = found ? refresh(found) : found
  return {
    id: u.id, username: u.username, nickname: u.nickname, createdAt: u.createdAt, preferences: u.preferences,
    defaultProfile: p ? { id: p.id, name: p.name, gender: p.gender, pillarsText: p.pillarsText, birthText: p.birthText } : null, phone: u.phone ?? null,
    role: u.role ?? 'USER', status: u.status ?? 'ACTIVE',
  }
}

function claim(db: Db, guest: string, userId: number): T.ClaimResult {
  const g = db.guests[guest]
  if (!g) return fail(40103, '游客令牌无效或过期')
  if (g.claimedBy !== null) return g.claimedBy === userId && g.result ? g.result : fail(40103, '游客令牌已失效')
  let claimedProfiles = 0
  let claimedRecords = 0
  for (const p of db.profiles) if (p.owner === guest) { p.owner = `u:${userId}`; claimedProfiles++ }
  for (const r of db.records) if (r.owner === guest) { r.owner = `u:${userId}`; claimedRecords++ }
  g.claimedBy = userId
  g.result = { claimedProfiles, claimedRecords }
  return g.result
}

function handle(db: Db, method: string, path: string, body: any, q: Record<string, any>, headers: AxiosHeaders): unknown {
  const auth = String(headers.get('Authorization') ?? '')
  const guestHeader = String(headers.get('X-Guest-Token') ?? '')
  const user = auth ? db.users.find((u) => auth.startsWith(`Bearer mock.${u.id}.`)) ?? fail(40101, '登录已过期，请重新登录') : null
  // 与后端 DisabledAccountInterceptor 一致：已封禁账号携带有效令牌访问任何接口都返回 403 / 40303
  if (user && user.status === 'DISABLED' && !(method === 'POST' && path === '/auth/logout')) fail(40303, '账号已被禁用，请联系管理员')
  if (user?.cancelled) fail(40101, '登录已过期，请重新登录')
  const guest = !user && guestHeader ? (db.guests[guestHeader] && db.guests[guestHeader].claimedBy === null ? guestHeader : fail(40103, '游客令牌无效或过期')) : null
  const owner = user ? `u:${user.id}` : guest
  const needUser = () => user ?? fail(40101, '请先登录')
  const needOwner = () => owner ?? fail(40101, '请先登录')
  const m = (re: RegExp) => path.match(re)
  let r: RegExpMatchArray | null

  if (path === '/readings/hepan') fail(40401, 'Mock 模式不支持八字合盘，请切换到真实后端')
  const t25 = handleT25(method, path, body ?? {}, q, user, fail)
  if (t25) return t25.value
  if (path === '/announcements' || path.startsWith('/announcements/')) return handleNotices(path, q, fail)
  if (path === '/site/public-config') return { ...mockSiteConfig(db as unknown as Parameters<typeof mockSiteConfig>[0]), ...mockExtras(fail), announcements: mockNoticeSummary() }
  // 后台次数与邀请管理依赖后端，Mock 模式不模拟
  if (/^\/(quota|invites)(\/|$)|^\/admin\/(quota|invites|users\/\d+\/(quota|invites))/.test(path)) fail(40401, 'Mock 模式不支持次数与邀请功能，请切换到真实后端')

  const adminResult = handleAdmin(db as unknown as Parameters<typeof handleAdmin>[0], method, path, body ?? {}, q, user, fail)
  if (adminResult !== undefined || path.startsWith('/admin/') || path === '/site/public-config') return adminResult

  if (path === '/guest/session') {
    const guestToken = token('g_')
    db.guests[guestToken] = { claimedBy: null, result: null }
    return { guestToken, expiresAt: now(30) }
  }
  if (path === '/guest/claim') return claim(db, guestHeader, needUser().id)
  if (path === '/auth/register' || path === '/auth/login') {
    let u: MockUser
    if (path === '/auth/register') {
      if (!mockSiteConfig(db as unknown as Parameters<typeof mockSiteConfig>[0]).registrationEnabled) fail(40301, '站点暂未开放注册')
      if (!/^[A-Za-z0-9_]{4,32}$/.test(body.username ?? '')) fail(40001, '用户名需为 4–32 位字母、数字或下划线')
      if (validatePassword(String(body.password ?? ''))) fail(40001, validatePassword(String(body.password ?? '')))
      const phone = String(body.phone ?? '').trim()
      const deviceId = String(body.deviceId ?? '').trim()
      if (!phone) fail(40001, '请填写手机号')
      if (!/^1[3-9]\d{9}$/.test(phone)) fail(40001, '请输入有效的11位中国大陆手机号')
      if (!deviceId) fail(40001, '缺少设备标识')
      if (deviceId.length < 16 || deviceId.length > 128) fail(40001, '设备标识长度须为16–128位')
      if (db.users.some((x) => x.username === body.username)) fail(40901, '用户名已存在')
      if (db.users.some((x) => x.phoneRaw === phone)) fail(40902, '该手机号已注册，请直接登录或更换手机号')
      if (db.users.some((x) => x.registerDeviceId === deviceId)) fail(40903, '当前设备已注册过账号，每个设备仅限注册一个账号，请直接登录')
      u = { id: ++db.seq, username: body.username, password: body.password, nickname: body.nickname || body.username, phone: phone.slice(0, 3) + '****' + phone.slice(7), phoneRaw: phone, registerDeviceId: deviceId, createdAt: now(), preferences: defaultOptions(), defaultProfile: null, defaultProfileId: null }
      db.users.push(u)
    } else {
      u = db.users.find((x) => x.username === body.username && x.password === body.password) ?? fail(40102, '用户名或密码错误')
      if (u.cancelled) fail(40307, '账号已注销，无法继续使用')
      if (u.status === 'DISABLED') fail(40303, '该账号已被封禁，请联系管理员')
    }
    const claimed = guest ? claim(db, guest, u.id) : null
    return { accessToken: `mock.${u.id}.${token('')}`, expiresAt: now(7), user: { id: u.id, username: u.username, nickname: u.nickname }, claimed }
  }
  if (path === '/auth/logout') { if (!user) fail(40101, '请先登录'); return null }
  if (path === '/users/me') {
    const u = needUser()
    if (method === 'PUT') {
      if (body.nickname) u.nickname = body.nickname
      if (body.preferences) {
        const bp = body.preferences.birthplace as T.Birthplace | null | undefined
        if (bp && (!bp.code || !BIRTHPLACES.some((p) => p.children.some((c) => c.code === bp.code)))) {
          fail(40001, '参数校验失败', { errors: [{ field: 'preferences.birthplace.code', reason: '默认出生地需选择字典中的地点' }] })
        }
        u.preferences = checkOptions(body.preferences, u.preferences)
      }
    }
    return me(db, u)
  }
  if (path === '/users/me/password') {
    const u = needUser()
    if (u.password !== body.oldPassword) fail(40001, '原密码错误')
    const pwProblem = validatePassword(String(body.newPassword ?? ''), '新密码')
    if (pwProblem) fail(40001, pwProblem)
    u.password = body.newPassword
    return null
  }
  if (path === '/xiaoliuren/meta') return mockXlrMeta()
  if (path === '/xiaoliuren/divine') return mockXlrDivine(body as T.XlrRequest)
  if (path === '/xiaoliuren/strokes') return mockXlrStrokes(String(q.text ?? ''))
  if (path === '/meihua/cezi/meta') return mockCeziMeta()
  if (path === '/meihua/cezi' && method === 'POST') return mockCeziDivine(body as { text?: string; topic?: string })
  if (path === '/meihua/divine' && method === 'POST') return mockMeihuaDivine(body as T.MeihuaRequest)
  if (path === '/meta/meihua/version') return mockMeihuaVersion()
  if (path === '/meta/meihua/topics') return mockMeihuaTopics()
  if (path === '/meta/meihua/trigrams') return mockMeihuaTrigrams()
  if (path === '/liuyao/divine' && method === 'POST') return mockLiuyaoDivine(body as T.LiuyaoRequest)
  if (path === '/meta/liuyao/version') return mockLiuyaoVersion()
  if (path === '/meta/liuyao/topics') return mockLiuyaoTopics()
  if (path === '/meta/liuyao/reference') return mockLiuyaoReference()
  if (path === '/meta/birthplaces') return BIRTHPLACES
  if (path === '/meta/topics') return TOPICS
  if (path === '/meta/rules/version') return { version: RULE_VERSION, ruleCount: 24, loadedAt: now() }
  if (path === '/charts/calculate') return mockChart(checkBirth(body.birth), checkOptions(body.options, user?.preferences ?? defaultOptions()))

  const findProfile = (id: number) => {
    const o = needOwner()
    const p = db.profiles.find((x) => x.value.id === id) ?? fail(40401, '档案不存在')
    if (p.owner !== o) fail(40301, '无权访问该档案')
    return p
  }
  if (path === '/profiles') {
    const o = needOwner()
    if (method === 'POST') {
      if (db.profiles.filter((x) => x.owner === o).length >= 200) fail(40904, '命盘档案最多保存 200 条，请先删除不用的档案')
      const value = buildProfile(db, body)
      db.profiles.unshift({ owner: o, value })
      return value
    }
    const kw = String(q.keyword ?? '').trim()
    return page(db.profiles.filter((x) => x.owner === o).map((x) => refresh(x.value)).filter((p) => !kw || [p.name, p.pillarsText, p.remark ?? ''].some((s) => s.includes(kw))), q)
  }
  if ((r = m(/^\/profiles\/(\d+)(\/default)?$/))) {
    const p = findProfile(Number(r[1]))
    if (r[2]) {
      const u = needUser()
      for (const x of db.profiles) if (x.owner === p.owner) x.value.isDefault = x === p
      p.value.relation = 'SELF'
      u.defaultProfileId = p.value.id
      return refresh(p.value)
    }
    if (method === 'PUT') return (p.value = buildProfile(db, body, p.value))
    if (method === 'DELETE') { db.profiles = db.profiles.filter((x) => x !== p); return null }
    return { ...refresh(p.value), chart: mockChart(p.value.birth, p.value.options) }
  }

  const reading = (topic: T.Topic) => {
    if (!TOPICS.some((t) => t.topic === topic)) fail(42201, '该专项暂不支持')
    const profile = body.profileId ? findProfile(Number(body.profileId)).value : null
    const birth = body.birth ? checkBirth(body.birth) : profile?.birth ?? fail(40001, '缺少出生信息')
    const options = checkOptions(body.options, profile?.options ?? user?.preferences ?? defaultOptions())
    let year: number | null = null
    if (topic === 'YEAR') {
      year = Number(body.targetYear)
      if (!(year >= 1900 && year <= 2100)) fail(40001, '流年年份需在 1900–2100 之间')
    }
    if (topic === 'TIAO_HOU' && body.targetYear != null && body.targetYear !== '') {
      year = Number(body.targetYear)
      if (!(year >= 1900 && year <= 2100)) fail(40001, '流年年份需在 1900–2100 之间')
    }
    let decadeIndex: number | null = null
    if (topic === 'DECADE' && body.decadeIndex != null && body.decadeIndex !== '') {
      decadeIndex = Number(body.decadeIndex)
      if (!Number.isInteger(decadeIndex) || decadeIndex < 1) fail(40001, '大运步序需为正整数')
    }
    const chart = mockChart(birth, options)
    if (decadeIndex != null && decadeIndex > chart.luck.decades.length) fail(40001, '大运步序超出范围')
    const report = mockReport(topic, chart, options, year, decadeIndex)
    // 《三命通会》专题增强：includeSanming 默认 false（engine-spec §6.2）
    if (body.includeSanming === true && topic !== 'TIAO_HOU') {
      // 与后端一致：增强条文作为 sections 中 key 为 sanming_topics 的分区返回
      const sm = mockSanmingTopics(topic, chart, report)
      if (sm.length) report.sections = [...report.sections, { key: 'sanming_topics', title: '《三命通会》补充', conclusions: sm }]
      report.sanming = { ruleSetVersion: SANMING_VERSION, scoreDelta: 0, merged: [] }
    }
    const createdAt = now()
    if (owner && body.save !== false) {
      const rec: MockRecord = { owner, id: ++db.seq, profileId: profile?.id ?? null, birth, options, chart, report, createdAt, favorite: false, shareToken: null, showBirth: false }
      db.records.unshift(rec)
      return { recordId: rec.id, saved: true, chart, report, createdAt }
    }
    return { recordId: null, saved: false, chart, report, createdAt }
  }
  if (path === '/meta/sanming/version') return { ruleSetVersion: SANMING_VERSION, version: SANMING_VERSION, ruleCount: 1815, loadedAt: now() }
  if (path === '/readings/sanming' && method === 'POST') {
    const o = needOwner()
    let chart: T.Chart | null = null
    if (body.chartId != null && body.chartId !== '') {
      // 与后端一致：chartId 为已保存推算记录的 recordId，且不能与 profileId / birth 同时提供
      if (body.profileId != null || body.birth != null) fail(40001, '参数校验失败', { errors: [{ field: 'chartId', reason: 'chartId 不能与 profileId 或 birth 同时提供' }] })
      if (!/^\d+$/.test(String(body.chartId))) fail(40001, '参数校验失败', { errors: [{ field: 'chartId', reason: 'chartId 无效' }] })
      const found = db.records.find((x) => x.id === Number(body.chartId)) ?? fail(40401, '记录不存在')
      if (found.owner !== o) fail(40301, '无权访问该记录')
      chart = found.chart
    } else {
      if (body.profileId == null && body.birth == null) fail(40001, '参数校验失败', { errors: [{ field: 'chartId', reason: '请提供命盘记录 chartId' }] })
      if (body.profileId != null) {
        const p = findProfile(Number(body.profileId)).value
        chart = mockChart(p.birth, p.options)
      } else {
        chart = mockChart(checkBirth(body.birth), checkOptions(body.options, user?.preferences ?? defaultOptions()))
      }
    }
    if (body.modules != null && (!Array.isArray(body.modules) || body.modules.some((m: unknown) => !['day_hour', 'nayin', 'special_patterns'].includes(String(m))))) {
      fail(40001, '参数校验失败', { errors: [{ field: 'modules', reason: '模块须为 day_hour / nayin / special_patterns' }] })
    }
    return mockSanming(chart!, body.modules)
  }
  if (path === '/readings' && method === 'POST') return reading(body.topic)
  if (path === '/readings/batch') {
    const all = (body.topics as T.Topic[]).map(reading)
    return { chart: all[0]?.chart, results: all.map(({ recordId, saved, report }) => ({ recordId, saved, report })) }
  }
  if (path === '/readings') {
    const o = needOwner()
    const list = db.records
      .filter((x) => x.owner === o)
      .filter((x) => !q.topic || x.report.topic === q.topic)
      .filter((x) => !q.profileId || x.profileId === Number(q.profileId))
      .filter((x) => q.favorite === undefined || q.favorite === '' || x.favorite === (String(q.favorite) === 'true'))
      .filter((x) => (!q.from || x.createdAt.slice(0, 10) >= q.from) && (!q.to || x.createdAt.slice(0, 10) <= q.to))
      .filter((x) => {
        const kw = String(q.keyword ?? '').trim().toLowerCase()
        if (!kw) return true
        const prof = db.profiles.find((p) => p.value.id === x.profileId)?.value
        return [prof?.name, prof?.remark, pillarsText(x.chart), x.report.summary.text, x.report.topicName, x.report.topic]
          .some((s) => String(s ?? '').toLowerCase().includes(kw))
      })
      .map((x): T.ReadingListItem => ({
        id: x.id, topic: x.report.topic, topicName: x.report.topicName, targetYear: x.report.targetYear, childrenSchool: x.report.childrenSchool,
        profileId: x.profileId, profileName: db.profiles.find((p) => p.value.id === x.profileId)?.value.name ?? null,
        pillarsText: pillarsText(x.chart), summaryText: x.report.summary.text, favorite: x.favorite, createdAt: x.createdAt,
      }))
    return page(list, q)
  }
  if ((r = m(/^\/readings\/(\d+)(\/favorite|\/share)?$/))) {
    const o = needOwner()
    const rec = db.records.find((x) => x.id === Number(r![1])) ?? fail(40401, '记录不存在')
    if (rec.owner !== o) fail(40301, '无权访问该记录')
    if (r[2] === '/favorite') { needUser(); rec.favorite = !!body.favorite; return null }
    if (r[2] === '/share') {
      needUser()
      if (method === 'DELETE') { rec.shareToken = null; return null }
      rec.shareToken ??= token('s_')
      rec.showBirth = !!body.showBirthDate
      return { shareToken: rec.shareToken, shareUrl: `/share/${rec.shareToken}` }
    }
    if (method === 'DELETE') { db.records = db.records.filter((x) => x !== rec); return null }
    return {
      recordId: rec.id, saved: true, chart: rec.chart, report: rec.report, createdAt: rec.createdAt, favorite: rec.favorite, shareToken: rec.shareToken,
      birth: rec.birth ?? null, options: rec.options ?? null, profileId: rec.profileId,
    }
  }
  if ((r = m(/^\/share\/(.+)$/))) {
    const rec = db.records.find((x) => x.shareToken === decodeURIComponent(r![1])) ?? fail(40401, '分享链接不存在或已取消')
    const chart: T.Chart = structuredClone(rec.chart)
    const report: T.Report = structuredClone(rec.report)
    if (!rec.showBirth) {
      Object.assign(chart.calendar, { solarDateTime: null, lunarText: null, beijingTime: null, trueSolarDateTime: null, birthplace: null })
      chart.luck.startDateTime = null
      for (const d of chart.luck.decades) { d.startYear = null; d.endYear = null }
      if (chart.monthCommand) chart.monthCommand.daysAfterTerm = null
      if (report.yearInfo?.decade) { report.yearInfo.decade.startYear = null; report.yearInfo.decade.endYear = null }
      if (report.decadeInfo) {
        report.decadeInfo.startYear = null
        report.decadeInfo.endYear = null
        for (const d of report.decadeInfo.trend) { d.startYear = null; d.endYear = null }
      }
    }
    return { chart, report, birthVisible: rec.showBirth }
  }
  return fail(40401, '接口不存在')
}

export async function mockAdapter(config: InternalAxiosRequestConfig): Promise<AxiosResponse> {
  await new Promise((res) => setTimeout(res, 280))
  const db = load()
  const body = typeof config.data === 'string' && config.data ? JSON.parse(config.data) : (config.data ?? {})
  const headers = AxiosHeaders.from(config.headers)
  let status = 200
  let data: T.ApiEnvelope<unknown>
  try {
    const result = handle(db, (config.method ?? 'get').toUpperCase(), config.url ?? '', body, config.params ?? {}, headers)
    writeStore(KEY, db)
    data = { code: 0, message: 'ok', data: structuredClone(result ?? null) }
  } catch (e) {
    if (e instanceof CalendarError) e = new Fail(e.code, e.message)
    if (e instanceof MeihuaMockError) e = new Fail(e.code, e.message)
    if (e instanceof LiuyaoMockError) e = new Fail(e.code, e.message)
    if (!(e instanceof Fail)) throw e
    status = Math.floor(e.code / 100)
    data = { code: e.code, message: e.message, data: e.data }
  }
  const response: AxiosResponse = { data, status, statusText: String(status), headers: new AxiosHeaders(), config }
  if (status !== 200) throw new AxiosError(data.message, AxiosError.ERR_BAD_REQUEST, config, null, response)
  return response
}
