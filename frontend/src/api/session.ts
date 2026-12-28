import { readStore, removeStore, scopedKey, writeStore } from '@/utils/storage'

const JWT = 'accessToken'
const GUEST = 'guestToken'

export const session = {
  get accessToken(): string | null {
    return readStore<string | null>(scopedKey(JWT), null)
  },
  set accessToken(value: string | null) {
    if (value) writeStore(scopedKey(JWT), value)
    else removeStore(scopedKey(JWT))
  },
  get guestToken(): string | null {
    return readStore<string | null>(scopedKey(GUEST), null)
  },
  set guestToken(value: string | null) {
    if (value) writeStore(scopedKey(GUEST), value)
    else removeStore(scopedKey(GUEST))
  },
}
