import type { CancellationUpdate, UserCancellation } from '../userExtras'
import { delay, loadJson, nowIso, saveJson } from './mockUtil'

const CANCEL_KEY = 'zhiwei.admin.mock.cancellation'

type CancelMap = Record<number, UserCancellation>

export const userExtrasMock = {
  async getCancellation(id: number): Promise<UserCancellation> {
    await delay()
    const map = loadJson<CancelMap>(CANCEL_KEY, () => ({}))
    if (!map[id] && id === 17) {
      map[id] = { userId: id, cancelled: true, cancelledAt: '2026-12-22T14:00:00+08:00', reason: '用户通过微信联系申请注销', operator: 'admin' }
    }
    return map[id] ?? { userId: id, cancelled: false, cancelledAt: null, reason: null, operator: null }
  },
  async setCancellation(id: number, data: CancellationUpdate): Promise<UserCancellation> {
    await delay()
    if (!data.reason?.trim()) throw new Error('请填写原因')
    const map = loadJson<CancelMap>(CANCEL_KEY, () => ({}))
    const next: UserCancellation = data.cancelled
      ? { userId: id, cancelled: true, cancelledAt: nowIso(), reason: data.reason.trim(), operator: 'admin' }
      : { userId: id, cancelled: false, cancelledAt: null, reason: data.reason.trim(), operator: 'admin' }
    map[id] = next
    saveJson(CANCEL_KEY, map)
    return next
  },
}
