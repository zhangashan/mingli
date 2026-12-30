export interface SeoLink { text: string; href: string; note?: string; glyph?: string }
export interface SeoCat { key: string; name: string; path: string }
export interface SeoSection {
  h: string
  quote?: string
  src?: string
  paras?: string[]
  list?: string[]
  /** 第三项为旧说摘录条目的内容类别键，供运行时按后台开关过滤 */
  dl?: [string, string, string[]?][]
  /** 旧说摘录区块：加载后台内容开关前先隐藏，再按开关显示 */
  excerpt?: boolean
  table?: { head: string[]; rows: string[][] }
  grid?: SeoLink[]
  cards?: SeoLink[]
}
export interface SeoPage {
  cat: string
  path: string
  kind: 'index' | 'article' | 'term' | 'book'
  crumb: string
  h1: string
  title: string
  desc: string
  lead: string
  glyph: string | null
  facts: [string, string][]
  sections: SeoSection[]
  related: SeoLink[]
  prev: SeoLink | null
  next: SeoLink | null
  crumbs: SeoLink[]
  cta: { href: string; label: string; hint: string }
}
