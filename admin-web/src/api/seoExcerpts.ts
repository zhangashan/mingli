/**
 * 公开古籍导读静态页的「旧说摘录」清单，供后台「内容显示控制」统计与详情展示。
 * 数据源：backend/src/main/resources/seo/excerpts.json，由用户站构建（frontend npm run build / seo:build，
 * frontend/seo/build.mjs）从与静态页相同的数据生成，也是后端 GET /api/v1/site/seo-excerpts 的数据源。
 * 因此这里的统计与静态页、后端下发的摘录始终一致，不需要手工同步。
 * 这些条目是导读页内容，不计入后端内容开关接口的条目数。
 */

import excerptsData from '../../../backend/src/main/resources/seo/excerpts.json'

export interface SeoExcerpt {
  /** 导读页路径 */
  page: string
  /** 导读页名称 */
  book: string
  title: string
  /** 所属内容类别键；为空表示不受内容开关控制 */
  categories: string[]
}

export interface SeoExcerptPage {
  page: string
  book: string
}

interface ExcerptsFile {
  version: number
  pages: { page: string; book: string; excerpts: { id: string; title: string; text: string; categories: string[] }[] }[]
}

const data = excerptsData as ExcerptsFile

export const SEO_EXCERPTS: SeoExcerpt[] = data.pages.flatMap((p) =>
  p.excerpts.map((e) => ({ page: p.page, book: p.book, title: e.title, categories: [...e.categories] })),
)

/** 带「旧说摘录」的导读页，按收录顺序 */
export const SEO_EXCERPT_PAGES: SeoExcerptPage[] = [...new Map(SEO_EXCERPTS.map((e) => [e.page, { page: e.page, book: e.book }])).values()]

export const SEO_EXCERPT_TOTAL = SEO_EXCERPTS.length

/** 某类别在各导读页的摘录 */
export function seoExcerptsOf(category: string): SeoExcerpt[] {
  const key = category.toUpperCase()
  return SEO_EXCERPTS.filter((e) => e.categories.includes(key))
}
