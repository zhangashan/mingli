/**
 * 六爻接口文本清洗：去掉夹在展示文字里的规则编号，并收拾残留的标点。
 * 编号仅在内部字段中保留，用于 key 与匹配。
 */

const M = '\u0000'
const DASH = '[-_‐‑–—－]'
// LY 前缀 + 若干「-」「_」连接的字母数字段；连同「/012」「~012」这类省略写法
const ID = 'LY' + DASH + '[A-Za-z0-9*]+(?:' + DASH + '[A-Za-z0-9*]+)*' + DASH + '?'
const ID_RE = new RegExp('(^|[^A-Za-z0-9])((?:' + ID + ')(?:\\s*[/~～至]\\s*\\d{2,4}(?![A-Za-z0-9爻个日月年]))*)', 'g')
const LOWER_ID_RE = /(^|[^A-Za-z0-9])(ly[-_][a-z0-9]+(?:[-_][a-z0-9]+)*[-_]\d+)/g
const OTHER_ID_RE = /(^|[^A-Za-z0-9\-_])((?:gs|num|zp)-\d{1,3})(?![A-Za-z0-9]|-\w)/g
// 省去前缀的「B2A-001」
const SHORT_ID_RE = /(^|[^A-Za-z0-9\-_])(B[23][A-D]\d?-\d{3})(?![A-Za-z0-9]|-\w)/g
const PROBE = /LY|ly[-_]|(?:gs|num|zp)-\d|B[23][A-D]\d?-/i

const SEP = '[、，,/／;；|｜]'
const WRAP = '\\s、，,/／;；:：|｜和与及或\\-'

export function stripRuleIds(input: string): string {
  if (!input) return input
  let s = input
  if (PROBE.test(input)) for (const re of [ID_RE, LOWER_ID_RE, OTHER_ID_RE, SHORT_ID_RE]) s = s.replace(re, '$1' + M)
  // 原文摘录末尾截断留下的顿号
  if (!s.includes(M)) return /、\s*$/.test(input) ? input.replace(/[、\s]+$/, '') : input
  // 只删除空括号，「（甲）」「（乙）」这类有内容的括号原样保留

  // 编号前的引导词与编号自身的引号
  s = s.replace(/(?:规则编号|条目编号|编号|ruleId|ID)\s*[:：为是]?\s*\u0000/gi, M)
  s = s.replace(/[\x60"'“‘「]\s*\u0000\s*[\x60"'”’」]/g, M)
  // 连续多个编号并成一个
  s = s.replace(new RegExp(M + '(?:\\s*(?:' + SEP + '|~|～|—|和|与|及|或|以及)?\\s*' + M + ')+', 'g'), M)

  // 只剩编号的括号（含「（见 …）」「(参见…)」）
  for (const [o, c] of [['（', '）'], ['\\(', '\\)'], ['【', '】'], ['\\[', '\\]']]) {
    s = s.replace(new RegExp('[ \\t]*' + o + '(?:[' + WRAP + ']|参见|详见|另见|参看|参阅|见|如|等|规则|条目|条文)*' + M + '(?:[' + WRAP + ']|等|规则|条目|条文)*' + c, 'g'), '')
    s = s.replace(new RegExp('(' + o + ')\\s*' + M + '\\s*(?:' + SEP + '|[:：])?\\s*', 'g'), '$1')
    s = s.replace(new RegExp('\\s*(?:' + SEP + ')?\\s*' + M + '\\s*(' + c + ')', 'g'), '$1')
  }

  // 列表中的编号：两侧都有分隔符留一个，句首句尾的连分隔符一起去掉
  s = s.replace(new RegExp('(' + SEP + ')[ \\t]*' + M + '[ \\t]*' + SEP, 'g'), '$1')
  s = s.replace(new RegExp('(^|[\\n。！？!?：:])[ \\t]*' + M + '[ \\t]*(?:' + SEP + '|[。．.:：])?[ \\t]*', 'gm'), '$1')
  s = s.replace(new RegExp('[ \\t]*(?:' + SEP + ')?[ \\t]*' + M + '[ \\t]*(?=$|[\\n。！？!?])', 'gm'), '')
  s = s.replace(/\u0000[ \t]*、/g, M)

  // 「与编号相近」这类编号充当宾语的句子补一个中性词
  s = s.replace(/([与和跟同据见照比])[ \t]*\u0000[ \t]*(?=相近|相似|相同|同义|同属|同类|相反|不同|相左|一致|矛盾|冲突|对照|把|将|一条|条|的|所示|$|[，,。；;）)])/g, '$1相关条文')
  s = s.replace(/相关条文(一条|条)/g, '相关条文')
  s = s.replace(/(本文件)[ \t]*\u0000/g, '相关条文')
  s = s.replace(/[ \t]*\u0000[ \t]*/g, '')

  s = s.replace(/[（(【\[]\s*[）)】\]]/g, '')
    .replace(/([、，,；;])\s*[、，,；;]+/g, '$1')
    .replace(/[、，,；;]+(?=[。！？）)])/g, '')
    .replace(/([：:])[；;，,。]+(?=\s*$)/g, '')
    .replace(/^[、，,；;。：:\s]+|[、，,；;：:\s]+$/g, '')
  // 清掉只剩列表符的空行
  if (/\n/.test(s) || /^[-*•·]/.test(s)) s = s.split('\n').filter((l) => !/^\s*(?:[-*•·]|\d+[.、)])?\s*[、，,;；。.]*\s*$/.test(l)).join('\n')
  return /[\p{Script=Han}A-Za-z0-9]/u.test(s) ? s : ''
}

/** 内部标识与用户原话不清洗 */
const KEEP = new Set(['ruleId', 'ruleIds', 'relatedTo', 'id', 'ids', 'key', 'code', 'question'])
// 与编号数组逐位对应，清洗后为空也要占位
const ALIGNED = new Set(['relatedTitles', 'ruleTitles'])

export function sanitizeLiuyao<V>(value: V): V {
  return clean(value) as V
}
function clean(v: unknown): unknown {
  if (typeof v === 'string') return stripRuleIds(v)
  if (Array.isArray(v)) {
    const out: unknown[] = []
    for (const x of v) {
      const y = clean(x)
      if (typeof x === 'string' && x && y === '') continue
      out.push(y)
    }
    return out
  }
  if (v && typeof v === 'object') {
    const out: Record<string, unknown> = {}
    for (const [k, x] of Object.entries(v)) out[k] = KEEP.has(k) ? x : ALIGNED.has(k) && Array.isArray(x) ? x.map(clean) : clean(x)
    return out
  }
  return v
}
