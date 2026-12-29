/** 全站书名规范化：统一为「《书名》（附注）」 */
export interface BookTitle {
  /** 不含书名号与附注的书名；为空时表示没有书名 */
  name: string
  /** 括号内的附注，多段以「、」连接 */
  note: string
  /** 规范化后的展示文字；无书名时为空串 */
  text: string
}

const GROUP = /(?:《\s*)+[^《》]*(?:\s*》)+(?:\s*[（(][^（）()]*[）)])*/g
const NOTE = /[（(]([^（）()]*)[）)]/g

function parseOne(raw: string): { name: string; notes: string[] } {
  const notes: string[] = []
  let s = raw.replace(NOTE, (_, n: string) => {
    const v = n.replace(/[《》〈〉]/g, '').trim()
    if (v && !notes.includes(v)) notes.push(v)
    return ''
  })
  s = s.replace(/[《》〈〉（）()]/g, '').trim()
  return { name: s, notes }
}

const wrap = (name: string, notes: string[]) => (name ? '《' + name + '》' + (notes.length ? '（' + notes.join('、') + '）' : '') : '')

/** 单个书名：「X」「《X》」「《《X》》」「X（Y）」「《X（Y）」「《X》（Y）」都归为《X》（Y） */
export function normalizeBookTitle(raw: string | null | undefined, fallback = ''): BookTitle {
  const s = (raw ?? '').trim()
  // 多本书并列
  if (s.includes('》') && (s.match(GROUP) ?? []).length > 1) {
    const first = normalizeBookTitle((s.match(GROUP) ?? [])[0])
    return { ...first, text: formatSourceText(s) }
  }
  const { name, notes } = parseOne(s)
  if (!name) return fallback ? normalizeBookTitle(fallback) : { name: '', note: '', text: '' }
  return { name, note: notes.join('、'), text: wrap(name, notes) }
}

export const formatBookTitle = (raw: string | null | undefined, fallback = '') => normalizeBookTitle(raw, fallback).text


/**
 * 出处字段：可以是单个书名，也可以是多本书或夹带说明的文字。
 * 不含书名号的自由文字原样保留。
 */
export function formatSourceText(raw: string | null | undefined): string {
  const s = (raw ?? '').trim()
  if (!s) return ''
  if (!/[《》]/.test(s)) return s
  return s.replace(GROUP, (g) => { const p = parseOne(g); return wrap(p.name, p.notes) })
    // 残留的不配对书名号
    .replace(/《[^《》]*》|[《》]/g, (m) => (m.length > 1 ? m : ''))
    .replace(/^[、，,\s]+|[、，,\s]+$/g, '')
}

/** 现代著作：后端只给出处，不返回原文 */
export const MODERN_BOOK = '不知名著作'
export const isModernSource = (...parts: (string | null | undefined)[]) => parts.some((p) => (p ?? '').includes(MODERN_BOOK))
export const HIDDEN_QUOTE_NOTE = '（原文不予展示）'
export const HIDDEN_QUOTE_TEXT = '出处：' + MODERN_BOOK + HIDDEN_QUOTE_NOTE
