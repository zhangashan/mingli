// 构建后自检：元信息、结构化数据、站内链接与内容红线。
import fs from 'node:fs'
import path from 'node:path'

const BANNED = ['算命', '改运', '化解', '转运', '催财', '开光', '大师']
const SPA = new Set(['/', '/bazi', '/bazi?topic=SANMING', '/meihua', '/liuyao', '/about', '/ziwei'])

export function checkOutput(dist, pages, site, rules, excerptPages = []) {
  const errors = []
  const banned = [...BANNED]
  const anon = path.join(rules, 'anonymize.json')
  if (fs.existsSync(anon)) {
    const a = JSON.parse(fs.readFileSync(anon, 'utf8'))
    for (const p of a.persons) banned.push(p.name, ...(p.aliases ?? []))
    for (const t of a.annotatedTitles) banned.push(t.title, t.commentator)
    for (const t of a.titles) banned.push(...(t.keywords ?? []).filter((k) => k.length >= 4))
  }
  const known = new Set(pages.map((p) => p.path))
  const titles = new Set(), descs = new Set()
  for (const p of pages) {
    const err = (m) => errors.push(p.path + ' ' + m)
    const file = path.join(dist, p.path, 'index.html')
    if (!fs.existsSync(file)) { err('未生成'); continue }
    const html = fs.readFileSync(file, 'utf8')
    if (titles.has(p.title)) err('title 重复')
    if (descs.has(p.desc)) err('description 重复')
    titles.add(p.title); descs.add(p.desc)
    if (!html.includes('<link rel="canonical" href="' + site + p.path + '">')) err('缺 canonical')
    if ((html.match(/<h1[\s>]/g) ?? []).length !== 1) err('h1 数量不为 1')
    // 仅允许带「旧说摘录」的页面引用同源的内容开关脚本，其余脚本一律视为残留
    const scripts = [...html.matchAll(/<script\b[^>]*>/g)].map((m) => m[0]).filter((t) => !/ld\+json/.test(t))
    const allowed = /^<script src="\/seo-content-switches\.js" defer(="")?>$/
    if (scripts.some((t) => !allowed.test(t)) || (scripts.length && !/<section[^>]*\sdata-excerpt-section/.test(html))) err('残留脚本')
    if (/<section[^>]*\sdata-excerpt-section/.test(html) && scripts.length !== 1) err('旧说摘录页缺少内容开关脚本')
    if (!html.includes('>去测算</a>') && !html.includes('>去排紫微命盘</a>')) err('缺去测算入口')
    try { JSON.parse(html.match(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/)[1]) } catch { err('JSON-LD 无效') }
    for (const [, href] of html.matchAll(/<a [^>]*href="([^"]+)"/g)) if (!known.has(href) && !SPA.has(href)) err('死链 ' + href)
    for (const w of banned) if (html.includes(w)) err('含禁用词 ' + w)
  }
  // SEC-05：带内容类别的旧说摘录，其标题与正文都不得出现在任何静态产物中，且每条都要有对应的空占位
  const escHtml = (t) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
  const outputs = []
  const walk = (dir) => { for (const f of fs.readdirSync(dir, { withFileTypes: true })) { const fp = path.join(dir, f.name); if (f.isDirectory()) walk(fp); else if (/\.(html|js|json|xml|txt|css)$/.test(f.name)) outputs.push([fp, fs.readFileSync(fp, 'utf8')]) } }
  walk(dist)
  let controlled = 0
  for (const ep of excerptPages) {
    const file = path.join(dist, ep.page, 'index.html')
    const html = fs.existsSync(file) ? fs.readFileSync(file, 'utf8') : ''
    for (const e of ep.excerpts) {
      if (!e.categories.length) continue
      controlled++
      for (const [fp, text] of outputs) {
        if (e.text && (text.includes(e.text) || text.includes(escHtml(e.text)) || text.includes(JSON.stringify(e.text).slice(1, -1))))
          errors.push(ep.page + ' 带类别摘录「' + e.title + '」的正文出现在静态产物 ' + path.relative(dist, fp))
        // 标题可能与其他页面的普通词语重合（如「驿马」「将星」），只检查它作为元素文本或 JSON 字符串整体出现的情况
        if (e.title && fp.endsWith('.html') && (text.includes('>' + e.title + '<') || text.includes('>' + escHtml(e.title) + '<')))
          errors.push(ep.page + ' 带类别摘录「' + e.title + '」的标题出现在静态产物 ' + path.relative(dist, fp))
        if (e.title && fp.endsWith('.js') && text.includes(JSON.stringify(e.title)))
          errors.push(ep.page + ' 带类别摘录「' + e.title + '」的标题出现在静态产物 ' + path.relative(dist, fp))
      }
      const slot = '<dt data-excerpt-slot="" data-excerpt-id="' + e.id + '"></dt><dd data-excerpt-slot="" data-excerpt-id="' + e.id + '"></dd>'
      if (!html.includes(slot)) errors.push(ep.page + ' 带类别摘录 ' + e.id + ' 缺少空占位')
      if (html.includes('data-content-categories')) errors.push(ep.page + ' 仍输出 data-content-categories')
    }
  }
  if (errors.length) throw new Error('SEO 自检失败：\n' + errors.slice(0, 40).join('\n'))
  console.log('[seo] 自检通过（禁用词 ' + banned.length + ' 项）')
  console.log('[seo] 带类别旧说摘录 ' + controlled + ' 条未写入静态产物')
}
