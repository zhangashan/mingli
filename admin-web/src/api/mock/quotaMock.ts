import type { InviteRecord, PageData, PageQuery, QuotaAdjustRequest, QuotaConfig, QuotaUserRow, UserInvites, UserQuota } from '../quota'
import { DEFAULT_QUOTA_CONFIG } from '../quota'
import { delay, loadJson, nowIso, paginate, saveJson } from './mockUtil'
import { MOCK_USERS, mockUser } from './mockUsers'
import { appendLedger } from './userExtrasMock'

const CONFIG_KEY = 'zhiwei.admin.mock.quotaConfig'
const QUOTA_KEY = 'zhiwei.admin.mock.quotas'
const INVITE_KEY = 'zhiwei.admin.mock.invites'

type QuotaMap = Record<number, UserQuota>

function seedQuotas(): QuotaMap {
  const map: QuotaMap = {}
  MOCK_USERS.forEach((u, i) => {
    const granted = 99 + (i % 3) * 10
    const used = (i * 7) % 60
    map[u.userId] = { userId: u.userId, remaining: Math.max(0, granted - used), totalGranted: granted, totalUsed: used, updatedAt: '2026-12-2' + (i % 9) + 'T10:00:00+08:00' }
  })
  return map
}

function seedInvites(): InviteRecord[] {
  const list: InviteRecord[] = []
  for (let i = 3; i <= 20; i++) {
    const inviterId = ((i * 3) % 5) + 1
    if (inviterId === i) continue
    list.push({ id: list.length + 1, inviter: mockUser(inviterId), invitee: mockUser(i), rewardQuota: 10, createdAt: `2026-12-${String(5 + (i % 20)).padStart(2, '0')}T1${i % 10}:20:00+08:00` })
  }
  return list
}

const quotas = (): QuotaMap => loadJson(QUOTA_KEY, seedQuotas)
const invites = (): InviteRecord[] => loadJson(INVITE_KEY, seedInvites)

function matchUser(keyword: string | undefined, id: number): boolean {
  if (!keyword) return true
  const u = mockUser(id)
  const k = keyword.toLowerCase()
  return u.username.toLowerCase().includes(k) || u.nickname.toLowerCase().includes(k) || String(id) === k
}

export const quotaMock = {
  async getConfig(): Promise<QuotaConfig> {
    await delay()
    return loadJson(CONFIG_KEY, () => ({ ...DEFAULT_QUOTA_CONFIG }))
  },
  async saveConfig(data: QuotaConfig): Promise<QuotaConfig> {
    await delay()
    const saved = { ...data }
    saveJson(CONFIG_KEY, saved)
    return saved
  },
  async listQuotas(params: PageQuery & { keyword?: string }): Promise<PageData<QuotaUserRow>> {
    await delay()
    const map = quotas()
    const inv = invites()
    const rows = MOCK_USERS.filter((u) => matchUser(params.keyword, u.userId)).map((u) => ({
      ...map[u.userId],
      username: u.username,
      nickname: u.nickname,
      inviteeCount: inv.filter((r) => r.inviter.userId === u.userId).length,
    }))
    return paginate(rows, params.page, params.size)
  },
  async getUserQuota(id: number): Promise<UserQuota> {
    await delay()
    const map = quotas()
    return map[id] ?? { userId: id, remaining: 0, totalGranted: 0, totalUsed: 0, updatedAt: null }
  },
  async adjustUserQuota(id: number, data: QuotaAdjustRequest): Promise<UserQuota> {
    await delay()
    if (!data.reason?.trim()) throw new Error('请填写调整原因')
    if (!Number.isInteger(data.delta) || data.delta === 0) throw new Error('调整次数须为非 0 整数')
    const map = quotas()
    const cur = map[id] ?? { userId: id, remaining: 0, totalGranted: 0, totalUsed: 0, updatedAt: null }
    if (cur.remaining + data.delta < 0) throw new Error('扣减后剩余次数不能小于 0')
    const next: UserQuota = {
      ...cur,
      remaining: cur.remaining + data.delta,
      totalGranted: data.delta > 0 ? cur.totalGranted + data.delta : cur.totalGranted,
      updatedAt: nowIso(),
    }
    map[id] = next
    saveJson(QUOTA_KEY, map)
    appendLedger(id, { change: data.delta, balanceAfter: next.remaining, source: 'ADMIN_ADJUST', reason: data.reason.trim(), operator: 'admin' })
    return next
  },
  async getUserInvites(id: number): Promise<UserInvites> {
    await delay()
    const inv = invites()
    const by = inv.find((r) => r.invitee.userId === id)
    const invitees = inv.filter((r) => r.inviter.userId === id)
    return {
      userId: id,
      invitedBy: by ? { ...by.inviter, invitedAt: by.createdAt } : null,
      invitees,
      inviteeCount: invitees.length,
    }
  },
  async listInvites(params: PageQuery & { keyword?: string }): Promise<PageData<InviteRecord>> {
    await delay()
    const k = params.keyword?.toLowerCase()
    const list = invites().filter((r) => !k || [r.inviter, r.invitee].some((u) => u.username.toLowerCase().includes(k) || u.nickname.toLowerCase().includes(k)))
    return paginate(list, params.page, params.size)
  },
}
