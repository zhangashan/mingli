// 把古籍数据与自撰文案组装成页面模型，供 vite-ssg 渲染。
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { ziweiPages, ZIWEI_CTA } from './ziwei.mjs'

const here = path.dirname(fileURLToPath(import.meta.url))
const load = (f) => JSON.parse(fs.readFileSync(path.join(here, f), 'utf8'))

export const SITE = 'https://zhiweizj.site'
export const SITE_NAME = '知微札记'
export const CATS = [
  { key: 'gua', name: '六十四卦', path: '/gua/' },
  { key: 'jiazi', name: '六十甲子', path: '/jiazi/' },
  { key: 'term', name: '术语词条', path: '/term/' },
  { key: 'books', name: '古籍导读', path: '/books/' },
]
const CTA = {
  '/bazi': { href: '/bazi', label: '去测算', hint: '打开干支历法排盘，对照自己的四柱阅读。' },
  '/bazi?topic=SANMING': { href: '/bazi?topic=SANMING', label: '去测算', hint: '打开《三命通会》参考模式，对照排盘阅读。' },
  '/meihua': { href: '/meihua', label: '去测算', hint: '打开梅花易数起卦页，查看本卦、互卦与变卦。' },
  '/liuyao': { href: '/liuyao', label: '去测算', hint: '打开六爻排盘页，查看装卦与动变。' },
  '/ziwei': ZIWEI_CTA,
}

const EL = { WOOD: '木', FIRE: '火', EARTH: '土', METAL: '金', WATER: '水' }
const ELS = ['木', '火', '土', '金', '水']
const EL_SLUG = { 木: 'mu', 火: 'huo', 土: 'tu', 金: 'jin', 水: 'shui' }
const gen = (e) => ELS[(ELS.indexOf(e) + 1) % 5]
const genBy = (e) => ELS[(ELS.indexOf(e) + 4) % 5]
const ctl = (e) => ELS[(ELS.indexOf(e) + 2) % 5]
const ctlBy = (e) => ELS[(ELS.indexOf(e) + 3) % 5]

const TRI = {
  乾: { img: '天', de: '健', xing: '乾三连', like: '天、君、父、首、马、金玉' },
  兑: { img: '泽', de: '悦', xing: '兑上缺', like: '泽、少女、口、羊、喜悦' },
  离: { img: '火', de: '丽', xing: '离中虚', like: '火、日、电、中女、目、雉' },
  震: { img: '雷', de: '动', xing: '震仰盂', like: '雷、长男、足、龙、竹' },
  巽: { img: '风', de: '入', xing: '巽下断', like: '风、木、长女、股、鸡' },
  坎: { img: '水', de: '陷', xing: '坎中满', like: '水、月、雨、中男、耳、豕' },
  艮: { img: '山', de: '止', xing: '艮覆碗', like: '山、少男、手、狗、径路' },
  坤: { img: '地', de: '顺', xing: '坤六断', like: '地、母、腹、牛、布帛' },
}
const WANG = { 木: ['春', '秋'], 火: ['夏', '冬'], 金: ['秋', '夏'], 水: ['冬', '辰戌丑未月'], 土: ['辰戌丑未月', '春'] }
const EL_INFO = {
  木: { dir: '东', season: '春', nature: '曲直', desc: '木对应春天和东方，象征生发、伸展与向上。《尚书·洪范》概括为「木曰曲直」，意思是枝干能曲能伸。' },
  火: { dir: '南', season: '夏', nature: '炎上', desc: '火对应夏天和南方，象征温暖、光明与升腾。《尚书·洪范》概括为「火曰炎上」。' },
  土: { dir: '中', season: '四季月', nature: '稼穑', desc: '土居中央，寄旺于四季之末，象征承载、孕育与转化。《尚书·洪范》概括为「土爰稼穑」，指播种和收获都依赖土地。' },
  金: { dir: '西', season: '秋', nature: '从革', desc: '金对应秋天和西方，象征收敛、肃降与变革。《尚书·洪范》概括为「金曰从革」，指金属可以顺从而改变形状。' },
  水: { dir: '北', season: '冬', nature: '润下', desc: '水对应冬天和北方，象征滋润、下行与闭藏。《尚书·洪范》概括为「水曰润下」。' },
}
const GEN_WHY = { 木: '木可燃烧生火', 火: '火焚物成灰归土', 土: '金属蕴藏于土石之中', 金: '金气凝结而生水', 水: '水滋润草木生长' }
const CTL_WHY = { 木: '树根可以疏松、穿透土壤', 土: '土可以筑堤拦水', 水: '水可以灭火', 火: '火可以熔化金属', 金: '金属刀具可以砍伐树木' }

function relation(a, an, b, bn) {
  if (a === b) return an + '与' + bn + '同属' + a + '，两气比和。'
  if (gen(a) === b) return an + '属' + a + '，' + bn + '属' + b + '，' + a + '生' + b + '，是' + an + '生' + bn + '。'
  if (gen(b) === a) return an + '属' + a + '，' + bn + '属' + b + '，' + b + '生' + a + '，是' + bn + '生' + an + '。'
  if (ctl(a) === b) return an + '属' + a + '，' + bn + '属' + b + '，' + a + '克' + b + '，是' + an + '克' + bn + '。'
  return an + '属' + a + '，' + bn + '属' + b + '，' + b + '克' + a + '，是' + bn + '克' + an + '。'
}

const clip = (s, n = 110) => (s.length <= n ? s : s.slice(0, n - 1).replace(/[，、；：「]$/, '') + '…')

export function buildPages() {
  const D = load('data/classics.json')
  const notes = load('content/gua.json')
  const nayinNotes = load('content/nayin.json')
  const T = load('content/terms.json')
  const books = load('content/books.json')
  const pages = []
  const cat = (k) => CATS.find((c) => c.key === k)
  const add = (p) => {
    const c = cat(p.cat)
    const crumbs = [{ text: '首页', href: '/' }, { text: c.name, href: c.path }]
    if (p.path !== c.path) crumbs.push({ text: p.crumb, href: p.path })
    pages.push({ facts: [], sections: [], related: [], prev: null, next: null, glyph: null, ...p, crumbs: p.crumbs ?? crumbs, cta: CTA[p.cta], desc: clip(p.desc) })
  }
  const L = (text, href, note) => (note ? { text, href, note } : { text, href })

  // ---------- 术语链接 ----------
  const stem = Object.fromEntries(T.stems.map((s, i) => [s.c, { ...s, i, el: EL[D.stemElement[s.c]], yy: i % 2 ? '阴' : '阳', href: '/term/gan-' + s.slug + '/' }]))
  const branch = Object.fromEntries(T.branches.map((s, i) => [s.c, { ...s, i, el: EL[D.branchElement[s.c]], yy: i % 2 ? '阴' : '阳', href: '/term/zhi-' + s.slug + '/' }]))
  const god = Object.fromEntries(T.gods.map((s, i) => [s.c, { ...s, i, href: '/term/' + s.slug + '/' }]))
  const book = Object.fromEntries(books.map((b) => [b.slug, { ...b, href: '/books/' + b.slug + '/' }]))
  const sL = (c) => L(c + stem[c].el, stem[c].href)
  const bL = (c) => L(c + branch[c].el, branch[c].href)
  const gL = (c) => L(c, god[c].href)
  const eL = (e) => L('五行·' + e, '/term/wuxing-' + EL_SLUG[e] + '/')
  const kL = (k) => L('《' + book[k].name + '》导读', book[k].href)
  const WX = L('五行生克', '/term/wuxing/')
  const GAN = L('十天干', '/term/tiangan/')
  const ZHI = L('十二地支', '/term/dizhi/')
  const SHEN = L('十神', '/term/shishen/')
  const anyTerm = (k) => ({ tiangan: GAN, dizhi: ZHI, shishen: SHEN, wuxing: WX })[k] ?? L(T.gods.find((g) => g.slug === k).c, '/term/' + k + '/')

  // ---------- 六十四卦 ----------
  const tri = Object.fromEntries(D.trigrams.map((t) => [t.name, { ...t, ...TRI[t.name] }]))
  const G = D.hexagrams.map((h, i) => ({ ...h, note: notes[i], href: '/gua/' + notes[i].slug + '/' }))
  const byBin = Object.fromEntries(G.map((g) => [g.binary, g]))
  const hL = (g, note) => L(g.fullName, g.href, note)
  const triRow = (pos, t) => [pos, t.name + ' ' + t.symbol, t.img, t.de, t.element, String(t.num), t.dir]
  add({
    cat: 'gua', path: '/gua/', kind: 'index', crumb: '六十四卦', h1: '周易六十四卦',
    title: '周易六十四卦详解：卦辞、象辞原文与白话',
    desc: '按通行本卦序收录《周易》六十四卦，每卦列出卦辞与大象辞原文、白话解释、上下卦组成，以及《梅花易数》中的卦数与五行。',
    lead: '六十四卦由八个三爻卦两两相重而成。上经三十卦，从乾到离；下经三十四卦，从咸到未济。',
    sections: [
      { h: '上经三十卦', grid: G.slice(0, 30).map((g) => ({ ...hL(g, '第' + g.n + '卦'), glyph: g.binary })) },
      { h: '下经三十四卦', grid: G.slice(30).map((g) => ({ ...hL(g, '第' + g.n + '卦'), glyph: g.binary })) },
      { h: '八卦速查', table: { head: ['卦', '象', '卦德', '卦形', '五行', '先天数'], rows: D.trigrams.map((t) => [t.name + ' ' + t.symbol, TRI[t.name].img, TRI[t.name].de, TRI[t.name].xing, t.element, String(t.num)]) },
        src: '卦象、卦德据《周易·说卦》，五行与先天数据《梅花易数》。' },
    ],
    related: [kL('meihuayishu'), WX], cta: '/meihua',
  })
  G.forEach((g, i) => {
    const u = tri[g.upper], d = tri[g.lower]
    const prev = G[(i + 63) % 64], next = G[(i + 1) % 64]
    const cuo = byBin[[...g.binary].map((b) => (b === '1' ? '0' : '1')).join('')]
    const zong = byBin[[...g.binary].reverse().join('')]
    const hu = byBin[g.binary.slice(1, 4) + g.binary.slice(2, 5)]
    const rel = [hL(cuo, '错卦')]
    if (zong !== g) rel.push(hL(zong, '综卦'))
    if (hu !== g && hu !== cuo && hu !== zong) rel.push(hL(hu, '互卦'))
    const same = G.filter((x) => x.upper === g.upper && x !== g && !rel.some((r) => r.href === x.href)).slice(0, 3)
    same.forEach((x) => rel.push(hL(x, '上卦同为' + g.upper)))
    rel.push(kL('meihuayishu'), eL(u.element))
    if (d.element !== u.element) rel.push(eL(d.element))
    const comp = g.upper === g.lower
      ? g.fullName + '上下卦都是' + u.name + '，两' + u.img + '相重，卦德为' + u.de + '。'
      : g.fullName + '上卦为' + u.name + '（' + u.img + '，性' + u.de + '），下卦为' + d.name + '（' + d.img + '，性' + d.de + '），是' + u.img + '在上、' + d.img + '在下之象。'
    const wang = (t) => t.name + '属' + t.element + '，旺于' + WANG[t.element][0] + '，衰于' + WANG[t.element][1]
    add({
      cat: 'gua', path: g.href, kind: 'article', crumb: g.name + '卦', h1: g.name + '卦（' + g.fullName + '）',
      title: g.name + '卦详解：' + g.fullName + '卦辞、象辞原文与白话',
      desc: '《周易》第' + g.n + '卦' + g.fullName + '，' + g.upper + '上' + g.lower + '下。' + g.note.guaci,
      lead: '《周易》第 ' + g.n + ' 卦，属' + (g.n <= 30 ? '上经' : '下经') + '。' + comp,
      glyph: g.binary,
      facts: [['卦序', '第 ' + g.n + ' 卦'], ['上卦', u.name + '（' + u.img + '）'], ['下卦', d.name + '（' + d.img + '）'], ['上下卦五行', u.element + ' / ' + d.element]],
      sections: [
        { h: '卦辞', quote: g.guaci, src: '《周易·' + g.name + '》卦辞', paras: [g.note.guaci] },
        { h: '象辞', quote: '象曰：' + g.xiang, src: '《周易·' + g.name + '》大象传', paras: [g.note.xiang] },
        { h: '八卦组成', paras: [comp + (g.upper === g.lower ? u.name + '的卦形口诀是「' + u.xing + '」，常见取象有' + u.like + '。' : u.name + '常见取象有' + u.like + '；' + d.name + '常见取象有' + d.like + '。')],
          table: { head: ['位置', '经卦', '卦象', '卦德', '五行', '先天数', '后天方位'], rows: [triRow('上卦', u), triRow('下卦', d)] },
          src: '据《周易·说卦》与《梅花易数》卷一整理。' },
        { h: '《梅花易数》中的读法', paras: [
          '依《梅花易数》八宫所属五行，' + relation(u.element, '上卦', d.element, '下卦') + (g.upper === g.lower ? wang(u) + '。' : wang(u) + '；' + wang(d) + '。'),
          '该书以不动的一卦为体、有动爻的一卦为用，所以同一卦的体用关系要看动爻落在上卦还是下卦。' + (g.upper === g.lower && '乾坤'.includes(g.upper) ? '书中又说「乾坤无互，互其变卦」，遇到纯乾、纯坤时改从变卦取互。' : '去掉初爻和上爻，以中间四爻分成上下两个互卦，即下互' + byBin[hu.binary].lower + '、上互' + hu.upper + '，合起来相当于' + hu.fullName + '。'),
        ], src: '据旧题邵雍撰《梅花易数》整理。' },
      ],
      related: rel, prev: hL(prev), next: hL(next), cta: '/meihua',
    })
  })

  // ---------- 六十甲子 ----------
  const J = []
  D.nayin.forEach((ny) => ny.ganzhi.forEach((gz) => {
    const s = stem[gz[0]], b = branch[gz[1]], i = J.length
    J.push({ gz, s, b, ny, i, href: '/jiazi/' + s.slug + b.slug + '/' })
  }))
  if (J.length !== 60) throw new Error('六十甲子数量错误')
  const jL = (j, note) => L(j.gz, j.href, note)
  const xun = (k) => J.slice(k * 10, k * 10 + 10)
  add({
    cat: 'jiazi', path: '/jiazi/', kind: 'index', crumb: '六十甲子', h1: '六十甲子纳音表',
    title: '六十甲子纳音表：干支五行、阴阳对照',
    desc: '六十甲子完整对照表，从甲子到癸亥按六旬排列，每组干支列出纳音、天干地支五行与阴阳属性。',
    lead: '十天干与十二地支依次相配，阳干配阳支，阴干配阴支，六十次一轮回，称六十甲子。纳音是在干支本气之外，为每两组干支配上的另一种五行名目。',
    sections: [0, 1, 2, 3, 4, 5].map((k) => ({ h: xun(k)[0].gz + '旬', grid: xun(k).map((j) => jL(j, j.ny.name)) })),
    related: [GAN, ZHI, WX, kL('sanmingtonghui')], cta: '/bazi',
  })
  J.forEach((j) => {
    const { s, b, ny } = j
    const hid = D.hidden[b.c]
    const main = hid[0]
    const pair = J[j.i ^ 1]
    const years = [1924, 1984, 2044].map((y) => y + j.i).filter((y) => y <= 2043)
    const sameEl = D.nayin.filter((x) => x.element === ny.element && x !== ny).map((x) => J.find((y) => y.gz === x.ganzhi[0]))
    const head = J[j.i - (j.i % 10)]
    add({
      cat: 'jiazi', path: j.href, kind: 'article', crumb: j.gz, h1: j.gz + '：' + ny.name,
      title: j.gz + '纳音是什么？' + ny.name + '与' + j.gz + '的五行阴阳',
      desc: j.gz + '是六十甲子第' + (j.i + 1) + '位，纳音为' + ny.name + '。天干' + s.c + '属' + s.yy + s.el + '，地支' + b.c + '属' + b.yy + b.el + '。' + nayinNotes[ny.name],
      lead: j.gz + '是六十甲子中的第 ' + (j.i + 1) + ' 位，由天干' + s.c + '与地支' + b.c + '组成，纳音为' + ny.name + '。',
      facts: [['纳音', ny.name], ['天干', s.c + ' · ' + s.yy + s.el], ['地支', b.c + ' · ' + b.yy + b.el], ['所属旬', head.gz + '旬']],
      sections: [
        { h: '纳音：' + ny.name, paras: [ny.ganzhi.join('、') + '两组干支同属' + ny.name + '，纳音五行为' + ny.element + '。' + nayinNotes[ny.name], '纳音与干支本身的五行是两套系统。《三命通会》说纳音取象「借意而喻之，不可着意执泥」，阅读时当作古人的比拟即可。'], src: '纳音名目据《三命通会》卷一。' },
        { h: '五行与阴阳', table: { head: ['', '字', '阴阳', '五行'], rows: [['天干', s.c, s.yy, s.el], ['地支', b.c, b.yy, b.el], ['纳音', ny.name, '—', ny.element]] },
          paras: [relation(s.el, '天干', b.el, '地支') + s.desc, b.desc] },
        { h: '地支藏干', paras: [b.c + '中藏' + hid.join('、') + '，本气为' + main + '。若以' + s.c + '为日主来看这一柱，藏干对应的十神如下。'],
          table: { head: ['藏干', '五行', '对' + s.c + '而言'], rows: hid.map((h) => [h, stem[h].yy + stem[h].el, D.gods[s.c][h]]) } },
        { h: '纪年对照', paras: ['按干支纪年，' + years.join(' 年、') + ' 年为' + j.gz + '年。干支历法多以立春作为换年的界限。'] },
      ],
      related: [jL(pair, '同纳音'), sL(s.c), bL(b.c), gL(D.gods[s.c][main]), eL(ny.element), ...sameEl.slice(0, 4).map((x) => jL(x, x.ny.name)), kL('sanmingtonghui')],
      prev: jL(J[(j.i + 59) % 60]), next: jL(J[(j.i + 1) % 60]), cta: '/bazi',
    })
  })

  // ---------- 术语 ----------
  const stems = Object.values(stem), brs = Object.values(branch), gods = Object.values(god)
  const genLine = ELS.map((e) => e + '生' + gen(e)).join('，')
  const ctlLine = ['木', '土', '水', '火', '金'].map((e) => e + '克' + ctl(e)).join('，')
  add({
    cat: 'term', path: '/term/', kind: 'index', crumb: '术语词条', h1: '干支术语词条',
    title: '干支术语大全：十天干、十二地支、十神与五行生克',
    desc: '干支历法基础术语词条，收录十天干、十二地支、十神和五行生克，逐条解释含义、属性与相互关系。',
    lead: '读懂一张干支排盘，先要认识四组基础概念：五行、天干、地支和十神。',
    sections: [
      { h: '五行', grid: [WX, ...ELS.map(eL)] },
      { h: '十天干', grid: [GAN, ...stems.map((s) => ({ ...sL(s.c), note: s.yy + s.el }))] },
      { h: '十二地支', grid: [ZHI, ...brs.map((b) => ({ ...bL(b.c), note: b.yy + b.el }))] },
      { h: '十神', grid: [SHEN, ...gods.map((g) => ({ ...gL(g.c), note: g.rel }))] },
    ],
    related: [kL('yuanhaiziping'), kL('ditiansui'), L('六十甲子', '/jiazi/')], cta: '/bazi',
  })
  const term = (slug, name, p) => add({ cat: 'term', path: '/term/' + slug + '/', kind: 'term', crumb: name, h1: name, cta: '/bazi', ...p })
  term('wuxing', '五行生克', {
    title: '五行生克关系表：相生相克口诀与含义', desc: '五行相生：' + genLine + '。五行相克：' + ctlLine + '。附五行方位、季节与干支对照。',
    lead: '五行指木、火、土、金、水五种基本范畴。它们之间的相生与相克，是干支历法和传统术数共同的底层规则。',
    sections: [
      { h: '五行相生', paras: [genLine + '。相生表示一方对另一方的滋生和助长，五者首尾相接，循环不息。'], list: ELS.map((e) => e + '生' + gen(e) + '：' + GEN_WHY[e] + '。') },
      { h: '五行相克', paras: [ctlLine + '。相克表示约束和制衡。古书并不把克一概看成坏事，生得太过需要克来节制，两者配合才算平衡。'], list: ['木', '土', '水', '火', '金'].map((e) => e + '克' + ctl(e) + '：' + CTL_WHY[e] + '。') },
      { h: '五行对照表', table: { head: ['五行', '方位', '季节', '天干', '地支', '八卦'], rows: ELS.map((e) => [e, EL_INFO[e].dir, EL_INFO[e].season, stems.filter((s) => s.el === e).map((s) => s.c).join(''), brs.filter((b) => b.el === e).map((b) => b.c).join(''), D.trigrams.filter((t) => t.element === e).map((t) => t.name).join('')]) } },
    ],
    related: [...ELS.map(eL), SHEN, GAN, ZHI, kL('sanmingtonghui')],
  })
  ELS.forEach((e, i) => {
    const inf = EL_INFO[e], ss = stems.filter((s) => s.el === e), bb = brs.filter((b) => b.el === e)
    const nys = D.nayin.filter((x) => x.element === e)
    term('wuxing-' + EL_SLUG[e], '五行之' + e, {
      title: '五行属' + e + '：' + e + '的生克关系与对应干支', desc: inf.desc + genBy(e) + '生' + e + '，' + e + '生' + gen(e) + '，' + e + '克' + ctl(e) + '，' + ctlBy(e) + '克' + e + '。',
      lead: inf.desc,
      facts: [['方位', inf.dir], ['季节', inf.season], ['天干', ss.map((s) => s.c).join('、')], ['地支', bb.map((b) => b.c).join('、')]],
      sections: [
        { h: e + '的生克', table: { head: ['关系', '五行', '说明'], rows: [['生我者', genBy(e), GEN_WHY[genBy(e)]], ['我生者', gen(e), GEN_WHY[e]], ['我克者', ctl(e), CTL_WHY[e]], ['克我者', ctlBy(e), CTL_WHY[ctlBy(e)]]] } },
        { h: '对应的干支与卦', paras: ['天干中' + ss.map((s) => s.c).join('、') + '属' + e + '，地支中' + bb.map((b) => b.c).join('、') + '属' + e + '。八卦中' + D.trigrams.filter((t) => t.element === e).map((t) => t.name).join('、') + '属' + e + '，旺于' + WANG[e][0] + '。'] },
        { h: '属' + e + '的纳音', grid: nys.map((x) => L(x.name, J.find((j) => j.gz === x.ganzhi[0]).href, x.ganzhi.join(' '))) },
      ],
      related: [WX, ...ss.map((s) => sL(s.c)), ...bb.map((b) => bL(b.c)), eL(genBy(e)), eL(ctl(e))],
      prev: eL(ELS[(i + 4) % 5]), next: eL(ELS[(i + 1) % 5]),
    })
  })
  const partner = (list, c) => list.find((p) => p.includes(c)).find((x) => x !== c)
  term('tiangan', '十天干', {
    title: '十天干：甲乙丙丁戊己庚辛壬癸的五行与阴阳', desc: '十天干依次为甲、乙、丙、丁、戊、己、庚、辛、壬、癸。本页列出各天干的阴阳、五行、方位与五合关系。',
    lead: '十天干是甲、乙、丙、丁、戊、己、庚、辛、壬、癸十个符号，早在殷商时期就已用于纪日。奇数位为阳，偶数位为阴，两两分属五行。',
    sections: [
      { h: '十天干一览', table: { head: ['序', '天干', '阴阳', '五行', '方位', '相合'], rows: stems.map((s) => [String(s.i + 1), s.c, s.yy, s.el, EL_INFO[s.el].dir, partner(D.relations.he, s.c)]) } },
      { h: '天干五合', paras: ['甲己、乙庚、丙辛、丁壬、戊癸两两相合，每组都是一位阳干与相隔五位的阴干相配。相合之后是否论化，各家条件不一。'] },
      { h: '分条阅读', grid: stems.map((s) => sL(s.c)) },
    ],
    related: [ZHI, SHEN, WX, kL('ditiansui')],
  })
  stems.forEach((s) => {
    const he = partner(D.relations.he, s.c)
    term('gan-' + s.slug, s.c + s.el, {
      title: '天干' + s.c + '（' + s.c + s.el + '）是什么意思？五行属性与十神对照', desc: s.desc + s.note,
      lead: s.desc,
      facts: [['序位', '第 ' + (s.i + 1) + ' 位'], ['阴阳', s.yy], ['五行', s.el], ['相合', s.c + he + '合']],
      sections: [
        { h: '古书中的' + s.c + s.el, quote: s.quote, src: '《滴天髓·天干》', paras: [s.note] },
        { h: '以' + s.c + '为日主的十神', table: { head: ['天干', '十神', '天干', '十神'], rows: [0, 1, 2, 3, 4].map((k) => { const a = stems[k * 2].c, b = stems[k * 2 + 1].c; return [a, D.gods[s.c][a], b, D.gods[s.c][b]] }) } },
        { h: '含' + s.c + '的干支', grid: J.filter((j) => j.s === s).map((j) => jL(j, j.ny.name)) },
      ],
      related: [GAN, sL(he), eL(s.el), ...brs.filter((b) => D.hidden[b.c][0] === s.c).map((b) => bL(b.c)), kL('qiongtongbaojian')],
      prev: sL(stems[(s.i + 9) % 10].c), next: sL(stems[(s.i + 1) % 10].c),
    })
  })
  term('dizhi', '十二地支', {
    title: '十二地支：五行、生肖、月份与时辰对照表', desc: '十二地支为子丑寅卯辰巳午未申酉戌亥。本页列出各地支的阴阳五行、生肖、月份、时辰、藏干及六合三合六冲。',
    lead: '十二地支是子、丑、寅、卯、辰、巳、午、未、申、酉、戌、亥，用来纪月、纪时，也表示方位。与天干相配便构成六十甲子。',
    sections: [
      { h: '十二地支一览', table: { head: ['地支', '属性', '生肖', '月建', '时辰', '藏干'], rows: brs.map((b) => [b.c, b.yy + b.el, b.zodiac, b.month, b.hour, D.hidden[b.c].join('')]) } },
      { h: '合与冲', list: ['六合：' + D.relations.liuhe.map((p) => p.join('')).join('、'), '三合：' + D.relations.sanhe.map((p) => p.join('')).join('、'), '三会：' + D.relations.sanhui.map((p) => p.join('')).join('、'), '六冲：' + D.relations.chong.map((p) => p.join('')).join('、')] },
      { h: '分条阅读', grid: brs.map((b) => bL(b.c)) },
    ],
    related: [GAN, WX, SHEN, kL('ditiansui')],
  })
  brs.forEach((b) => {
    const R = D.relations, he = partner(R.liuhe, b.c), ch = partner(R.chong, b.c)
    const san = R.sanhe.find((p) => p.includes(b.c)), hui = R.sanhui.find((p) => p.includes(b.c))
    const grp = '子午卯酉'.includes(b.c) ? '四正（四仲）' : '寅申巳亥'.includes(b.c) ? '四生（四孟）' : '四库（四季）'
    term('zhi-' + b.slug, b.c + b.el, {
      title: '地支' + b.c + '（' + b.c + b.el + '）是什么意思？藏干、时辰与合冲', desc: '地支' + b.c + '属' + b.yy + b.el + '，生肖为' + b.zodiac + '，对应' + b.month + '和' + b.hour + '。' + b.desc,
      lead: b.desc,
      facts: [['属性', b.yy + b.el], ['生肖', b.zodiac], ['月建', b.month], ['时辰', b.hour]],
      sections: [
        { h: '基本属性', paras: [b.c + '排在十二地支第 ' + (b.i + 1) + ' 位，按序属' + b.yy + '，五行属' + b.el + '，方位在' + b.dir + '，归入' + grp + '。' + ('子卯巳午'.includes(b.c) ? '就藏干本气而言，' + b.c + '中的' + D.hidden[b.c][0] + '属' + stem[D.hidden[b.c][0]].yy + '，所以论十神时的阴阳与按序划分的阴阳不同。' : '')] },
        { h: '藏干', table: { head: ['藏干', '属性', '地位'], rows: D.hidden[b.c].map((h, k) => [h, stem[h].yy + stem[h].el, ['本气', '中气', '余气'][k]]) } },
        { h: '合冲关系', table: { head: ['关系', '地支'], rows: [['六合', b.c + he], ['三合', san.join('')], ['三会', hui.join('')], ['六冲', b.c + ch]] } },
        { h: '含' + b.c + '的干支', grid: J.filter((j) => j.b === b).map((j) => jL(j, j.ny.name)) },
      ],
      related: [ZHI, ...D.hidden[b.c].map(sL), { ...bL(he), note: '六合' }, { ...bL(ch), note: '相冲' }, eL(b.el)],
      prev: bL(brs[(b.i + 11) % 12].c), next: bL(brs[(b.i + 1) % 12].c),
    })
  })
  term('shishen', '十神', {
    title: '十神是什么？八字十神含义与对照表', desc: '十神以日干为中心，按五行生克和阴阳异同分为比肩、劫财、食神、伤官、偏财、正财、七杀、正官、偏印、正印。',
    lead: '十神是子平法描述干支关系的一套名称。以出生日的天干为「我」，其他天干依生克分成五类，再按阴阳同异各分两种，合为十神。',
    sections: [
      { h: '十神的由来', table: { head: ['十神', '关系', '判定'], rows: gods.map((g) => [g.c, g.rel, g.def]) } },
      { h: '十神对照表', paras: ['下表每一行是日主，每一列是所遇到的天干。'], table: { head: ['日主', ...stems.map((s) => s.c)], rows: stems.map((s) => [s.c, ...stems.map((o) => D.gods[s.c][o.c])]) } },
      { h: '分条阅读', grid: gods.map((g) => gL(g.c)) },
    ],
    related: [WX, GAN, kL('yuanhaiziping'), kL('zipingzhenquan')],
  })
  gods.forEach((g) => {
    const mate = gods[g.i ^ 1]
    term(g.slug, g.c, {
      title: '十神之' + g.c + '是什么意思？' + g.c + '的含义与查法', desc: g.c + '是十神之一，指' + g.def + '的天干。' + g.desc,
      lead: g.c + '是十神之一，指' + g.def + '的那一位，属于「' + g.rel + '」一类。',
      facts: [['类别', g.rel], ['阴阳', g.i % 2 ? '与日主相异' : '与日主相同'], ['同类', mate.c]],
      sections: [
        { h: '含义', paras: [g.desc, '十神只描述某一干与日主之间的关系。古书讨论' + g.c + '时，总要结合月令、旺衰和全局配置，单看一个名称得不出结论。'] },
        { h: '各日主的' + g.c, table: { head: ['日主', g.c, '日主', g.c], rows: [0, 1, 2, 3, 4].map((k) => [stems[k], stems[k + 5]].flatMap((s) => [s.c, stems.find((o) => D.gods[s.c][o.c] === g.c).c])) } },
      ],
      related: [SHEN, gL(mate.c), WX, kL('yuanhaiziping'), kL('zipingzhenquan')],
      prev: gL(gods[(g.i + 9) % 10].c), next: gL(gods[(g.i + 1) % 10].c),
    })
  })

  // ---------- 古籍 ----------
  const B = Object.values(book)
  add({
    cat: 'books', path: '/books/', kind: 'index', crumb: '古籍导读', h1: '古籍导读',
    title: '子平与易占古籍导读：滴天髓、渊海子平、子平真诠等八种',
    desc: '八部传统术数古籍的入门导读，包括滴天髓、渊海子平、子平真诠、穷通宝鉴、三命通会、增删卜易、卜筮正宗、梅花易数，介绍成书背景、篇章结构与读法。',
    lead: '这里为八部常见的子平与易占古籍各写一篇导读，介绍作者、体例、主要篇章和阅读次序。',
    sections: [['子平典籍', '子平'], ['易占典籍', '易占']].map(([h, c]) => ({ h, cards: B.filter((b) => b.cat === c).map((b) => L('《' + b.name + '》', b.href, b.lead)) })),
    related: [SHEN, WX, L('六十四卦', '/gua/')], cta: '/bazi',
  })
  // 旧说摘录默认全部收录，并带上类别键，页面在浏览器中按后台「内容显示控制」实时过滤。
  // SEO_HIDE_CONTENT 仍可在构建期预先去掉某些类别（这些条目不会写入静态页，后台改为显示也无法恢复）。
  const hide = (process.env.SEO_HIDE_CONTENT ?? '').split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
  for (const k of hide) if (!D.supplement.categories.includes(k)) throw new Error('SEO_HIDE_CONTENT 含未知类别 ' + k)
  const extra = (slug) => {
    const dl = (D.supplement.books[slug] ?? []).filter((x) => !x.categories.some((c) => hide.includes(c))).map((x) => [x.title, x.text, x.categories])
    return dl.length ? [{ h: '旧说摘录', excerpt: true, dl, src: '摘自《' + book[slug].name + '》，保留古籍原貌，仅供文献参考。' }] : []
  }
  B.forEach((b, i) => add({
    cat: 'books', path: b.href, kind: 'book', crumb: b.name, h1: '《' + b.name + '》导读', bookName: b.name,
    title: '《' + b.name + '》简介与目录导读', desc: b.lead + b.intro[0],
    lead: b.lead,
    facts: [['类别', b.cat === '子平' ? '子平典籍' : '易占典籍'], ['成书', b.era]],
    sections: [
      { h: '内容简介', paras: b.intro, ...(b.quote ? { quote: b.quote, src: '《' + b.name + '》' } : {}) },
      { h: '目录导读', dl: b.toc, src: '各版分卷与篇名略有出入，此处按内容大类归纳。' },
      ...extra(b.slug),
      { h: '阅读建议', paras: [b.read] },
    ],
    related: [...b.rel.map(kL), ...b.terms.map(anyTerm), ...(b.cat === '易占' ? [L('六十四卦', '/gua/')] : [L('六十甲子', '/jiazi/')])],
    prev: kL(B[(i + 7) % 8].slug), next: kL(B[(i + 1) % 8].slug), cta: b.cta,
  }))
  // ---------- 紫微斗数 ----------
  ziweiPages(add, L)
  const booksIndex = pages.find((x) => x.path === '/books/')
  booksIndex.sections.push({ h: '紫微斗数', cards: [
    L('紫微斗数入门', '/books/ziwei/', '介绍紫微命盘的基本结构、十四主星、十二宫与四化，供传统文化学习与休闲阅读。'),
    L('《紫微斗数全书》导读', '/books/ziweidoushuquanshu/', '紫微斗数的主要传世典籍，介绍内容结构、主要篇章与阅读次序，并附旧说摘录。'),
  ] })

  return pages
}
