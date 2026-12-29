import { defineStore } from 'pinia'
import { ref } from 'vue'
import { ApiError, profileApi, readingApi, type BirthInput, type Chart, type ChartOptions, type ChildrenSchool, type ReadingDetail, type ReadingResult, type Topic } from '@/api'
import { useQuotaStore } from './quota'
import { session } from '@/api/session'
import { currentYear, normalizeBirth, normalizeOptions } from '@/utils/bazi'
import { isMockMode, readStore, removeStore, scopedKey, writeStore } from '@/utils/storage'
import { MODULE_DISABLED_CODE } from '@/utils/modules'
import { useSiteExtrasStore } from './siteExtras'

export interface ReadingContext {
  profileId: number | null
  profileName: string | null
  birth: BirthInput
  options: ChartOptions
  /** record ids already created for this context, keyed by topic|year|school */
  records: Record<string, number>
  lastRecordId: number | null
  /** 是否附加《三命通会》专题增强（旧缓存无此字段时视为开启） */
  includeSanming?: boolean
  /** 后端签发的同一命盘续看凭证，切换专题、大运时不重复扣次 */
  pass?: string | null
  /** 凭证所属身份；登录身份变化后旧凭证作废 */
  passOwner?: string
}

const passOwner = () => (session.accessToken ? 'u:' + session.accessToken.slice(-16) : 'g')
function hasFreshPass(ctx: ReadingContext): boolean {
  if (!ctx.pass || ctx.passOwner !== passOwner()) return false
  return Number(ctx.pass.split('.')[0]) * 1000 > Date.now() + 60_000
}
const keepPass = (ctx: ReadingContext) => (pass: string) => {
  ctx.pass = pass
  ctx.passOwner = passOwner()
}

const CTX = scopedKey('readingContext')
const INDEX = scopedKey('readingIndex')

const keyOf = (topic: Topic, year: number | null, school: ChildrenSchool, decadeIndex?: number | null, includeSanming = true) =>
  `${includeSanming ? 'sm+' : 'sm-'}|${topic}|${topic === 'YEAR' || topic === 'TIAO_HOU' ? year ?? '' : ''}${topic === 'CHILDREN' ? '|' + school : ''}${topic === 'DECADE' ? '|' + (decadeIndex ?? '') : ''}`

/** Last resort when neither the detail response nor the local cache has the original input: rebuild from the chart. */
function birthFromChart(chart: Chart): BirthInput {
  const { year, month, day, hour } = chart.pillars
  const solar = chart.calendar.beijingTime ?? chart.calendar.solarDateTime
  if (solar) {
    return normalizeBirth({ calendarType: 'SOLAR', gender: chart.gender, solarDate: solar.slice(0, 10), birthTime: solar.slice(11, 16), hourUnknown: chart.threePillarsOnly })
  }
  return normalizeBirth({
    calendarType: 'PILLARS',
    gender: chart.gender,
    hourUnknown: chart.threePillarsOnly,
    pillars: { year: year.ganZhi, month: month.ganZhi, day: day.ganZhi, hour: hour?.ganZhi ?? null },
  })
}

export const useReadingStore = defineStore('reading', () => {
  const context = ref<ReadingContext | null>(readStore<ReadingContext | null>(CTX, null))
  const current = ref<ReadingDetail | null>(null)
  const favoriteCount = ref(0)
  const extras = useSiteExtrasStore()
  /** 三命板块关闭时不请求专题增强，但不改写用户自己的偏好 */
  const withSanming = (ctx: { includeSanming?: boolean } | null) => (ctx?.includeSanming ?? true) && extras.isOn('SANMING')

  function persist() {
    writeStore(CTX, context.value)
    const ctx = context.value
    if (!ctx) return
    const index = readStore<Record<string, Omit<ReadingContext, 'records' | 'lastRecordId'>>>(INDEX, {})
    for (const id of Object.values(ctx.records)) {
      index[id] = { profileId: ctx.profileId, profileName: ctx.profileName, birth: ctx.birth, options: ctx.options }
    }
    const keys = Object.keys(index)
    for (const k of keys.slice(0, Math.max(0, keys.length - 200))) delete index[k]
    writeStore(INDEX, index)
  }

  function toDetail(r: ReadingResult): ReadingDetail {
    return { favorite: false, shareToken: null, ...r }
  }

  async function start(input: { profileId?: number | null; profileName?: string | null; birth: BirthInput; options: ChartOptions; includeSanming?: boolean }, topic: Topic = 'OVERALL') {
    const ctx: ReadingContext = {
      profileId: input.profileId ?? null,
      profileName: input.profileName ?? null,
      birth: normalizeBirth(input.birth),
      options: normalizeOptions(input.options),
      records: {},
      lastRecordId: null,
      includeSanming: input.includeSanming ?? true,
    }
    // 新提交测算：此处 ctx 不带凭证，必定按新测算计次
    const detail = await create(ctx, topic, topic === 'YEAR' ? currentYear() : null, ctx.options.childrenSchool)
    context.value = ctx
    current.value = detail
    persist()
    return detail
  }

  async function create(ctx: ReadingContext, topic: Topic, year: number | null, school: ChildrenSchool, save = true, decadeIndex?: number | null, silent = false) {
    const passOpts = { readingPass: hasFreshPass(ctx) ? ctx.pass : null, onReadingPass: keepPass(ctx), silent }
    const options = { ...ctx.options, childrenSchool: school }
    const payload: { profileId: number | null; birth: BirthInput; options: ChartOptions; topic: Topic; targetYear: number | null; decadeIndex?: number; save: boolean; includeSanming: boolean } =
      { profileId: ctx.profileId, birth: ctx.birth, options, topic, targetYear: topic === 'YEAR' || (topic === 'TIAO_HOU' && year != null) ? year : null, save, includeSanming: withSanming(ctx) }
    if (topic === 'DECADE' && decadeIndex != null) payload.decadeIndex = decadeIndex
    let result: ReadingResult
    try {
      try {
        result = await readingApi.create(payload, passOpts)
      } catch (e) {
        // 三命附加增强刚被关闭：页面不受影响，去掉增强重试
        if (!(e instanceof ApiError && e.code === MODULE_DISABLED_CODE && payload.includeSanming && !extras.isOn('SANMING') && extras.topicOn(topic))) throw e
        payload.includeSanming = false
        result = await readingApi.create(payload, passOpts)
      }
    } catch (e) {
      if (!(ctx.profileId && e instanceof ApiError && e.code === 40401)) throw e
      ctx.profileId = null
      result = await readingApi.create({ ...payload, profileId: null }, passOpts)
    }
    if (result.recordId !== null) {
      const di = topic === 'DECADE' ? decadeIndex ?? result.report.decadeInfo?.index ?? null : null
      ctx.records[keyOf(topic, year, school, di, withSanming(ctx))] = result.recordId
      // 未指定步序时后端默认当前大运，同时记下默认入口，便于再次进入
      if (topic === 'DECADE' && decadeIndex == null) ctx.records[keyOf(topic, year, school, null, withSanming(ctx))] = result.recordId
      ctx.lastRecordId = result.recordId
    }
    return toDetail(result)
  }

  /** 凭证过期或缺失时，借已保存的记录重新领取。 */
  async function refreshPass(ctx: ReadingContext) {
    if (hasFreshPass(ctx) || ctx.lastRecordId == null || isMockMode()) return
    if (useQuotaStore().status?.enabled === false) return
    await readingApi.get(ctx.lastRecordId, { onReadingPass: keepPass(ctx), silent: true }).catch(() => null)
  }

  /** 供未保存结果的三命面板续看使用 */
  function currentPass(): string | null {
    return context.value && hasFreshPass(context.value) ? context.value.pass ?? null : null
  }

  /** 深度报告沿用同一命盘的续看凭证 */
  async function passOptions() {
    const ctx = context.value
    if (!ctx) return {}
    await refreshPass(ctx)
    const keep = keepPass(ctx)
    return {
      readingPass: hasFreshPass(ctx) ? ctx.pass : null,
      onReadingPass: (p: string) => { keep(p); persist() },
    }
  }

  async function open(recordId: number): Promise<ReadingDetail> {
    let pass: string | null = null
    const detail = await readingApi.get(recordId, { onReadingPass: (p) => (pass = p) })
    const { topic, targetYear, childrenSchool } = detail.report
    let ctx = context.value
    const saved = readStore<Record<string, Omit<ReadingContext, 'records' | 'lastRecordId'>>>(INDEX, {})[recordId]
    // Prefer the original input echoed by GET /readings/{id}, then the local cache, then rebuild from the chart.
    const detailBirth = detail.birth ? normalizeBirth(detail.birth) : null
    const detailOptions = detail.options ?? null
    const hasDetailProfile = detail.profileId !== undefined
    if (!ctx || !Object.values(ctx.records).includes(recordId)) {
      const profileId = hasDetailProfile ? detail.profileId ?? null : saved?.profileId ?? null
      ctx = {
        profileId,
        profileName: profileId != null && saved?.profileId === profileId ? saved.profileName : null,
        birth: detailBirth ?? saved?.birth ?? birthFromChart(detail.chart),
        options: normalizeOptions({
          ...(detailOptions ?? saved?.options ?? { trueSolarTime: detail.chart.calendar.trueSolarTimeApplied, birthplace: detail.chart.calendar.birthplace }),
          childrenSchool,
        }),
        records: { [keyOf(topic, targetYear, childrenSchool, detail.report.decadeInfo?.index, withSanming(ctx))]: recordId },
        lastRecordId: recordId,
      }
      context.value = ctx
    } else {
      if (detailBirth) ctx.birth = detailBirth
      if (detailOptions) ctx.options = normalizeOptions({ ...detailOptions, childrenSchool: ctx.options.childrenSchool })
      if (hasDetailProfile && (detail.profileId ?? null) !== ctx.profileId) {
        ctx.profileId = detail.profileId ?? null
        ctx.profileName = ctx.profileId != null && saved?.profileId === ctx.profileId ? saved.profileName : null
      }
      ctx.records[keyOf(topic, targetYear, childrenSchool, detail.report.decadeInfo?.index, withSanming(ctx))] ??= recordId
    }
    ctx.lastRecordId = recordId
    if (pass) keepPass(ctx)(pass)
    current.value = detail
    persist()
    return detail
  }

  async function ensureContext(defaultProfileId?: number | null): Promise<boolean> {
    if (context.value) return true
    if (!defaultProfileId) return false
    const p = await profileApi.get(defaultProfileId)
    context.value = { profileId: p.id, profileName: p.name, birth: normalizeBirth(p.birth), options: normalizeOptions(p.options), records: {}, lastRecordId: null }
    persist()
    return true
  }

  async function show(topic: Topic, opts: { year?: number; school?: ChildrenSchool; decadeIndex?: number } = {}): Promise<ReadingDetail> {
    const ctx = context.value
    if (!ctx) throw new Error('no context')
    const year = opts.year ?? (topic === 'TIAO_HOU' ? null : currentYear())
    const school = opts.school ?? ctx.options.childrenSchool
    const decadeIndex = topic === 'DECADE' ? opts.decadeIndex ?? null : null
    const key = keyOf(topic, year, school, decadeIndex, withSanming(ctx))
    const existing = ctx.records[key]
    if (existing) {
      try {
        return await open(existing)
      } catch (e) {
        if (e instanceof ApiError && e.code === MODULE_DISABLED_CODE) throw e
        delete ctx.records[key]
      }
    }
    await refreshPass(ctx)
    const detail = await create(ctx, topic, year, school, true, decadeIndex)
    current.value = detail
    persist()
    return detail
  }

  /** 切换到某一步十年大运（1-based）并返回该步推算结果 */
  async function switchDecade(decadeIndex: number): Promise<ReadingDetail> {
    return show('DECADE', { decadeIndex })
  }

  async function previewYear(year: number) {
    const ctx = context.value
    if (!ctx) return null
    // 后台预取不得悄悄扣次：没有可用凭证时跳过
    await refreshPass(ctx)
    const free = isMockMode() || useQuotaStore().status?.enabled === false
    if (!free && !hasFreshPass(ctx)) return null
    return (await create(ctx, 'YEAR', year, ctx.options.childrenSchool, false, null, true)).report
  }

  async function refreshFavorites() {
    const page = await readingApi.list({ favorite: true, page: 1, size: 1 })
    favoriteCount.value = page.total
  }

  async function toggleFavorite(id: number, favorite: boolean) {
    await readingApi.favorite(id, favorite)
    if (current.value?.recordId === id) current.value.favorite = favorite
    favoriteCount.value = Math.max(0, favoriteCount.value + (favorite ? 1 : -1))
  }

  /** 切换《三命通会》专题增强；之后的专题切换按新开关重新推算 */
  function setIncludeSanming(value: boolean) {
    const ctx = context.value
    if (!ctx || (ctx.includeSanming ?? true) === value) return
    ctx.includeSanming = value
    persist()
  }

  function reset() {
    context.value = null
    current.value = null
    favoriteCount.value = 0
    writeStore(CTX, null)
  }

  /** 注销账号后清除本机缓存的出生信息 */
  function purge() {
    reset()
    removeStore(CTX)
    removeStore(INDEX)
    removeStore(scopedKey('hepan'))
  }

  return { purge, context, current, favoriteCount, start, open, show, setIncludeSanming, switchDecade, ensureContext, previewYear, refreshFavorites, toggleFavorite, reset, currentPass, passOptions }
})
