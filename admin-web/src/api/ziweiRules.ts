/** 紫微斗数规则库（只读）：后台「紫微规则库」页面使用。现代著作来源只返回匿名编号。 */
import { request } from './http'
import { toPageData, type PageData } from './quota'

export interface ZiweiCategoryRef {
  key: string
  name: string
  hidden: boolean
}

export interface ZiweiCite {
  book: string | null
  chapter: string | null
  quote: string | null
}

export interface ZiweiFacet {
  value: string
  name: string
  count: number
}

export interface ZiweiRule {
  id: string
  name: string | null
  title: string | null
  text: string | null
  condition: string | null
  when: unknown
  category: string | null
  categoryName: string | null
  section: string | null
  ruleType: string | null
  gender: string | null
  genderName: string | null
  topics: string[]
  topicNames: string[]
  stars: string[]
  palaces: string[]
  tags: string[]
  polarity: string | null
  polarityName: string | null
  score: number | null
  priority: number | null
  status: string | null
  modern: boolean
  /** CLASSIC 古籍 / MODERN 现代著作 */
  sourceType: string
  sourceTypeName: string
  /** 现代著作匿名编号，如 B3-M01；古籍为 null */
  sourceCode: string | null
  /** 展示用来源：古籍书名，或现代著作匿名编号 */
  sourceLabel: string
  sourceBatch: string | null
  file: string | null
  contentCategories: ZiweiCategoryRef[]
  /** 是否已登记到内容显示控制 */
  registered: boolean
  /** 当前是否被内容开关隐藏 */
  hidden: boolean
  hiddenBy: string[]
  citations: ZiweiCite[]
  notes: string | null
}

export interface ZiweiSummary {
  total: number
  classic: number
  modern: number
  hidden: number
  controlled: number
  files: number
  skippedFiles: number
  categories: ZiweiFacet[]
  sections: ZiweiFacet[]
  stars: ZiweiFacet[]
  palaces: ZiweiFacet[]
  contentCategories: ZiweiFacet[]
  sources: ZiweiFacet[]
  batches: ZiweiFacet[]
  warnings: string[]
}

export interface ZiweiRulePage extends PageData<ZiweiRule> {
  summary: ZiweiSummary
  matched: ZiweiSummary
}

export interface ZiweiRuleQuery {
  keyword?: string
  category?: string
  section?: string
  star?: string
  palace?: string
  contentCategory?: string
  source?: string
  batch?: string
  sourceType?: string
  hidden?: '' | 'true' | 'false'
  page: number
  size: number
}

const BASE = '/admin/ziwei/rules'

export const ziweiRulesApi = {
  list: async (params: ZiweiRuleQuery): Promise<ZiweiRulePage> => {
    const query: Record<string, unknown> = { page: params.page, size: params.size }
    for (const k of ['keyword', 'category', 'section', 'star', 'palace', 'contentCategory', 'source', 'batch', 'sourceType', 'hidden'] as const) {
      const v = params[k]
      if (v) query[k] = v
    }
    const raw = await request<unknown>({ method: 'GET', url: BASE, params: query })
    const page = toPageData<ZiweiRule>(raw, params.page, params.size)
    const o = (raw ?? {}) as { summary?: ZiweiSummary; matched?: ZiweiSummary }
    const empty = emptySummary()
    return { ...page, summary: o.summary ?? empty, matched: o.matched ?? o.summary ?? empty }
  },
  summary: (): Promise<ZiweiSummary> => request<ZiweiSummary>({ method: 'GET', url: BASE + '/summary' }),
  get: (id: string): Promise<ZiweiRule> => request<ZiweiRule>({ method: 'GET', url: BASE + '/' + encodeURIComponent(id) }),
}

export function emptySummary(): ZiweiSummary {
  return {
    total: 0, classic: 0, modern: 0, hidden: 0, controlled: 0, files: 0, skippedFiles: 0,
    categories: [], sections: [], stars: [], palaces: [], contentCategories: [], sources: [], batches: [], warnings: [],
  }
}

/** 批次显示名 */
export function batchName(b: string | null | undefined): string {
  if (!b) return '—'
  const m = /^batch(\d+[a-z]?)$/i.exec(b)
  return m ? '第' + m[1] + '批' : b
}
