import { ensureGuestSession, request } from './http'
import type { PassOptions } from './index'
import type { BirthInput, Chart, ChartOptions, Citation, PillarKey } from './types'

export interface HepanPartyInput {
  profileId: number | null
  birth: BirthInput | null
  options: ChartOptions | null
}
export interface HepanRequest {
  partyA: HepanPartyInput
  partyB: HepanPartyInput
}
export type HepanSide = 'A' | 'B'
export interface HepanParty {
  side: HepanSide
  label: string
  profileId: number | null
  profileName: string | null
  chart: Chart
}
export interface HepanLink {
  type: string
  members: { side: HepanSide; position: PillarKey; value: string }[]
}
export interface HepanItem {
  type: string
  title: string
  facts: string[]
  links: HepanLink[]
  /** false 表示规则库无依据，仅列事实 */
  sourced: boolean
  conclusion: string | null
  plainText: string | null
  ruleIds: string[]
  citations: Citation[]
  note: string | null
}
export type HepanSectionKey = 'DAY_MASTER' | 'RELATIONS' | 'TEN_GODS' | 'TIAO_HOU' | 'USEFUL_GOD' | 'PALACE' | 'SUPPLEMENT'
export interface HepanSection {
  key: HepanSectionKey
  title: string
  intro: string
  items: HepanItem[]
  emptyText: string | null
}
export interface HepanResult {
  ruleSetVersion: string
  partyA: HepanParty
  partyB: HepanParty
  sections: HepanSection[]
  notices: string[]
}

export const hepanApi = {
  /** 不带 pass 为新提交，扣 1 次；带同一组的 pass 为续看。 */
  async compare(data: HepanRequest, pass: PassOptions = {}): Promise<HepanResult> {
    await ensureGuestSession()
    return request<HepanResult>({ method: 'POST', url: '/readings/hepan', data, ...pass })
  },
}
