import type { GiftCode, GiftCodeCreateRequest, GiftCodeQuery, GiftCodeRedemption, GiftCodeStatus } from '../giftCodes'
import type { PageData, PageQuery } from '../quota'
import { delay, loadJson, nowIso, paginate, saveJson, seeded } from './mockUtil'
import { MOCK_USERS } from './mockUsers'

const CODE_KEY = 'zhiwei.admin.mock.giftCodes'
const REDEEM_KEY = 'zhiwei.admin.mock.giftRedemptions'

function seedCodes(): GiftCode[] {
  return [
    { id: 1, code: 'ZHIWEI2026', type: 'UNIVERSAL', grantQuota: 10, maxRedemptions: null, redeemedCount: 6, validFrom: '2026-12-01T00:00:00+08:00', validTo: '2027-01-31T23:59:59+08:00', status: 'ACTIVE', remark: '公众号活动通用码', createdBy: 'admin', createdAt: '2026-12-01T09:00:00+08:00' },
    { id: 2, code: 'ONCE-7K3P', type: 'SINGLE', grantQuota: 30, maxRedemptions: 1, redeemedCount: 1, validFrom: null, validTo: '2026-12-31T23:59:59+08:00', status: 'EXHAUSTED', remark: '客服补偿', createdBy: 'admin', createdAt: '2026-12-10T11:00:00+08:00' },
    { id: 3, code: 'ONCE-9Q2M', type: 'SINGLE', grantQuota: 30, maxRedemptions: 1, redeemedCount: 0, validFrom: null, validTo: '2026-12-31T23:59:59+08:00', status: 'ACTIVE', remark: '客服补偿', createdBy: 'admin', createdAt: '2026-12-10T11:00:00+08:00' },
    { id: 4, code: 'GROUP-50', type: 'MULTI', grantQuota: 20, maxRedemptions: 50, redeemedCount: 12, validFrom: '2026-12-15T00:00:00+08:00', validTo: '2027-03-15T23:59:59+08:00', status: 'ACTIVE', remark: '社群活动，限 50 次', createdBy: 'admin', createdAt: '2026-12-15T08:30:00+08:00' },
    { id: 5, code: 'OLD-CODE', type: 'UNIVERSAL', grantQuota: 5, maxRedemptions: 100, redeemedCount: 40, validFrom: null, validTo: '2026-12-20T23:59:59+08:00', status: 'EXPIRED', remark: '', createdBy: 'admin', createdAt: '2026-11-20T08:30:00+08:00' },
    { id: 6, code: 'STOP-ME', type: 'MULTI', grantQuota: 15, maxRedemptions: 20, redeemedCount: 3, validFrom: null, validTo: null, status: 'DISABLED', remark: '发现外泄，已停用', createdBy: 'admin', createdAt: '2026-12-05T08:30:00+08:00' },
  ]
}

function seedRedemptions(codes: GiftCode[]): GiftCodeRedemption[] {
  const rnd = seeded(42)
  const list: GiftCodeRedemption[] = []
  for (const c of codes) {
    for (let i = 0; i < c.redeemedCount; i++) {
      const u = MOCK_USERS[1 + Math.floor(rnd() * (MOCK_USERS.length - 1))]
      list.push({ id: list.length + 1, giftCodeId: c.id, code: c.code, userId: u.userId, username: u.username, nickname: u.nickname, grantQuota: c.grantQuota, redeemedAt: `2026-12-${String(2 + Math.floor(rnd() * 26)).padStart(2, '0')}T${String(8 + Math.floor(rnd() * 12)).padStart(2, '0')}:15:00+08:00` })
    }
  }
  return list.sort((a, b) => b.redeemedAt.localeCompare(a.redeemedAt))
}

const codes = () => loadJson(CODE_KEY, seedCodes)
function redemptions(): GiftCodeRedemption[] {
  return loadJson(REDEEM_KEY, () => seedRedemptions(seedCodes()))
}

function effectiveStatus(c: GiftCode): GiftCodeStatus {
  if (c.status === 'DISABLED') return 'DISABLED'
  if (c.validTo && new Date(c.validTo).getTime() < Date.now()) return 'EXPIRED'
  if (c.maxRedemptions != null && c.redeemedCount >= c.maxRedemptions) return 'EXHAUSTED'
  return 'ACTIVE'
}

function randomCode(): string {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
  let s = ''
  for (let i = 0; i < 8; i++) s += chars[Math.floor(Math.random() * chars.length)]
  return s
}

export const giftCodeMock = {
  async list(params: GiftCodeQuery): Promise<PageData<GiftCode>> {
    await delay()
    const k = params.keyword?.trim().toLowerCase()
    const list = codes()
      .map((c) => ({ ...c, status: effectiveStatus(c) }))
      .filter((c) => !k || c.code.toLowerCase().includes(k) || c.remark.toLowerCase().includes(k))
      .filter((c) => !params.type || c.type === params.type)
      .filter((c) => !params.status || c.status === params.status)
      .sort((a, b) => b.id - a.id)
    return paginate(list, params.page, params.size)
  },
  async create(data: GiftCodeCreateRequest): Promise<GiftCode[]> {
    await delay()
    const all = codes()
    const quantity = data.code ? 1 : Math.max(1, data.quantity ?? 1)
    const created: GiftCode[] = []
    for (let i = 0; i < quantity; i++) {
      let code = (data.code ?? '').trim().toUpperCase()
      if (code && all.some((c) => c.code === code)) throw new Error('礼品码已存在')
      while (!code || all.some((c) => c.code === code)) code = randomCode()
      const item: GiftCode = {
        id: Math.max(0, ...all.map((c) => c.id)) + 1,
        code,
        type: data.type,
        grantQuota: data.grantQuota,
        maxRedemptions: data.type === 'SINGLE' ? 1 : data.maxRedemptions,
        redeemedCount: 0,
        validFrom: data.validFrom,
        validTo: data.validTo,
        status: 'ACTIVE',
        remark: data.remark ?? '',
        createdBy: 'admin',
        createdAt: nowIso(),
      }
      all.push(item)
      created.push(item)
    }
    saveJson(CODE_KEY, all)
    return created
  },
  async disable(id: number): Promise<GiftCode> {
    await delay()
    const all = codes()
    const c = all.find((x) => x.id === id)
    if (!c) throw new Error('礼品码不存在')
    c.status = 'DISABLED'
    saveJson(CODE_KEY, all)
    return c
  },
  async redemptions(id: number, params: PageQuery): Promise<PageData<GiftCodeRedemption>> {
    await delay()
    return paginate(redemptions().filter((r) => r.giftCodeId === id), params.page, params.size)
  },
}
