/* DEV-only：联系二维码、板块开关、礼品码兑换、账号注销及最小次数模拟 */
import type { LedgerEntry, QuotaStatus } from '../quota'
import { allModulesOn, isModuleKey, moduleOfApi, moduleOfReadingBody, MODULE_NAMES, normalizeModules, type ModuleKey } from '@/utils/modules'
import { readStore, writeStore } from '@/utils/storage'

/**
 * 调试覆盖项，存在 localStorage['foresight.mock.t25']：
 * contactQr: false 关闭二维码；modules: { LIUYAO: false }；configFail: true 让 public-config 失败；
 * force40306: ['MEIHUA'] 配置显示开启但接口返回 40306；exhaust: true 测算时返回次数用完。
 */
interface MockT25Config { contactQr?: boolean; modules?: Partial<Record<ModuleKey, boolean>>; configFail?: boolean; force40306?: ModuleKey[]; exhaust?: boolean; profileLimit?: boolean }
const cfg = () => readStore<MockT25Config>('foresight.mock.t25', {})

type Fail = (code: number, message: string, data?: unknown) => never

export function demoQr(): string {
  const n = 25
  let seed = 20261229
  const rnd = () => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff)
  let rects = ''
  const finder = (x: number, y: number) => (x < 8 && y < 8) || (x > n - 9 && y < 8) || (x < 8 && y > n - 9)
  for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) if (!finder(x, y) && rnd() > 0.52) rects += '<rect x="' + x + '" y="' + y + '" width="1" height="1"/>'
  for (const [x, y] of [[0, 0], [n - 7, 0], [0, n - 7]]) rects += '<rect x="' + (x + 0.5) + '" y="' + (y + 0.5) + '" width="6" height="6" fill="none" stroke="#161513"/><rect x="' + (x + 2) + '" y="' + (y + 2) + '" width="3" height="3"/>'
  const svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="-2 -2 29 29" shape-rendering="crispEdges"><rect x="-2" y="-2" width="29" height="29" fill="#fff"/><g fill="#161513">' + rects + '</g><rect x="9" y="9" width="7" height="7" fill="#a63429"/></svg>'
  return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg)
}

export function mockExtras(fail: Fail) {
  const c = cfg()
  if (c.configFail) fail(50001, 'Mock public-config 失败')
  return { contactQrUrl: c.contactQr === false ? null : demoQr(), modules: normalizeModules(c.modules) }
}

const QKEY = 'foresight.mock.t25quota'
interface MockQuota { remaining: number; used: string[]; ledger: LedgerEntry[] }
const INITIAL = 10
const stamp = () => new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 19) + '+08:00'
function quotaOf(uid: number): MockQuota {
  return readStore<Record<string, MockQuota>>(QKEY, {})[uid] ?? { remaining: INITIAL, used: [], ledger: [{ id: 1, delta: INITIAL, balanceAfter: INITIAL, reason: 'INITIAL_GRANT', reasonText: '注册赠送', ref: null, note: null, createdAt: stamp() }] }
}
function saveQuota(uid: number, q: MockQuota) {
  const all = readStore<Record<string, MockQuota>>(QKEY, {})
  all[uid] = q
  writeStore(QKEY, all)
}

const GIFTS: Record<string, number> = { ZHIWEI10: 10, ZHIWEI05: 5 }

export interface MockT25User { id: number; password: string; role?: string; cancelled?: boolean; cancelReason?: string }

export function handleT25(method: string, path: string, body: any, q: Record<string, any>, user: MockT25User | null, fail: Fail): { value: unknown } | null {
  const c = cfg()
  const off = (k: ModuleKey) => normalizeModules({ ...allModulesOn(), ...c.modules })[k] === false || (c.force40306 ?? []).filter(isModuleKey).includes(k)
  const mod = moduleOfApi(path, null) ?? (method === 'POST' ? moduleOfReadingBody(path, body) : null)
  if (mod && off(mod)) {
    fail(40306, '「' + MODULE_NAMES[mod] + '」暂未开放')
  }
  if (method === 'POST' && path === '/readings' && body.includeSanming === true && off('SANMING')) fail(40306, '「' + MODULE_NAMES.SANMING + '」暂未开放')
  if ((path === '/charts/calculate' || path === '/meta/topics') && off('BAZI')) fail(40306, '「' + MODULE_NAMES.BAZI + '」暂未开放')
  if (c.exhaust && method === 'POST' && (/\/divine$/.test(path) || path === '/readings')) fail(user ? 40304 : 40305, '免费测算次数已用完')

  if (c.profileLimit && method === 'POST' && path === '/profiles') fail(40904, '命盘档案最多保存 200 条，请先删除不用的档案')

  if (path === '/quota') {
    const s: QuotaStatus = user
      ? { kind: 'USER', enabled: true, remaining: c.exhaust ? 0 : quotaOf(user.id).remaining, guestDailyLimit: null, resetAt: null, initialQuota: INITIAL, inviteReward: 3 }
      : { kind: 'GUEST', enabled: true, remaining: c.exhaust ? 0 : 3, guestDailyLimit: 3, resetAt: null, initialQuota: INITIAL, inviteReward: 3 }
    return { value: s }
  }
  if (path === '/quota/ledger') {
    const list = quotaOf((user ?? fail(40101, '请先登录')).id).ledger
    return { value: { list, page: Number(q.page) || 1, size: Number(q.size) || 10, total: list.length } }
  }
  if (path === '/quota/invites') {
    if (!user) fail(40101, '请先登录')
    return { value: { inviteCode: 'ZW8K2M', inviteUrl: null, invitePath: '/register?invite=ZW8K2M', rewardPerInvite: 3, invitedCount: 1, rewardsEarned: 3, invitees: [
      { name: 'li***8', status: 'PENDING', reward: 0, registeredAt: '2026-12-29T09:12:00+08:00' },
      { name: 'wa***g', status: 'DAILY_CAP', reward: 0, registeredAt: '2026-12-28T21:40:00+08:00' },
      { name: 'ch***n', status: 'REWARDED', reward: 3, registeredAt: '2026-12-27T15:05:00+08:00' },
    ] } }
  }
  if (path === '/gift-codes/redeem' && method === 'POST') {
    const u = user ?? fail(40101, '请先登录')
    const code = String(body.code ?? '').toUpperCase()
    if (code === 'TOOMANY') fail(42901, '请求过于频繁')
    const grant = GIFTS[code] ?? fail(40007, '礼品码无效或不可用')
    const st = quotaOf(u.id)
    if (st.used.includes(code)) fail(40007, '礼品码无效或不可用')
    st.used.push(code)
    st.remaining += grant
    st.ledger.unshift({ id: st.ledger.length + 1, delta: grant, balanceAfter: st.remaining, reason: 'GIFT_CODE', reasonText: '礼品码兑换', ref: code, note: null, createdAt: stamp() })
    saveQuota(u.id, st)
    return { value: { grantQuota: grant, remaining: st.remaining } }
  }
  if (path === '/users/me/cancel' && method === 'POST') {
    const u = user ?? fail(40101, '请先登录')
    if (u.role === 'ADMIN') fail(40301, '管理员账号不能在此注销')
    if (u.password !== body.password) fail(40102, '密码错误')
    u.cancelled = true
    u.cancelReason = body.reason
    return { value: null }
  }
  return null
}
