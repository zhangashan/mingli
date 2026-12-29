import type { PageData, PageQuery } from '../quota'
import type { CancellationUpdate, QuotaLedgerItem, UserCancellation } from '../userExtras'
import { delay, loadJson, nowIso, paginate, saveJson } from './mockUtil'

const LEDGER_KEY = 'zhiwei.admin.mock.ledger'
const CANCEL_KEY = 'zhiwei.admin.mock.cancellation'

type LedgerMap = Record<number, QuotaLedgerItem[]>
type CancelMap = Record<number, UserCancellation>

let seq = 1000

function seedLedger(id: number): QuotaLedgerItem[] {
  const list: QuotaLedgerItem[] = []
  let balance = 0
  const push = (change: number, source: QuotaLedgerItem['source'], reason: string, day: number) => {
    balance += change
    list.push({ id: ++seq, userId: id, change, balanceAfter: balance, source, reason, operator: null, createdAt: `2026-12-${String(day).padStart(2, '0')}T09:30:00+08:00` })
  }
  // 与 quotaMock.seedQuotas 的口径保持一致：granted = 99 + (i % 3) * 10，used = (i * 7) % 60，i = id - 1
  const i = id - 1
  const granted = 99 + (i % 3) * 10
  push(99, 'REGISTER', '注册赠送初始次数', 1 + (id % 5))
  if (granted > 99) push(granted - 99, 'INVITE_REWARD', '邀请好友注册奖励', 8)
  const used = (i * 7) % 60
  if (used > 0) {
    balance -= used
    list.push({ id: ++seq, userId: id, change: -used, balanceAfter: balance, source: 'CONSUME', reason: '测算消耗合计', operator: null, createdAt: '2026-12-20T21:00:00+08:00' })
  }
  return list.reverse()
}

function ledgerMap(): LedgerMap {
  return loadJson<LedgerMap>(LEDGER_KEY, () => ({}))
}

function ledgerOf(map: LedgerMap, id: number): QuotaLedgerItem[] {
  if (!map[id]) map[id] = seedLedger(id)
  return map[id]
}

export function appendLedger(id: number, item: Omit<QuotaLedgerItem, 'id' | 'userId' | 'createdAt'>): void {
  const map = ledgerMap()
  const list = ledgerOf(map, id)
  list.unshift({ ...item, id: Date.now(), userId: id, createdAt: nowIso() })
  saveJson(LEDGER_KEY, map)
}

export const userExtrasMock = {
  async ledger(id: number, params: PageQuery): Promise<PageData<QuotaLedgerItem>> {
    await delay()
    const map = ledgerMap()
    const list = ledgerOf(map, id)
    saveJson(LEDGER_KEY, map)
    return paginate(list, params.page, params.size)
  },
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
