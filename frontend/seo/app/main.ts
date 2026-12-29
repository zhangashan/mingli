import { ViteSSG } from 'vite-ssg'
import { pages } from 'virtual:seo-pages'
import App from './App.vue'
import Page from './Page.vue'

export const createApp = ViteSSG(
  App,
  { routes: pages.map((page) => ({ path: page.path, component: Page, props: { page } })) },
  undefined,
  { useHead: false },
)
