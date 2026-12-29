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
  /** 现代著作为 null */
  quote: string | null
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
  /** 仅带邀请码注册时有值；false 表示该邀请不满足奖励条件 */
  inviteApplied?: boolean | null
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
  inviteCode?: string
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

/* 《梅花易数》（POST /api/v1/meihua/divine 与 /api/v1/meta/meihua/*） */
export type MeihuaMethod = 'TIME' | 'NUMBER' | 'TEXT' | 'DIRECTION' | 'MANUAL'
/** 先天八卦代码：乾一、兑二、离三、震四、巽五、坎六、艮七、坤八 */
export type MeihuaTrigramCode = 'QIAN' | 'DUI' | 'LI' | 'ZHEN' | 'XUN' | 'KAN' | 'GEN' | 'KUN'
/** 后天方位 */
export type MeihuaDirection = 'NW' | 'W' | 'S' | 'E' | 'SE' | 'N' | 'NE' | 'SW'
export type MeihuaElement = 'WOOD' | 'FIRE' | 'EARTH' | 'METAL' | 'WATER'
export type MeihuaPosition = 'UPPER' | 'LOWER'
/** 体用生克：以体卦五行为主 */
export type MeihuaRelation = 'TI_KE_YONG' | 'YONG_KE_TI' | 'TI_SHENG_YONG' | 'YONG_SHENG_TI' | 'BI_HE'
/** 卦气旺衰（原典只分旺、衰，其余记平） */
export type MeihuaStrength = 'WANG' | 'SHUAI' | 'PING'
export type MeihuaSeason = 'SPRING' | 'SUMMER' | 'AUTUMN' | 'WINTER' | 'EARTH_MONTH'
/** 行坐立等自身动静（querent.posture） */
export type MeihuaWaiyingState = 'WALKING' | 'RUNNING' | 'STANDING' | 'SITTING' | 'LYING'
export type MeihuaWaiyingColor = 'GREEN' | 'RED' | 'YELLOW' | 'WHITE' | 'BLACK'

export interface MeihuaRequest {
  method: MeihuaMethod
  /** 专题代码，如 GENERAL、WEALTH；见 GET /meta/meihua/topics */
  topic: string
  /** 起卦时刻，YYYY-MM-DDTHH:mm（北京时间）；缺省为当前时刻 */
  datetime?: string | null
  num1?: number | null
  num2?: number | null
  num3?: number | null
  /** 字占：1–20 字（后端 @Size(min=1, max=20)） */
  text?: string | null
  objectTrigram?: MeihuaTrigramCode | null
  direction?: MeihuaDirection | null
  upperTrigram?: MeihuaTrigramCode | null
  lowerTrigram?: MeihuaTrigramCode | null
  /** 1–6，自下而上 */
  movingLine?: number | null
  /** 月建地支，如「子」 */
  monthBranch?: string | null
  waiyingState?: MeihuaWaiyingState | null
  waiyingDirection?: MeihuaDirection | null
  waiyingColor?: MeihuaWaiyingColor | null
  question?: string | null
}

export interface MeihuaCitation {
  book: string
  chapter: string
  lineStart: number
  lineEnd: number
  /** 现代著作为 null */
  quote: string | null
  note?: string | null
  source?: string | null
}

export interface MeihuaConclusion {
  ruleId?: string | null
  title: string
  text: string
  plainText?: string | null
  polarity?: Polarity | null
  level?: string | null
  tags?: string[] | null
  category?: string | null
  citations?: MeihuaCitation[] | null
}

export interface MeihuaTrigram {
  code: MeihuaTrigramCode | string
  number: number
  name: string
  symbol?: string | null
  /** 三爻自下而上，1 阳 0 阴 */
  binary?: string | null
  element: MeihuaElement | string
  elementName?: string | null
  houtianDirection?: string | null
  nature?: string | null
  familyRole?: string | null
}

export interface MeihuaHexagram {
  /** `{上卦先天数}-{下卦先天数}` */
  key?: string | null
  name: string
  fullName: string
  kingWenNumber?: number | null
  upperTrigram: MeihuaTrigram
  lowerTrigram: MeihuaTrigram
  /** 六爻自下而上，1 阳 0 阴 */
  lines: number[]
  guaci?: string | null
  summary?: string | null
  plainText?: string | null
  level?: string | null
}

export interface MeihuaTiYongRelation {
  code: MeihuaRelation | string
  name: string
  level?: string | null
  text?: string | null
}

export interface MeihuaMonthSeason {
  monthBranch: string
  term: MeihuaSeason | string
  name: string
  rulingElement?: MeihuaElement | string | null
  tiStrength: MeihuaStrength | string
  tiStrengthName?: string | null
  yongStrength: MeihuaStrength | string
  yongStrengthName?: string | null
}

export interface MeihuaChart {
  movingLine: number
  tiPosition: MeihuaPosition | string
  yongPosition: MeihuaPosition | string
  tiTrigram: MeihuaTrigram
  yongTrigram: MeihuaTrigram
  tiYongRelation: MeihuaTiYongRelation
  monthSeason: MeihuaMonthSeason
  benGua: MeihuaHexagram
  huGua: MeihuaHexagram
  bianGua: MeihuaHexagram
  /** 变卦中发生变化的三爻卦相对体卦的关系 */
  bianRelation?: MeihuaTiYongRelation | null
  huTiRelation?: MeihuaTiYongRelation | null
  huYongRelation?: MeihuaTiYongRelation | null
  /** 纯乾、纯坤互卦取自变卦 */
  huFromBian?: boolean | null
  notes?: string[] | null
}

export interface MeihuaLunarInfo {
  solarDateTime?: string | null
  lunarYear?: number | null
  lunarMonth?: number | null
  lunarDay?: number | null
  leap?: boolean | null
  lunarText?: string | null
  yearGanZhi?: string | null
  monthGanZhi?: string | null
  dayGanZhi?: string | null
  hourGanZhi?: string | null
  yearNum?: number | null
  monthNum?: number | null
  dayNum?: number | null
  hourNum?: number | null
  hourName?: string | null
  monthBranch?: string | null
}

export interface MeihuaSection {
  key: string
  title: string
  conclusions: MeihuaConclusion[]
  notes?: string[] | null
}

/** 后端 `Meihua.Sections`：四个分区均为断语数组 */
export interface MeihuaSections {
  tiYong: MeihuaConclusion[]
  topicReadings: MeihuaConclusion[]
  yingqi: MeihuaConclusion[]
  waiying: MeihuaConclusion[]
}

/** 后端 `Meihua.Insight`：除 trigram 对象外，还平铺了 code/name/number 等卦信息 */
export interface MeihuaTrigramInsight {
  role: 'TI' | 'YONG' | string
  roleName?: string | null
  trigram?: MeihuaTrigram | null
  code?: MeihuaTrigramCode | string | null
  number?: number | null
  name?: string | null
  symbol?: string | null
  element?: MeihuaElement | string | null
  elementName?: string | null
  direction?: string | null
  season?: string | null
  nature?: string | null
  familyRole?: string | null
  categories?: Record<string, string[]> | null
  text?: string | null
  plainText?: string | null
  citations?: MeihuaCitation[] | null
}

/** 后端 `Meihua.Insights`：{ ti, yong } */
export interface MeihuaTrigramInsights {
  ti: MeihuaTrigramInsight | null
  yong: MeihuaTrigramInsight | null
}

export interface MeihuaResult {
  ruleSetVersion: string
  method: MeihuaMethod | string
  methodName?: string | null
  topic: string
  topicTitle: string
  question?: string | null
  castTime?: string | null
  lunarInfo?: MeihuaLunarInfo | string | null
  chart: MeihuaChart
  sections: MeihuaSections
  trigramInsights?: MeihuaTrigramInsights | null
  castingNotes?: string[] | null
  disclaimer?: string | null
}

export interface MeihuaTopicInfo {
  topicCode?: string
  code?: string
  id?: string
  topic?: string
  title?: string
  name?: string
  order?: number | null
  chapter?: string | null
  usesTiYong?: boolean | null
  plainText?: string | null
  ruleCount?: number | null
}

export interface MeihuaTrigramInfo extends MeihuaTrigram {
  yinYang?: string | null
  xiantianDirection?: string | null
  season?: string | null
  categories?: Record<string, string[]> | null
  text?: string | null
  plainText?: string | null
  citations?: MeihuaCitation[] | null
}

export interface MeihuaVersion {
  ruleSetVersion?: string
  version?: string
  ruleCount?: number
  loadedAt?: string
}

/* 六爻纳甲（POST /api/v1/liuyao/divine 与 /api/v1/meta/liuyao/*），字段以 backend dto/Liuyao.java 为准 */
export type LiuyaoMethod = 'COIN' | 'AUTO' | 'TIME' | 'NUMBER' | 'MANUAL'
export type LiuyaoSchool = 'STANDARD' | 'ZHU_CHENBIN'
export type LiuyaoGender = 'MALE' | 'FEMALE'
export type LiuyaoLevel = 'GOOD' | 'FAIR' | 'MIXED' | 'CAUTION'
export type LiuyaoDominantValue = '年' | '月' | '日' | '时'
export type LiuyaoHorizon = '一日内' | '数日' | '一日至一月' | '一月至一年' | '一年以上' | '近期' | '远期'
export type LiuyaoSubsceneSource = 'REQUEST' | 'QUESTION' | 'TOPIC' | 'NONE'
export type LiuyaoBoardSide = 'MAIN' | 'CHANGED'

export interface LiuyaoRequest {
  method: LiuyaoMethod
  /** 大写专题代码：GENERAL、WEALTH… */
  topic: string
  /** 6 个，自下而上：6 老阴 / 7 少阳 / 8 少阴 / 9 老阳（COIN 使用；AUTO 由后端随机生成） */
  coins?: number[] | null
  datetime?: string | null
  num1?: number | null
  num2?: number | null
  num3?: number | null
  /** 「上卦数-下卦数」，如 1-1 */
  hexagramKey?: string | null
  /** 不传或空数组为静卦 */
  movingLines?: number[] | null
  yongshenOverride?: string | null
  school?: LiuyaoSchool | null
  question?: string | null
  /** 仅婚姻专题用于默认取用 */
  gender?: LiuyaoGender | null
  /** 以下为细化问事可选项（liuyao-1.1.0），缺省时不发送 */
  subscene?: string
  dominantValue?: LiuyaoDominantValue
  isMajorMatter?: boolean
  horizon?: LiuyaoHorizon
}

/** 本卦实际采用的问事情境 */
export interface LiuyaoAskContext {
  subscenes: string[]
  subsceneSource: LiuyaoSubsceneSource
  dominantValue: LiuyaoDominantValue | null
  isMajorMatter: boolean | null
  horizon: LiuyaoHorizon | null
}

export interface LiuyaoConclusion {
  ruleId: string
  title: string
  level: LiuyaoLevel | string
  text: string
  plainText: string | null
  source: string | null
  quote: string | null
  category: string | null
  section: string | null
  school: string | null
  schoolLabel: string | null
  sourceLevel: string | null
  positions: number[]
  timing: string[] | null
  timingRule: string | null
  condition: string | null
  /* 以下仅第三批条目返回，空值省略 */
  book?: string
  /** 「12」「12-13」或「L5-18」 */
  page?: string
  pageType?: 'PDF' | 'LINE'
  chapter?: string
  ocr?: boolean
  ocrNotice?: string
  lineage?: string
  relation?: 'new' | 'variant' | 'alternative'
  relatedTo?: string[]
  /** 参照条文标题，与 relatedTo 一一对应 */
  relatedTitles?: string[]
  note?: string
  /** 分歧点名称，对应 LiuyaoSystemConflict.point */
  conflicts?: string[]
  /** CHANGED 时 positions 指变卦爻位 */
  boardSide?: LiuyaoBoardSide
}

export interface LiuyaoSystemConflict {
  point: string
  note: string
  ruleIds: string[]
  /** 与 ruleIds 一一对应 */
  ruleTitles?: string[]
}

export interface LiuyaoModuleStat {
  total: number
  evaluable: number
  reference: number
}

export interface LiuyaoTriggerMapping {
  rules: number
  mapped: number
  degraded: number
  exactOccurrences: number
  recombinedOccurrences: number
  degradedReasons: Record<string, string>
}

export interface LiuyaoGanZhi {
  year: string
  month: string
  day: string
  hour: string
  yearGanZhi: string
  monthGanZhi: string
  dayGanZhi: string
  hourGanZhi: string
  yueJian: string
  riChen: string
  xunKong: string[]
  yearBranch: string
  monthBranch: string
  dayStem: string
  dayBranch: string
  hourBranch: string
  yueJianElement: string
  riChenElement: string
  xun: string
  xunKongText: string
  jieqi: string
  lunarText: string
}

export interface LiuyaoChangeTo {
  position: number
  yinYang: string
  yinYangValue: number
  najiaStem: string
  branch: string
  element: string
  liuqin: string
  isKong: boolean
  isYuePo: boolean
  monthState: string
  changsheng: string
  relations: string[]
}

export interface LiuyaoFushen {
  position: number
  najiaStem: string
  branch: string
  element: string
  liuqin: string
  feishenBranch: string
  feishenElement: string
  feishenLiuqin: string
  relation: string
  tendency: string
  isKong: boolean
  isYuePo: boolean
  monthState: string
  changsheng: string
}

export interface LiuyaoYao {
  position: number
  name: string
  yinYang: string
  yinYangValue: number
  value: number | null
  isMoving: boolean
  changeTo: LiuyaoChangeTo | null
  najiaStem: string
  branch: string
  element: string
  liuqin: string
  liushen: string
  isShi: boolean
  isYing: boolean
  isKong: boolean
  isYuePo: boolean
  isRiPo: boolean
  isAnDong: boolean
  changsheng: string
  fushen?: LiuyaoFushen | null
  monthState: string
  dayRelation: string
  isLinMonth: boolean
  isLinDay: boolean
  isDayHe: boolean
  isDayChong: boolean
  changedFrom: boolean
}

export interface LiuyaoTrigram {
  number: number
  name: string
  symbol: string
  binary: string
  element: string
  nature: string
}

export interface LiuyaoHexagram {
  key: string
  id: string
  name: string
  fullName: string
  binary: string
  lines: number[]
  upperTrigram: LiuyaoTrigram
  lowerTrigram: LiuyaoTrigram
  palace: string
  palaceName: string
  palaceElement: string
  palaceRole: string
  liuqinBasis: string
  shiYao: number
  yingYao: number
  isLiuChong: boolean
  isLiuHe: boolean
  youhun: boolean
  guihun: boolean
  isYouhun: boolean
  isGuihun: boolean
  yaos: LiuyaoYao[]
}

export interface LiuyaoGuaShen {
  name: string
  branch: string
  element: string
  positions: number[]
  status: string
  present: boolean
  basis: string
}

export interface LiuyaoShenRole {
  role: string
  liuqin: string
  element: string
  positions: number[]
  present: boolean
  hidden: boolean
  wangshuai: string
}

export interface LiuyaoYongshen {
  target: string
  liuqin: string
  defaultTarget: string
  defaultRule: string
  overridden: boolean
  basis: string
  position: number
  /** BEN_GUA 本卦现爻 / FUSHEN 伏神 */
  source: string
  isFushen: boolean
  branch: string
  element: string
  liushen: string
  candidates: number[]
  yuanshen: LiuyaoShenRole | null
  jishen: LiuyaoShenRole | null
  choushen: LiuyaoShenRole | null
  wangshuai: string
  strength: string
  state: string
  monthState: string
  dayRelation: string
  score: number
  summary: string
}

export interface LiuyaoPatterns {
  movingLines: number[]
  kongPositions: number[]
  yuePoPositions: number[]
  anDongPositions: number[]
  riPoPositions: number[]
  movingActions: { from: number; to: number; targetMoving: boolean; relations: string[] }[]
  tombs: { position: number; type: string; tomb: string; fromPosition: number | null; note: string | null }[]
  sanhe: { element: string; status: string; branches: string[]; filler: string | null }[]
  fanyinFuyin: { part: string; type: string; from: string; to: string }[]
  chongheTransition: string | null
}

export interface LiuyaoSections {
  wangshuai: LiuyaoConclusion[]
  dongbian: LiuyaoConclusion[]
  topicReadings: LiuyaoConclusion[]
  yingqi: LiuyaoConclusion[]
  advanced: LiuyaoConclusion[]
  xiangInsights: LiuyaoConclusion[]
  alternatives: LiuyaoConclusion[]
}

export interface LiuyaoResult {
  ruleSetVersion: string
  method: LiuyaoMethod
  methodName: string
  topic: string
  topicTitle: string
  question: string | null
  castTime: string
  school: LiuyaoSchool
  schoolName: string
  ganzhi: LiuyaoGanZhi
  coins: number[]
  benGua: LiuyaoHexagram
  bianGua: LiuyaoHexagram | null
  guaShen: LiuyaoGuaShen
  yongshen: LiuyaoYongshen
  sections: LiuyaoSections
  patterns: LiuyaoPatterns
  castingNotes: string[]
  disclaimer: string
  context?: LiuyaoAskContext | null
}

export interface LiuyaoTopicInfo {
  code: string
  title: string
  defaultYongshen: string
  defaultYongshenCode: string
  defaultYongshenText: string
  description: string
  topic: string
  name: string
  yuanshen: string
  jishen: string
  choushen: string
  auxSignals: string[]
  notes: string
  order: number
  ruleCount: number
  subscenes?: string[]
}

export interface LiuyaoHexagramInfo {
  key: string
  id: string
  name: string
  fullName: string
  binary: string
  upper: string
  lower: string
  palace: string
  palaceElement: string
  palaceRole: string
  shiYao: number
  yingYao: number
  isLiuChong: boolean
  isLiuHe: boolean
  youhun: boolean
  guihun: boolean
}

export interface LiuyaoReference {
  ruleSetVersion: string
  liushenOverview: Record<string, unknown>[]
  liushenLiuqin: Record<string, unknown>[]
  yaowei: Record<string, unknown>[]
  dizhi: Record<string, unknown>[]
  wuxingIndustries: Record<string, unknown>[]
  industryCrossReference: Record<string, unknown>
  zodiacInference: Record<string, unknown>
  numbers: Record<string, unknown>
  guashen: Record<string, unknown>
  trigrams: LiuyaoTrigram[]
  hexagrams: LiuyaoHexagramInfo[]
  methodNotes: LiuyaoConclusion[]
  levels: Record<string, string>
  conflicts?: LiuyaoSystemConflict[]
}

export interface LiuyaoVersion {
  ruleSetVersion: string
  version: string
  ruleCount: number
  totalRules: number
  hexagramCount: number
  trigramCount: number
  topicCount: number
  documentCount: number
  sourceCount: number
  citationCount: number
  ruleQuoteCount: number
  evaluatedRuleCount: number
  descriptiveRuleCount: number
  divergentRuleCount: number
  modules: Record<string, number>
  xiang: Record<string, number>
  loadedAt: string
  moduleStats?: Record<string, LiuyaoModuleStat>
  triggerMapping?: LiuyaoTriggerMapping
}
