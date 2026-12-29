declare module 'virtual:seo-pages' {
  import type { SeoPage, SeoCat } from './types'
  export const pages: SeoPage[]
  export const cats: SeoCat[]
}
declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent
  export default component
}
