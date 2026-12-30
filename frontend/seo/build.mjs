// 用 vite-ssg 预渲染 SEO 静态页，并合并进 dist/。现有 SPA 的构建产物保持原样。
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { build } from 'vite-ssg/node'
import { buildPages, CATS, SITE, SITE_NAME } from './pages.mjs'
import { checkOutput } from './check.mjs'

const here = path.dirname(fileURLToPath(import.meta.url))
const dist = path.resolve(here, '../dist')
const tmp = path.resolve(here, '../node_modules/.seo-ssg')
const rules = path.resolve(here, '../../backend/src/main/resources/rules')

// 与 src/router/index.ts 对应的私有或个人相关路径
const PRIVATE = ['/api/', '/admin', '/profile', '/history', '/invite', '/auth', '/register', '/report/', '/reading/', '/share/']

if (!fs.existsSync(path.join(dist, 'index.html'))) throw new Error('请先执行 vite build')
if (fs.existsSync(rules)) {
  const { classicsInSync } = await import('./extract.mjs')
  if (!classicsInSync())
    throw new Error('seo/data/classics.json 与后端规则资源不一致，请运行 npm run seo:extract')
}

const pages = buildPages()
const byPath = new Map(pages.map((p) => [p.path, p]))

// SEC-05：带内容类别的「旧说摘录」不写入静态 HTML，只留空占位；正文导出给后端，由鉴权接口按当前用户可见性下发。
// 占位编号 = 页面路径最后一段 + '-' + 条目在本页「旧说摘录」中的序号（从 0 开始，含不带类别的条目）。
const excerptPages = []
for (const p of pages) {
  for (const s of p.sections) {
    if (!s.excerpt || !s.dl) continue
    const slug = p.path.split('/').filter(Boolean).pop()
    excerptPages.push({
      page: p.path,
      book: p.bookName ?? p.crumb,
      excerpts: s.dl.map((d, i) => {
        d[3] = slug + '-' + i
        return { id: d[3], title: d[0], text: d[1], categories: [...(d[2] ?? [])] }
      }),
    })
  }
}
const excerptsFile = path.resolve(here, '../../backend/src/main/resources/seo/excerpts.json')
if (fs.existsSync(path.dirname(path.dirname(excerptsFile)))) {
  fs.mkdirSync(path.dirname(excerptsFile), { recursive: true })
  fs.writeFileSync(excerptsFile, JSON.stringify({
    version: 1,
    generatedBy: 'frontend/seo/build.mjs',
    categories: [...new Set(excerptPages.flatMap((p) => p.excerpts.flatMap((e) => e.categories)))],
    pages: excerptPages,
  }, null, 2) + '\n')
}
if (byPath.size !== pages.length) throw new Error('存在重复路径')
const css = fs.readFileSync(path.join(here, 'style.css'), 'utf8').replace(/\r?\n/g, '')
const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const org = { '@type': 'Organization', name: SITE_NAME, url: SITE + '/' }

function jsonLd(p) {
  const url = SITE + p.path
  const cat = CATS.find((c) => c.key === p.cat)
  const common = { '@id': url + '#main', url, description: p.desc, inLanguage: 'zh-CN' }
  let main
  if (p.kind === 'index') main = { '@type': 'CollectionPage', ...common, name: p.h1 }
  else if (p.kind === 'term') main = { '@type': 'DefinedTerm', ...common, name: p.h1, inDefinedTermSet: { '@type': 'DefinedTermSet', name: SITE_NAME + cat.name, url: SITE + cat.path } }
  else {
    main = { '@type': 'Article', ...common, headline: p.h1, mainEntityOfPage: url, image: SITE + '/og-cover.png', author: org, publisher: org, articleSection: cat.name }
    if (p.kind === 'book') main.about = { '@type': 'Book', name: p.bookName, inLanguage: 'zh' }
  }
  return {
    '@context': 'https://schema.org',
    '@graph': [main, {
      '@type': 'BreadcrumbList',
      itemListElement: p.crumbs.map((c, i) => ({ '@type': 'ListItem', position: i + 1, name: c.text, item: SITE + c.href })),
    }],
  }
}

function head(p) {
  const url = SITE + p.path
  const title = esc(p.title + ' - ' + SITE_NAME)
  const desc = esc(p.desc)
  const og = (k, v) => '<meta property="og:' + k + '" content="' + v + '">'
  return [
    '<title>' + title + '</title>',
    '<meta name="description" content="' + desc + '">',
    '<meta name="robots" content="index,follow">',
    '<link rel="canonical" href="' + url + '">',
    og('site_name', SITE_NAME), og('locale', 'zh_CN'), og('type', p.kind === 'index' ? 'website' : 'article'),
    og('title', title), og('description', desc), og('url', url),
    og('image', SITE + '/og-cover.png'), og('image:width', '1200'), og('image:height', '630'),
    '<meta name="twitter:card" content="summary_large_image">',
    '<script type="application/ld+json">' + JSON.stringify(jsonLd(p)).replace(/</g, '\\u003c') + '<\/script>',
    '<style>' + css + '</style>',
    // 按用户开放后，未登录访客看不到带类别的旧说摘录；脚本不可用（含禁用 JS）时无法确认授权，保持隐藏
    ...(p.sections.some((s) => s.excerpt) ? ['<script src="/seo-content-switches.js" defer>' + '</' + 'script>'] : []),
  ].join('\n')
}

await build(
  {
    entry: 'app/main.ts',
    dirStyle: 'nested',
    beastiesOptions: false,
    onBeforePageRender: (route, html) => html.replace('<!--seo-head-->', () => head(byPath.get(route))),
    // 页面没有交互，去掉客户端脚本，只保留纯静态 HTML
    onPageRendered: (_route, html) => html
      .replace(/<script type="module"[^>]*><\/script>/g, '')
      .replace(/<script>window\.__INITIAL_STATE__[\s\S]*?<\/script>/g, '')
      .replace(/<link rel="modulepreload"[^>]*>/g, '')
      .replace(/<!--(\[|\])?-->/g, '')
      .replace(/ class=""/g, ''),
  },
  {
    root: here,
    configFile: false,
    publicDir: false,
    logLevel: 'warn',
    build: { outDir: tmp, emptyOutDir: true },
    plugins: [vue({ template: { transformAssetUrls: { includeAbsolute: false } } }), {
      name: 'seo-pages',
      resolveId: (id) => (id === 'virtual:seo-pages' ? '\0seo-pages' : null),
      load: (id) => (id === '\0seo-pages' ? 'export const pages=' + JSON.stringify(pages) + ';export const cats=' + JSON.stringify(CATS) : null),
    }],
  },
)

for (const c of CATS) {
  fs.rmSync(path.join(dist, c.key), { recursive: true, force: true })
  fs.cpSync(path.join(tmp, c.key), path.join(dist, c.key), { recursive: true })
}
fs.rmSync(tmp, { recursive: true, force: true })
fs.copyFileSync(path.join(here, 'og-cover.png'), path.join(dist, 'og-cover.png'))

const lastmod = new Date().toISOString().slice(0, 10)
const urls = ['/', ...pages.map((p) => p.path)]
fs.writeFileSync(path.join(dist, 'sitemap.xml'),
  '<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n' +
  urls.map((u) => '  <url><loc>' + SITE + u + '</loc><lastmod>' + lastmod + '</lastmod></url>').join('\n') + '\n</urlset>\n')
fs.writeFileSync(path.join(dist, 'robots.txt'),
  'User-agent: *\nAllow: /\n' + PRIVATE.map((x) => 'Disallow: ' + x).join('\n') + '\n\nSitemap: ' + SITE + '/sitemap.xml\n')

checkOutput(dist, pages, SITE, rules, excerptPages)
const count = (k) => pages.filter((p) => p.cat === k && p.kind !== 'index').length
console.log('[seo] 静态页共 ' + pages.length + ' 个：' + CATS.map((c) => c.name + ' ' + count(c.key)).join('，') + '，索引页 ' + CATS.length)
