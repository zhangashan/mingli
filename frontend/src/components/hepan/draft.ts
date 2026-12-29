import type { BirthInput, ChartOptions, Gender } from '@/api'
import type { HepanPartyInput } from '@/api/hepan'
import { defaultBirth, defaultOptions, normalizeBirth, normalizeOptions, validateBirth, validateOptions } from '@/utils/bazi'

export interface PartyDraft {
  mode: 'input' | 'profile'
  profileId: number | null
  /** 不预选性别 */
  gender: Gender | null
  birth: BirthInput
  options: ChartOptions
}

export const emptyDraft = (): PartyDraft => ({ mode: 'input', profileId: null, gender: null, birth: defaultBirth(), options: defaultOptions() })

export function fromInput(i: HepanPartyInput): PartyDraft {
  if (!i.birth) return { ...emptyDraft(), mode: 'profile', profileId: i.profileId }
  return { mode: 'input', profileId: null, gender: i.birth.gender, birth: normalizeBirth(i.birth), options: normalizeOptions(i.options) }
}

const usesOptions = (d: PartyDraft) => d.birth.calendarType !== 'PILLARS'

export function validateDraft(d: PartyDraft): string | null {
  if (d.mode === 'profile') return d.profileId == null ? '请选择档案' : null
  if (!d.gender) return '请选择性别'
  return validateBirth({ ...d.birth, gender: d.gender }) ?? (usesOptions(d) ? validateOptions(d.options) : null)
}

export function toInput(d: PartyDraft): HepanPartyInput {
  if (d.mode === 'profile' || !d.gender) return { profileId: d.profileId, birth: null, options: null }
  return {
    profileId: null,
    birth: normalizeBirth({ ...d.birth, gender: d.gender }),
    options: usesOptions(d) ? normalizeOptions(d.options) : defaultOptions(),
  }
}
