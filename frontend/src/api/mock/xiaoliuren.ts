import type * as T from '../types'
import fixtures from './xiaoliuren.json'

const data = fixtures as unknown as { meta: T.XlrMeta; results: Record<string, T.XlrResult> }

export const mockXlrMeta = (): T.XlrMeta => data.meta

export function mockXlrDivine(req: T.XlrRequest): T.XlrResult {
  const key = req.mode === 'FATE' ? 'FATE_NATAL' : req.mode === 'QUICK' ? 'QUICK' : req.topic || 'GENERAL'
  const base = data.results[key] ?? data.results.GENERAL
  const mode = data.meta.modes.find((m) => m.id === req.mode)
  const topic = data.meta.topics.find((t) => t.id === req.topic)
  return {
    ...base,
    mode: req.mode,
    modeName: mode?.name ?? base.modeName,
    topicName: data.results[key] ? base.topicName : (topic?.name ?? base.topicName),
    question: req.question ?? null,
    notes: ['演示模式：展示的是《小六壬马前课》示例盘，切换到真实后端可按输入推算。', ...base.notes],
  }
}

export function mockXlrStrokes(text: string): T.XlrStrokes {
  const known: Record<string, number> = { 吉: 6, 大: 3, 李: 7, 小: 3, 龙: 5, 福: 13, 安: 6 }
  return { text, strokes: [...text].map((c) => known[c] ?? 0) }
}
