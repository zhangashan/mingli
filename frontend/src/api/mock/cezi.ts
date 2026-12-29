import type { CeziMeta, CeziResult } from '../cezi'
import data from './meihua/cezi.json'
import { MeihuaMockError } from './meihua'

/** 开发环境 Mock：测字需要完整字表，这里只备「清」字各专题的真实样例。 */
export const mockCeziMeta = () => data.meta as CeziMeta
export function mockCeziDivine(body: { text?: string; topic?: string }): CeziResult {
  if (body.text !== '清') throw new MeihuaMockError(40001, '开发 Mock 只提供「清」字样例，其他字请连接后端')
  const all = data.results as unknown as Record<string, CeziResult>
  return all[body.topic ?? 'GENERAL'] ?? all.GENERAL
}
