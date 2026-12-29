// 从 backend/src/main/resources/rules 抽取公版古籍原文与基础对照表，生成 data/classics.json。
// 只取卦名、卦象、卦辞、大象辞、纳音表、干支五行、藏干、十神与干支关系；不取任何现代著作内容。
// 用法：node seo/extract.mjs [--check]
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const rules = path.resolve(here, '../../backend/src/main/resources/rules')
const out = path.join(here, 'data/classics.json')
const readLf = (f) => fs.readFileSync(f, 'utf8').replace(/\r\n/g, '\n')
const text = (f) => readLf(path.join(rules, f))
const json = (f) => JSON.parse(text(f))

// 原文件以「．」断句，这里统一为逗号与句号；个别卦辞省去了与卦名重合的首字，按通行本补回。
function punct(s) {
  const t = s.trim().replace(/[．。]+$/, '').replace(/[．。]/g, '，')
  return t + '。'
}
const GUACI_FIX = {
  1: '元亨利贞。',
  10: '履虎尾，不咥人，亨。',
  12: '否之匪人，不利君子贞，大往小来。',
  13: '同人于野，亨，利涉大川，利君子贞。',
  32: '亨，无咎，利贞，利有攸往。',
  49: '巳日乃孚，元亨，利贞，悔亡。',
  52: '艮其背，不获其身，行其庭，不见其人，无咎。',
  54: '征凶，无攸利。',
  61: '中孚，豚鱼吉，利涉大川，利贞。',
}
const XIANG_FIX = {
  1: '天行健，君子以自强不息。',
  21: '雷电，噬嗑，先王以明罚敕法。',
}

export function extract() {
  const lines = text('meihua/sources/卦辞.txt').split(/\r?\n/).map((l) => l.replace(/\f/g, '').trim())
  const xiang = []
  for (let i = 0; i < lines.length; i++) {
    if (!/^《?象》?曰/.test(lines[i])) continue
    let s = lines[i]
    while (lines[i + 1] && !/[．。]$/.test(s) && !/^(初|《|彖)/.test(lines[i + 1]) && lines[i + 1].length > 3) s += lines[++i]
    xiang.push(s.replace(/^《?象》?曰[．：:]/, ''))
  }
  const dict = Object.values(json('meihua/rules/dict/hexagrams_64.json').hexagrams).sort((a, b) => a.kingWenNumber - b.kingWenNumber)
  if (dict.length !== 64 || xiang.length !== 64) throw new Error('六十四卦数据不完整')
  const hexagrams = dict.map((h, i) => ({
    n: h.kingWenNumber,
    name: h.name,
    fullName: h.fullName,
    upper: h.upperTrigram.name,
    lower: h.lowerTrigram.name,
    binary: h.binary,
    guaci: GUACI_FIX[h.kingWenNumber] ?? punct(h.guaci),
    xiang: XIANG_FIX[h.kingWenNumber] ?? punct(xiang[i]),
  }))
  const trigrams = json('meihua/rules/dict/trigrams_8.json').trigrams.map((t) => ({
    num: t.number, name: t.name, symbol: t.symbol, binary: t.binary, element: t.elementName, dir: t.houtianDirection,
  }))
  const gods = json('tables/ten-gods.json')
  const rel = json('tables/relations.json')
  const hidden = json('tables/hidden-stems.json')
  const fixGod = (g) => (g === '七煞' ? '七杀' : g)
  return {
    hexagrams,
    trigrams,
    nayin: json('sanming/rules/tables/nayin.json').map((x) => ({ name: x.name, element: x.elementName, ganzhi: x.ganZhi })),
    stemElement: gods.elements,
    branchElement: gods.branchElements,
    gods: Object.fromEntries(Object.entries(gods.table).map(([k, v]) => [k, Object.fromEntries(Object.entries(v).map(([a, b]) => [a, fixGod(b)]))])),
    hidden: Object.fromEntries(Object.entries(hidden).map(([k, v]) => [k, v.map((x) => x.gan)])),
    relations: { he: rel.HE, liuhe: rel.LIUHE, sanhe: rel.SANHE, sanhui: rel.SANHUI, chong: rel.CHONG },
    supplement: supplement(),
  }
}

// 古籍导读页附带的旧说摘录，按标题从 rules/content 选取。
const SUPPLEMENT = {
  yuanhaiziping: ['bazi', ['日德', '日贵', '魁罡', '时上金神', '小儿有关无煞', '旧说男重见']],
  sanmingtonghui: ['sanming', ['天乙贵人', '驿马', '将星', '华盖', '小儿九岁关', '木被金伤']],
  qiongtongbaojian: ['qiongtong', ['木局无庚主鳏独僧道', '庚多无丁主残疾']],
  meihuayishu: ['meihua', ['乾卦秋占生贵子', '乾卦夏占家宅']],
  zengshanbuyi: ['liuyao', ['六合占胎产', '勾陈鬼克世']],
  bushizhengzong: ['liuyao', ['天喜吉星', '兄弟持世好赌']],
}
function supplement() {
  const categories = json('content/categories.json').categories.map((c) => c.key)
  const books = {}
  for (const [slug, [file, titles]] of Object.entries(SUPPLEMENT)) {
    const all = json('content/' + file + '.json')
    books[slug] = titles.map((t) => {
      const r = all.find((x) => x.title === t && !x.modern)
      if (!r) throw new Error('旧说摘录不存在：' + t)
      return { title: r.title, text: r.text, categories: r.contentCategories }
    })
  }
  return { categories, books }
}

const serialize = () => JSON.stringify(extract(), null, 1) + '\n'
/** 比较时忽略 CRLF 与 LF 的差异。 */
export const classicsInSync = () => readLf(out) === serialize()

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  if (process.argv.includes('--check')) {
    if (!classicsInSync()) { console.error('classics.json 与后端规则资源不一致，请运行 npm run seo:extract'); process.exit(1) }
    console.log('classics.json 与后端规则资源一致')
  } else {
    fs.mkdirSync(path.dirname(out), { recursive: true })
    fs.writeFileSync(out, serialize())
    console.log('已写入 ' + out)
  }
}
