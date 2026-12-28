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
}

export interface BatchReadingRequest extends ReadingSource {
  topics: Topic[]
  targetYear?: number | null
  decadeIndex?: number | null
  save?: boolean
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
