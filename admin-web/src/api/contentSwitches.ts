/** 内容显示控制：hidden 为 true 时隐藏该类别。 */
import { request } from './http'

export interface ContentModuleCount {
  module: string
  name: string
  count: number
}

export interface ContentSwitch {
  key: string
  name: string
  description: string
  hidden: boolean
  count: number
  modules: ContentModuleCount[]
  updatedAt: string | null
  updatedBy: string | null
}

/** 条目所属的类别及其当前隐藏状态 */
export interface ContentCategoryRef {
  key: string
  name: string
  hidden: boolean
}

export interface ContentCitation {
  book: string | null
  chapter: string | null
  quote: string | null
}

/** 类别下的一条具体内容 */
export interface ContentItem {
  id: string
  module: string
  moduleName: string
  /** RULE 既有规则 / SUPPLEMENT 旧说补录 / TOPIC 占问专题 / PASSAGE 古籍断语 / TERM 受控词条 */
  kind: string
  kindName: string
  title: string | null
  text: string | null
  plainText: string | null
  condition: string | null
  source: string | null
  citations: ContentCitation[]
  categories: ContentCategoryRef[]
}

export interface ContentDetail extends ContentSwitch {
  items: ContentItem[]
}

export const contentSwitchesApi = {
  list: (): Promise<ContentSwitch[]> => request<ContentSwitch[]>({ method: 'GET', url: '/admin/content-switches' }),
  items: (key: string): Promise<ContentDetail> =>
    request<ContentDetail>({ method: 'GET', url: '/admin/content-switches/' + encodeURIComponent(key) + '/items' }),
  update: (key: string, hidden: boolean): Promise<ContentSwitch> =>
    request<ContentSwitch>({ method: 'PUT', url: '/admin/content-switches/' + encodeURIComponent(key), data: { hidden } }),
}
