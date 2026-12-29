export interface ApiEnvelope<T> {
  code: number
  message: string
  data: T
}

export interface FieldError {
  field: string
  reason: string
}

export interface Page<T> {
  list: T[]
  page: number
  size: number
  total: number
}

export type CalendarType = 'SOLAR' | 'LUNAR' | 'PILLARS'
export type Gender = 'MALE' | 'FEMALE'
export type ChildrenSchool = 'ZHENQUAN_GUANSHA' | 'DITIAN_SHISHANG'
export type RuleSchool = 'ANY' | ChildrenSchool
export type Topic =
  | 'OVERALL'
  | 'YEAR'
  | 'DECADE'
  | 'MARRIAGE'
  | 'CHILDREN'
  | 'CAREER'
  | 'WEALTH'
  | 'PARENTS'
  | 'SIBLINGS'
  | 'HEALTH'
  | 'PERSONALITY'
  | 'MIGRATION'
  | 'TIAO_HOU'
export type Polarity = 'POSITIVE' | 'NEUTRAL' | 'NEGATIVE' | 'CAUTION'
export type Level = 'GOOD' | 'FAIR' | 'MIXED' | 'CAUTION'
export type Relation = 'SELF' | 'FAMILY' | 'FRIEND' | 'OTHER'
export type Strength = 'VERY_STRONG' | 'STRONG' | 'BALANCED' | 'WEAK' | 'VERY_WEAK'
export type RelationType = 'HE' | 'LIUHE' | 'SANHE' | 'SANHUI' | 'CHONG' | 'XING' | 'HAI'
export type PillarKey = 'year' | 'month' | 'day' | 'hour'

export interface PillarInput {
  year: string
  month: string
  day: string
  hour: string | null
}

export interface BirthInput {
  calendarType: CalendarType
  gender: Gender
  solarDate: string | null
  lunarYear: number | null
  lunarMonth: number | null
  lunarDay: number | null
  lunarLeapMonth: boolean
  birthTime: string | null
  hourUnknown: boolean
  pillars: PillarInput | null
  birthYear: number | null
}

export interface Birthplace {
  code: string | null
  name: string
  longitude: number | null
}

export interface ChartOptions {
  trueSolarTime: boolean
  birthplace: Birthplace | null
  childrenSchool: ChildrenSchool
}

export interface HiddenStem {
  gan: string
  tenGod: string
  weight: 'MAIN' | 'MIDDLE' | 'RESIDUAL'
}

export interface Pillar {
  gan: string
  zhi: string
  ganZhi: string
  ganTenGod: string
  hiddenStems: HiddenStem[]
  naYin: string | null
  palace: string | null
}

export interface ChartCalendar {
  solarDateTime: string | null
  lunarText: string | null
  beijingTime: string | null
  trueSolarTimeApplied: boolean
  trueSolarDateTime: string | null
  birthplace: Birthplace | null
  lateZiDayPolicy: string | null
}

export interface Decade {
  index: number
  ganZhi: string
  startYear: number | null
  endYear: number | null
  startAge: number | null
  ganTenGod: string | null
}

export interface ChartRelation {
  type: RelationType
  positions: string[]
  members: string[]
  resolved: boolean
}

export interface ChartFeatures {
  dayMasterStrength: Strength | null
  strengthScore: number | null
  pattern: string | null
  usefulGod: string | null
  favorable: string[]
  unfavorable: string[]
  relations: ChartRelation[]
}

export interface Chart {
  pillars: { year: Pillar; month: Pillar; day: Pillar; hour: Pillar | null }
  dayMaster: string
  gender: Gender
  zodiac: string | null
  threePillarsOnly: boolean
  calendar: ChartCalendar
  monthCommand: { monthZhi: string; solarTerm: string | null; daysAfterTerm: number | null; rulingStem: string | null } | null
  luck: {
    direction: 'FORWARD' | 'BACKWARD'
    startAgeText: string | null
    startDateTime: string | null
    decades: Decade[]
  }
  features: ChartFeatures
}

export interface Citation {
  book: string
  chapter: string
  lineStart: number
  lineEnd: number
  quote: string
  note: string | null
  /** 《三命通会》引文扩展：源文件名 */
  source?: string | null
  /** 《三命通会》引文扩展：卷次，如「卷八」 */
  volume?: string | null
}

export interface Conclusion {
  ruleId: string
  title: string
  text: string
  /** 白话解读（后端按规则 plainTextTemplate 渲染）；旧记录可能为 null/缺省 */
  plainText?: string | null
  polarity: Polarity
  level: Level | null
  tags: string[]
  school: RuleSchool
  citations: Citation[]
  /** 穷通调候扩展：古文断语（规范 3.3）。若后端把白话放在 text，则用此字段保留古文 */
  classicalText?: string | null
  /** 穷通调候规则类别 */
  category?: string | null
  /** 穷通调候规则等级：吉 / 平 / 慎 / 凶 */
  grade?: string | null
  /** 《三命通会》结论所属模块 */
  module?: string | null
  /** 《三命通会》专题增强中与子平结论口径相反的「另说」 */
  alternative?: boolean | null
  /** 另说所对应的子平结论 ruleId */
  alternativeOf?: string | null
  /** 专旺结论旁附加的外格名称 */
  attachedPatterns?: string[] | null
}

export interface ReportSection {
  key: string
  title: string
  conclusions: Conclusion[]
}

export interface YearInfo {
  year: number
  ganZhi: string
  decade: { ganZhi: string; startYear: number | null; endYear: number | null } | null
  trend: { year: number; ganZhi: string; level: Level | null }[]
}

export interface DecadeTrend {
  index: number
  ganZhi: string
  startAge?: number | null
  endAge?: number | null
  startYear?: number | null
  endYear?: number | null
  level?: Level | null
}

export interface DecadeInfo {
  index: number
  ganZhi: string
  startAge?: number | null
  endAge?: number | null
  startYear?: number | null
  endYear?: number | null
  trend: DecadeTrend[]
}


export type TiaoHouMonthHalf = 'EARLY' | 'LATE'
export type TiaoHouGrade = '吉' | '平' | '慎' | '凶'
export type TiaoHouRole = 'PRIMARY' | 'SECONDARY' | 'TABOO'
export type TiaoHouStatus = 'REVEALED' | 'HIDDEN' | 'ABSENT'
export type TiaoHouEffectType = 'SUPPLEMENT' | 'BREAK' | 'ASSIST' | 'DISTURB'
export type TiaoHouPosition = 'year' | 'month' | 'day' | 'hour'

export interface TiaoHouStem {
  stem: string
  role: TiaoHouRole
  /** 在所属角色数组中的次序，从 1 开始 */
  order: number
  status: TiaoHouStatus
  rooted: boolean
  positions: TiaoHouPosition[]
}

export interface TiaoHouEffect {
  type: TiaoHouEffectType
  stem?: string | null
}

export interface TiaoHouLuck {
  index?: number
  year?: number | null
  ganZhi: string
  startAge?: number | null
  endAge?: number | null
  startYear?: number | null
  endYear?: number | null
  score: number
  grade: TiaoHouGrade
  effects: TiaoHouEffect[]
  ruleIds: string[]
}

export interface TiaoHouInfo {
  mode: 'TIAO_HOU'
  dayStem: string
  monthBranch: string
  monthName: string
  monthHalf?: TiaoHouMonthHalf | null
  climate: string
  score: number
  grade: TiaoHouGrade
  corePrinciple: { classical: string; plain: string }
  stems: TiaoHouStem[]
  decades: TiaoHouLuck[]
  /** 未传 targetYear 时为 null */
  year?: TiaoHouLuck | null
}

export interface Report {
  topic: Topic
  topicName: string
  targetYear: number | null
  childrenSchool: ChildrenSchool
  ruleSetVersion: string
  summary: { level: Level | null; text: string }
  sections: ReportSection[]
  notices: string[]
  yearInfo?: YearInfo | null
  /** 十年大运专项（DECADE）返回 */
  decadeInfo?: DecadeInfo | null
  /** 穷通调候专项（TIAO_HOU）返回 */
  tiaoHou?: TiaoHouInfo | null
  /** 《三命通会》专题增强摘要（后端字段名 sanming）：规则库版本、封顶 ±2 的评分贡献、并入子平结论的增强规则 */
  sanming?: { ruleSetVersion: string; scoreDelta: number; merged: { ruleId: string; baseRuleId: string }[] } | null
  /** 《三命通会》专题增强分区（请求 includeSanming=true 时返回；engine-spec §6.2） */
  sanming_topics?: SanmingTopicsSection | SanmingConclusion[] | null
  /** 兼容驼峰命名 */
  sanmingTopics?: SanmingTopicsSection | SanmingConclusion[] | null
}

export interface GuestSession {
  guestToken: string
  expiresAt: string
}

export interface ClaimResult {
  claimedProfiles: number
  claimedRecords: number
}

export interface UserBrief {
  id: number
  username: string
  nickname: string
}

export interface AuthResult {
  accessToken: string
  expiresAt: string
  user: UserBrief
  claimed: ClaimResult | null
}

export interface DefaultProfile {
  id: number
  name: string
  gender: Gender
  pillarsText: string
  birthText: string
}

export type UserRole = 'USER' | 'ADMIN'
export type UserStatus = 'ACTIVE' | 'DISABLED'

export interface SitePublicConfig {
  announcementEnabled: boolean
  announcementText: string
  maintenanceMode: boolean
  maintenanceMessage: string
  registrationEnabled: boolean
}

export interface UserMe extends UserBrief {
  createdAt: string
  preferences: ChartOptions
  defaultProfile: DefaultProfile | null
  /** 脱敏后的手机号，如 138****1234；旧账号或 Mock 演示账号可能为空 */
  phone?: string | null
  /** 角色；旧后端未返回时视为普通用户 */
  role?: UserRole
  /** 账号状态；旧后端未返回时视为正常 */
  status?: UserStatus
}

export interface Province {
  code: string
  name: string
  children: { code: string; name: string; longitude: number }[]
}

export interface TopicMeta {
  topic: Topic
  name: string
  requiresYear: boolean
  supportsSchool: boolean
}

export interface RulesVersion {
  version: string
  ruleCount: number
  loadedAt: string
}

export interface Profile {
  id: number
  name: string
  relation: Relation
  gender: Gender
  birth: BirthInput
  options: ChartOptions
  pillarsText: string
  birthText: string
  isDefault: boolean
  remark: string | null
  createdAt: string
  updatedAt: string
}

export interface ProfileDetail extends Profile {
  chart: Chart
}

export interface ProfilePayload {
  name: string
  relation: Relation
  birth: BirthInput
  options: ChartOptions
  remark: string | null
}

export interface ReadingSource {
  profileId?: number | null
  birth?: BirthInput | null
  options?: ChartOptions
}

export interface ReadingRequest extends ReadingSource {
  topic: Topic
  targetYear?: number | null
  /** 十年大运步序（1-based）；DECADE 专项不传时后端默认当前年份所在大运 */
  decadeIndex?: number | null
  save?: boolean
  /** 附加《三命通会》专题增强；后端默认 false */
  includeSanming?: boolean
}

export interface BatchReadingRequest extends ReadingSource {
  topics: Topic[]
  targetYear?: number | null
  decadeIndex?: number | null
  save?: boolean
  /** 附加《三命通会》专题增强；后端默认 false */
  includeSanming?: boolean
}

export interface ReadingResult {
  recordId: number | null
  saved: boolean
  chart: Chart
  report: Report
  createdAt: string
}

export interface ReadingDetail extends ReadingResult {
  favorite: boolean
  shareToken: string | null
  /** 原始归一化后的出生信息（后端详情接口返回） */
  birth?: BirthInput | null
  /** 原始排盘选项 */
  options?: ChartOptions | null
  profileId?: number | null
}

export interface BatchReadingResult {
  chart: Chart
  results: { recordId: number | null; saved: boolean; report: Report }[]
}

export interface ReadingListItem {
  id: number
  topic: Topic
  topicName: string
  targetYear: number | null
  childrenSchool: ChildrenSchool
  profileId: number | null
  profileName: string | null
  pillarsText: string
  summaryText: string | null
  favorite: boolean
  createdAt: string
}

export interface ReadingQuery {
  topic?: Topic
  profileId?: number
  favorite?: boolean
  from?: string
  to?: string
  /** 档案名/备注、pillarsText、summaryText、专项中英文名模糊搜索 */
  keyword?: string
  page?: number
  size?: number
}

export interface ShareLink {
  shareToken: string
  shareUrl: string
}

export interface SharedReport {
  chart: Chart
  report: Report
  birthVisible: boolean
}

/* 小六壬 */
export type XlrMode = 'TIME' | 'DRAW' | 'CHAR' | 'NUMBER' | 'FATE' | 'QUICK'
export type XlrFateScope = 'NATAL' | 'DECADE' | 'YEAR' | 'MONTH' | 'CHILD'
export type XlrSpecial = 'PREGNANCY' | 'AUSPICIOUS' | 'NAME' | 'CODE'

export interface XlrMoment {
  calendarType: 'SOLAR' | 'LUNAR'
  solarDate?: string | null
  lunarYear?: number | null
  lunarMonth?: number | null
  lunarDay?: number | null
  lunarLeapMonth?: boolean
  time?: string | null
  hourBranch?: number | null
}

export interface XlrRequest {
  mode: XlrMode
  topic?: string | null
  gender?: Gender | null
  moment?: XlrMoment | null
  birth?: XlrMoment | null
  drawBranch?: number | null
  character?: string | null
  strokes?: number | null
  number?: string | null
  subject?: string | null
  taiji?: string | null
  fateScope?: XlrFateScope | null
  age?: number | null
  yearBranch?: number | null
  flowMonth?: number | null
  pregnancyMonth?: number | null
  name?: string | null
  nameStrokes?: number[] | null
  code?: string | null
  question?: string | null
}

export interface XlrCite extends Citation { source: string }
export interface XlrConclusion { title: string; text: string; plainText: string; polarity: Polarity; tags: string[]; citations: XlrCite[] }
export interface XlrSection { key: string; title: string; conclusions: XlrConclusion[] }
export interface XlrFact { label: string; value: string }
export interface XlrStep { order: number; label: string; input: string; count: number; palaceIndex: number; palace: string }
export interface XlrPalace {
  index: number; name: string; element: string; elementLabel: string; yinYang: string; fortune: string
  direction: string; season: string; color: string; appearance: string; age: string; palm: string
  palmCol: number; palmRow: number; numbers: number[]; wealthNumber: number; body: string; organs: string
  keywords: string; meaning: XlrConclusion; character: XlrConclusion
}
export interface XlrBranch { index: number; name: string; zodiac: string; yinYang: string; element: string; god: string; hours: string }
export interface XlrCell {
  palaceIndex: number; palace: string; element: string; elementLabel: string; yinYang: string; fortune: string
  branch: string; branchElement: string; zodiac: string; relative: string; god: string; star: string; starElement: string | null
  starRelation: string; starRelationText: string; direction: string; fineDirection: string
  dayPalace: boolean; hourPalace: boolean; self: boolean; yongShen: boolean
  starRole: string | null; branchRole: string | null; palaceRole: string | null
  readings: XlrConclusion[]
}
export interface XlrMomentInfo {
  solarDate: string | null; lunarYear: number | null; lunarMonth: number; lunarDay: number; leap: boolean
  lunarText: string; hourBranch: number; hourName: string; time: string | null
}
export interface XlrSummary {
  title: string; polarity: Polarity; verdict: string; text: string; plainText: string
  yongShen: string; yongShenPalace: string; facts: XlrFact[]
}
export interface XlrRelation { from: string; to: string; relation: string; text: string }
export interface XlrResult {
  mode: XlrMode; modeName: string; topic: string; topicName: string; gender: Gender | null; question: string | null
  moment: XlrMomentInfo | null; birth: XlrMomentInfo | null; steps: XlrStep[]; reverse: boolean
  dayPalace: number; hourPalace: number; selfPalace: number; yongShenPalace: number | null
  cells: XlrCell[]; relations: XlrRelation[]; summary: XlrSummary; sections: XlrSection[]
  methodCitations: XlrCite[]; notes: string[]; ruleVersion: string
}
export interface XlrModeInfo { id: XlrMode; name: string; description: string; rule: XlrConclusion }
export interface XlrTopicInfo {
  id: string; name: string; section: string; yongShen: string; needsGender: boolean; needsSubject: boolean
  special: XlrSpecial | null; description: string
}
export interface XlrMeta {
  book: string; version: string; chapters: string[]; modes: XlrModeInfo[]; topics: XlrTopicInfo[]
  palaces: XlrPalace[]; branches: XlrBranch[]; relatives: string[]; gods: string[]; stars: string[]
  quickItems: string[]; palaceCitations: XlrCite[]; principles: XlrConclusion[]
  fateScopes: Record<XlrFateScope, string>; notes: string[]
}
export interface XlrStrokes { text: string; strokes: number[] }

/** 注册请求体。captchaToken 为预留的人机校验字段，后端接入前可不传。 */
export interface RegisterPayload {
  username: string
  password: string
  nickname?: string
  phone: string
  deviceId: string
  captchaToken?: string
}

/* 《三命通会》（engine-spec §6） */
export type SanmingModuleKey = 'day_hour' | 'nayin' | 'special_patterns'
export type SanmingLayerKey = 'stem_hour' | 'combo' | 'combo_cond'
export type SanmingElement = 'WOOD' | 'FIRE' | 'EARTH' | 'METAL' | 'WATER'
/** 月、日、时柱纳音相对年命纳音的关系 */
export type SanmingNayinRelation = 'SAME' | 'GENERATES_YEAR' | 'GENERATED_BY_YEAR' | 'CONTROLS_YEAR' | 'CONTROLLED_BY_YEAR'

/** 沿用现有 Conclusion 字段，并增加 module 与 category */
export interface SanmingConclusion extends Conclusion {
  module?: string | null
}

export interface SanmingRequest {
  /**
   * 已保存推算记录的 recordId（后端约定 chartId 即 recordId）。
   * chartId 不能与 profileId / birth 同时提供；没有 recordId 时不传 chartId，改传 profileId 或 birth。
   */
  chartId?: number | string | null
  profileId?: number | null
  birth?: BirthInput | null
  options?: ChartOptions
  /** 不传或为空时返回全部三个模块 */
  modules?: SanmingModuleKey[]
}

export interface SanmingDayHourLayer {
  layer: SanmingLayerKey
  title: string
  conclusions: SanmingConclusion[]
}

export interface SanmingDayHourModule {
  module: 'day_hour'
  title: string
  form: 'MODE'
  /** 缺时柱时为 false */
  available: boolean
  /** 如 `甲辰-甲戌`；缺时柱时可能为 null */
  key: string | null
  layers: SanmingDayHourLayer[]
}

export interface SanmingNayinPillar {
  position: PillarKey
  ganZhi: string
  nayin: string
  element: SanmingElement | string
  /** 年柱为 null */
  relation: SanmingNayinRelation | null
}

export interface SanmingNayinModule {
  module: 'nayin'
  title: string
  form: 'DIMENSION'
  pillars: SanmingNayinPillar[]
  conclusions: SanmingConclusion[]
}

export interface SanmingSpecialModule {
  module: 'special_patterns'
  title: string
  form: 'DIMENSION'
  conclusions: SanmingConclusion[]
}

export type SanmingModule = SanmingDayHourModule | SanmingNayinModule | SanmingSpecialModule

export interface SanmingResult {
  ruleSetVersion: string
  modules: SanmingModule[]
  notices: string[]
}

export interface SanmingVersion {
  ruleSetVersion?: string
  version?: string
  ruleCount?: number
  loadedAt?: string
  modules?: { module: string; title: string; ruleCount: number }[]
}

/** 专题报告中的《三命通会》增强分区（规范未细化结构，兼容分区对象） */
export interface SanmingTopicsSection {
  key?: string
  title?: string
  conclusions: SanmingConclusion[]
  notices?: string[]
}
