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

export interface UserMe extends UserBrief {
  createdAt: string
  preferences: ChartOptions
  defaultProfile: DefaultProfile | null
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
