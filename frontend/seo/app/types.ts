export interface SeoLink { text: string; href: string; note?: string; glyph?: string }
export interface SeoCat { key: string; name: string; path: string }
export interface SeoSection {
  h: string
  quote?: string
  src?: string
  paras?: string[]
  list?: string[]
  /** 旧说摘录条目：[标题, 正文, 内容类别键, 占位编号]。带类别的条目不写入静态 HTML，只留按占位编号标识的空占位 */
  dl?: [string, string, string[]?, string?][]
  /** 旧说摘录区块：脚本确认当前用户可见内容前先隐藏，再按结果显示 */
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
