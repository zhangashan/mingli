import { download, request } from './http'
import type { PassOptions } from './index'
import type { BirthInput, Chart, ChartOptions, Report } from './types'

export interface DeepReportRequest {
  profileId: number | null
  birth: BirthInput
  options: ChartOptions
  name: string | null
  hideName: boolean
  targetYear: number
  decadeIndex: number | null
  includeSanming: boolean
}
export interface DeepReportChapter { key: string; title: string; parts: { title: string; report: Report }[] }
export interface DeepReport {
  title: string
  profileName: string | null
  nameHidden: boolean
  targetYear: number
  decadeIndex: number | null
  includeSanming: boolean
  ruleSetVersion: string
  chart: Chart
  chapters: DeepReportChapter[]
  disclaimer: string
}
export interface DeepReportQuote { enabled: boolean; cost: number; remaining: number; freeUntil: string | null; freeHours: number }
export interface DeepReportFile { blob: Blob; filename: string; charged: number; freeUntil: string | null }

const BASE = '/readings/deep-report'
/** 后端默认 30 秒超时，前端留出余量以收到后端的错误说明 */
const TIMEOUT = 45_000

export const deepReportApi = {
  preview: (data: DeepReportRequest, pass: PassOptions = {}) =>
    request<DeepReport>({ method: 'POST', url: BASE + '/preview', data, timeout: TIMEOUT, ...pass }),
  quote: (data: DeepReportRequest) => request<DeepReportQuote>({ method: 'POST', url: BASE + '/quote', data, silent: true }),
  pdf: (data: DeepReportRequest, pass: PassOptions = {}) =>
    download<DeepReportFile>({ method: 'POST', url: BASE + '/pdf', data, timeout: TIMEOUT, ...pass }, (blob, h) => ({
      blob,
      filename: /filename="([\w.-]+)"/.exec(String(h['content-disposition'] ?? ''))?.[1] ?? 'zhiwei-bazi-report.pdf',
      charged: Number(h['x-report-charged'] ?? 0) || 0,
      freeUntil: typeof h['x-report-free-until'] === 'string' ? h['x-report-free-until'] : null,
    })),
}
