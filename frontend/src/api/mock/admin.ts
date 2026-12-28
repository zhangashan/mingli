import type { SitePublicConfig, UserRole, UserStatus } from '../types'
import { validatePassword } from '@/utils/password'

export interface AdminMockUser {
  id: number
  username: string
  password: string
  nickname: string
  phone?: string | null
  phoneRaw?: string | null
  registerDeviceId?: string | null
  createdAt: string
  role?: UserRole
  status?: UserStatus
}

export interface AdminMockRecord {
  owner: string
  id: number
  report: { topic: string; topicName: string; summaryText?: string }
  createdAt: string
  shareToken: string | null
}

export interface AdminMockDb {
  seq: number
  users: AdminMockUser[]
  records: AdminMockRecord[]
  siteConfig?: SitePublicConfig
  adminSeeded?: boolean
}

type FailFn = (code: number, message: string, data?: unknown) => never

const DEFAULT_CONFIG: SitePublicConfig = {
  announcementEnabled: false,
  announcementText: '',
  maintenanceMode: false,
  maintenanceMessage: '',
  registrationEnabled: true,
}

const day = (offset: number) => new Date(Date.now() + 8 * 3600_000 + offset * 86400_000).toISOString().slice(0, 10)
const stamp = (offset: number, time = '10:20:00') => `${day(offset)}T${time}+08:00`

const SEED_USERS: [string, string, string, number, UserStatus, boolean][] = [
  ['linwanqing', '林晚晴', '13812345678', -6, 'ACTIVE', true],
  ['chenmo', '陈默', '15987654321', -5, 'ACTIVE', true],
  ['zhouyu', '周瑜之', '18600001111', -4, 'DISABLED', true],
  ['suxiaoxiao', '苏小小', '13722223333', -3, 'ACTIVE', false],
  ['wangchuan', '王川', '15033334444', -2, 'ACTIVE', true],
  ['zhaomin', '赵敏之', '18844445555', -1, 'ACTIVE', true],
  ['qianyi', '钱一', '13555556666', 0, 'ACTIVE', false],
  ['sunli', '孙丽', '13666667777', 0, 'DISABLED', true],
]

const SEED_TOPICS: [string, string][] = [
  ['OVERALL', '命盘总览'], ['WEALTH', '财运'], ['CAREER', '事业'], ['MARRIAGE', '婚姻'], ['CHILDREN', '子女'],
  ['YEAR', '流年运势'], ['DECADE', '十年大运'], ['MIGRATION', '迁移与外出'], ['TIAO_HOU', '穷通调候'],
]

/** 为 Mock 演示补齐管理员角色、示例用户与示例分享（仅执行一次，保留后续操作结果）。 */
export function ensureAdminSeed(db: AdminMockDb): void {
  const demo = db.users.find((u) => u.username === 'demo')
  if (demo) {
    demo.role = 'ADMIN'
    demo.status ??= 'ACTIVE'
  }
  db.siteConfig ??= { ...DEFAULT_CONFIG }
  if (db.adminSeeded) return
  db.adminSeeded = true
  for (const [username, nickname, phone, offset, status, device] of SEED_USERS) {
    if (db.users.some((u) => u.username === username)) continue
    db.users.push({
      id: ++db.seq,
      username,
      password: '123456',
      nickname,
      phone: phone.slice(0, 3) + '****' + phone.slice(7),
      phoneRaw: phone,
      registerDeviceId: device ? `mock-device-${username}-0001` : null,
      createdAt: stamp(offset),
      role: 'USER',
      status,
    })
  }
  const owners = db.users.filter((u) => u.username !== 'demo')
  SEED_TOPICS.forEach(([topic, topicName], i) => {
    const owner = owners[i % Math.max(1, owners.length)]
    db.records.push({
      owner: owner ? `u:${owner.id}` : 'u:1',
      id: ++db.seq,
      report: { topic, topicName, summaryText: `${topicName}示例分享：格局清纯，行运有情，宜守中致和。` },
      createdAt: stamp(-(i % 6), '15:0' + (i % 10) + ':00'),
      shareToken: 's_mock' + topic.toLowerCase().replace(/_/g, '') + (i + 1),
    })
  })
}

export function mockSiteConfig(db: AdminMockDb): SitePublicConfig {
  db.siteConfig ??= { ...DEFAULT_CONFIG }
  return db.siteConfig
}

function pageOf<X>(list: X[], q: Record<string, unknown>) {
  const p = Math.max(0, Math.floor(Number(q.page) || 0))
  const size = Math.min(100, Math.max(1, Number(q.size) || 20))
  return { list: list.slice(p * size, p * size + size), page: p, size, total: list.length }
}

const statusOf = (u: AdminMockUser): UserStatus => (u.status === 'DISABLED' ? 'DISABLED' : 'ACTIVE')

function publicUser(u: AdminMockUser) {
  return {
    id: u.id,
    username: u.username,
    nickname: u.nickname,
    phone: u.phone ?? null,
    role: u.role ?? 'USER',
    status: statusOf(u),
    deviceBound: !!u.registerDeviceId,
    createdAt: u.createdAt,
  }
}

/** 处理 /admin/** 与 /site/public-config；非相关路径返回 undefined。 */
export function handleAdmin(
  db: AdminMockDb,
  method: string,
  path: string,
  body: Record<string, unknown>,
  q: Record<string, unknown>,
  current: AdminMockUser | null,
  fail: FailFn,
): unknown {
  if (path === '/site/public-config') return { ...mockSiteConfig(db) }
  if (!path.startsWith('/admin/')) return undefined
  if (!current) return fail(40101, '请先登录')
  if (current.role !== 'ADMIN') return fail(40301, '仅管理员可访问')

  if (path === '/admin/stats/overview' && method === 'GET') {
    const shared = db.records.filter((r) => r.shareToken)
    const today = day(0)
    const trend = Array.from({ length: 7 }, (_, i) => {
      const d = day(i - 6)
      const base = [3, 5, 4, 7, 6, 9, 8][i]
      return {
        date: d,
        newUsers: db.users.filter((u) => u.createdAt.startsWith(d)).length + (d === today ? 0 : base % 3),
        readings: base * 3 + db.records.filter((r) => r.createdAt.startsWith(d)).length,
      }
    })
    const counts = new Map<string, { topicName: string; count: number }>()
    const weights = [42, 31, 27, 22, 18, 16, 12, 9, 7]
    SEED_TOPICS.forEach(([topic, topicName], i) => counts.set(topic, { topicName, count: weights[i] }))
    for (const r of db.records) {
      const c = counts.get(r.report.topic)
      if (c) c.count += 1
    }
    counts.set('XIAOLIUREN', { topicName: '小六壬', count: 14 })
    return {
      totalUsers: db.users.length,
      todayNewUsers: db.users.filter((u) => u.createdAt.startsWith(today)).length,
      totalReadings: db.records.length + 186,
      todayReadings: db.records.filter((r) => r.createdAt.startsWith(today)).length + 12,
      publicShares: shared.length,
      disabledUsers: db.users.filter((u) => statusOf(u) === 'DISABLED').length,
      trend,
      topicBreakdown: [...counts.entries()].map(([topic, v]) => ({ topic, topicName: v.topicName, count: v.count })),
    }
  }

  if (path === '/admin/users' && method === 'GET') {
    const kw = String(q.keyword ?? '').trim().toLowerCase()
    const status = String(q.status ?? '').toUpperCase()
    const list = db.users
      .filter((u) => !kw || [u.username, u.nickname, u.phone ?? '', u.phoneRaw ?? ''].some((s) => s.toLowerCase().includes(kw)))
      .filter((u) => !status || statusOf(u) === status)
      .sort((a, b) => a.id - b.id)
      .map(publicUser)
    return pageOf(list, q)
  }

  const m = path.match(/^\/admin\/users\/(\d+)\/(reset-password|unbind-device|status)$/)
  if (m && method === 'POST') {
    const target = db.users.find((u) => u.id === Number(m[1])) ?? fail(40401, '用户不存在')
    if (m[2] === 'reset-password') {
      const pw = String(body.newPassword ?? '')
      const pwProblem = validatePassword(pw, '新密码')
      if (pwProblem) fail(40001, pwProblem)
      target.password = pw
      return null
    }
    if (m[2] === 'unbind-device') {
      target.registerDeviceId = null
      return null
    }
    const next = String(body.status ?? '').toUpperCase()
    if (next !== 'ACTIVE' && next !== 'DISABLED') fail(40001, '状态参数有误')
    if (target.id === current.id && next === 'DISABLED') fail(40001, '不能封禁当前登录的管理员账号')
    target.status = next as UserStatus
    return publicUser(target)
  }

  if (path === '/admin/site-config') {
    const cfg = mockSiteConfig(db)
    if (method === 'PUT') {
      if (typeof body.announcementEnabled === 'boolean') cfg.announcementEnabled = body.announcementEnabled
      if (typeof body.announcementText === 'string') cfg.announcementText = body.announcementText.slice(0, 500)
      if (typeof body.maintenanceMode === 'boolean') cfg.maintenanceMode = body.maintenanceMode
      if (typeof body.maintenanceMessage === 'string') cfg.maintenanceMessage = body.maintenanceMessage.slice(0, 500)
      if (typeof body.registrationEnabled === 'boolean') cfg.registrationEnabled = body.registrationEnabled
    }
    return { ...cfg }
  }

  if (path === '/admin/shares' && method === 'GET') {
    const list = db.records
      .filter((r) => r.shareToken)
      .map((r) => {
        const owner = db.users.find((u) => `u:${u.id}` === r.owner)
        return {
          shareToken: r.shareToken as string,
          recordId: r.id,
          topic: r.report.topic,
          topicName: r.report.topicName,
          username: owner?.username ?? '游客',
          nickname: owner?.nickname ?? '游客',
          summaryText: r.report.summaryText ?? '',
          createdAt: r.createdAt,
        }
      })
      .sort((a, b) => (a.createdAt < b.createdAt ? 1 : -1))
    return pageOf(list, q)
  }

  const s = path.match(/^\/admin\/shares\/(.+)$/)
  if (s && method === 'DELETE') {
    const tk = decodeURIComponent(s[1])
    const rec = db.records.find((r) => r.shareToken === tk) ?? fail(40401, '分享不存在或已下架')
    rec.shareToken = null
    return null
  }
  return fail(40401, '接口不存在')
}

