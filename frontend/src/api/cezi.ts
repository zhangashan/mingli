import { request } from './http'

export interface CeziOption { code: string; label: string }
export interface CeziMeta {
  ruleSetVersion: string
  module: string
  source: string
  counts: { core: number; dict: number; practice: number; coreEvaluable: number; practiceEvaluable: number; total: number; withheld: number; active: number }
  topics: (CeziOption & { ruleCount: number })[]
  styles: CeziOption[]
  spacings: CeziOption[]
  shapes: CeziOption[]
  omens: CeziOption[]
  directions: CeziOption[]
  elements: CeziOption[]
  disclaimer: string
}
export interface CeziRequest {
  text: string
  topic: string
  style?: string
  spacing?: string
  shape?: string
  omens?: string[]
  direction?: string
  ownElement?: string
  datetime?: string
}
export interface CeziCitation { book: string; chapter: string; volume?: string | null; quote: string | null; note: string | null }
export interface CeziEntry {
  ruleId: string
  glyph: string | null
  title: string
  level: string
  category: string
  basis: string | null
  plainText: string
  citations: CeziCitation[]
}
export interface CeziTrigram {
  code: string; number: number; name: string; symbol: string; elementName: string; nature: string; image: string
  basis: CeziEntry | null
  references: CeziEntry[]
}
export interface CeziGlyph {
  glyph: string
  classical: string | null
  strokes: number
  radical: string
  structure: string
  structureName: string
  parts: string[]
  element: {
    element: string | null; elementName: string | null; basis: string
    shares: { element: string; elementName: string; count: number }[]
    state: string | null; stateName: string | null; changSheng: string | null
    evidence: CeziEntry | null
  }
  trigrams: CeziTrigram[]
  numberTrigram: CeziTrigram
  sixSpirits: { code: string; name: string; basis: string }[]
  glyphReadings: CeziEntry[]
  radicalImages: CeziEntry[]
}
export interface CeziResult {
  ruleSetVersion: string
  module: string
  input: string
  topic: string
  topicTitle: string
  castTime: string
  lunarInfo: { lunarText: string | null; yearGanZhi: string; monthGanZhi: string; dayGanZhi: string; hourGanZhi: string; monthBranch: string }
  context: {
    season: string; seasonName: string; timeOfDay: 'DAY' | 'NIGHT'; hourName: string
    dayStemElement: string; hourElement: string; daySpirit: string; choices: string[]
  }
  glyphs: CeziGlyph[]
  topicReadings: CeziEntry[]
  generalReadings: CeziEntry[]
  waiying: CeziEntry[]
  references: CeziEntry[]
  methodNotes: CeziEntry[]
  notes: string[]
  notice: string | null
  disclaimer: string
}

export const ceziApi = {
  meta: () => request<CeziMeta>({ method: 'GET', url: '/meihua/cezi/meta', anonymous: true, silent: true }),
  divine: (data: CeziRequest, readingPass: string | null, onReadingPass: (p: string) => void) =>
    request<CeziResult>({ method: 'POST', url: '/meihua/cezi', data, readingPass, onReadingPass, silent: true }),
}
