/** 留言反馈 mock 数据（仅本地模拟，不含任何凭证）。修改结果保存在 localStorage，刷新后保留。 */
import type { PageData } from '../quota'
import type { Feedback, FeedbackQuery, FeedbackUpdate } from '../feedback'

const KEY = 'zhiwei.admin.mock.feedback'
const delay = (ms = 200) => new Promise<void>((resolve) => setTimeout(resolve, ms))

function seed(): Feedback[] {
  const long = '希望八字报告里能增加更多关于流年的解释。' + '另外排盘页面在手机上字体偏小，长辈看起来比较吃力，建议可以提供字体大小设置。'.repeat(3) + '谢谢！'
  return [
    { id: 12, userId: 2, username: 'tuser_a', nickname: '测试甲', deviceId: null, type: 'SUGGESTION', content: '建议增加报告导出后的分享图片功能。', contact: 'wx_jia_001', status: 'NEW', admin_note: null, createdAt: '2026-12-29T15:40:00+08:00', handledAt: null },
    { id: 11, userId: null, username: null, nickname: null, deviceId: 'dev-7f3a9c21b8e4d506', type: 'BUG', content: '六爻起卦页面点击\n「开始起卦」后没有反应，\n刷新后才恢复。<b>不是HTML</b>', contact: null, status: 'NEW', admin_note: null, createdAt: '2026-12-29T14:12:00+08:00', handledAt: null },
    { id: 10, userId: 3, username: 'tuser_b', nickname: '测试乙', deviceId: null, type: 'OTHER', content: long, contact: '13900000002', status: 'NEW', admin_note: '已记录，待产品评估', createdAt: '2026-12-28T20:05:00+08:00', handledAt: null },
    { id: 9, userId: null, username: null, nickname: null, deviceId: 'guest_a1b2c3d4e5f6a7b8c9d0', type: 'SUGGESTION', content: '希望能保存多个家人的出生信息。', contact: 'guest@example.com', status: 'HANDLED', admin_note: '已在计划中', createdAt: '2026-12-28T11:30:00+08:00', handledAt: '2026-12-28T18:00:00+08:00' },
    { id: 8, userId: 5, username: 'inv_c1', nickname: null, deviceId: null, type: 'BUG', content: '邀请链接打开后邀请码没有自动填入。', contact: null, status: 'HANDLED', admin_note: null, createdAt: '2026-12-27T09:18:00+08:00', handledAt: '2026-12-27T10:02:00+08:00' },
    { id: 7, userId: null, username: null, nickname: null, deviceId: 'ab12', type: 'OTHER', content: '页面加载有点慢。', contact: null, status: 'NEW', admin_note: null, createdAt: '2026-12-26T22:45:00+08:00', handledAt: null },
    { id: 6, userId: 6, username: 'inv_c2', nickname: '丙二', deviceId: null, type: 'SUGGESTION', content: '希望增加深色模式。\n晚上看太亮了。', contact: null, status: 'NEW', admin_note: null, createdAt: '2026-12-25T21:10:00+08:00', handledAt: null },
  ]
}

function load(): Feedback[] {
  try {
    const raw = localStorage.getItem(KEY)
    if (raw) return JSON.parse(raw) as Feedback[]
  } catch {
    /* ignore */
  }
  return seed()
}
function save(list: Feedback[]) {
  try {
    localStorage.setItem(KEY, JSON.stringify(list))
  } catch {
    /* ignore */
  }
}
function nowIso(): string {
  // 北京时间
  const d = new Date(Date.now() + 8 * 3600 * 1000)
  const p = (n: number) => String(n).padStart(2, '0')
  return d.getUTCFullYear() + '-' + p(d.getUTCMonth() + 1) + '-' + p(d.getUTCDate()) + 'T' + p(d.getUTCHours()) + ':' + p(d.getUTCMinutes()) + ':' + p(d.getUTCSeconds()) + '+08:00'
}

export const feedbackMock = {
  async list(q: FeedbackQuery): Promise<PageData<Feedback>> {
    await delay()
    let all = load().sort((a, b) => b.id - a.id)
    if (q.status) all = all.filter((f) => f.status === q.status)
    if (q.type) all = all.filter((f) => f.type === q.type)
    if (q.keyword) {
      const k = q.keyword.trim().toLowerCase()
      all = all.filter((f) => [f.content, f.contact, f.username, f.nickname].some((s) => (s || '').toLowerCase().includes(k)))
    }
    if (q.from) all = all.filter((f) => f.createdAt.slice(0, 10) >= q.from!)
    if (q.to) all = all.filter((f) => f.createdAt.slice(0, 10) <= q.to!)
    const page = Math.max(0, q.page || 0)
    const size = Math.max(1, q.size || 20)
    return { list: all.slice(page * size, page * size + size).map((f) => ({ ...f })), page, size, total: all.length }
  },
  async get(id: number): Promise<Feedback> {
    await delay()
    const f = load().find((x) => x.id === id)
    if (!f) throw new Error('留言不存在')
    return { ...f }
  },
  async update(id: number, data: FeedbackUpdate): Promise<Feedback> {
    await delay()
    const all = load()
    const f = all.find((x) => x.id === id)
    if (!f) throw new Error('留言不存在')
    if (data.admin_note !== undefined) f.admin_note = data.admin_note
    if (data.status && data.status !== f.status) {
      f.status = data.status
      f.handledAt = data.status === 'HANDLED' ? nowIso() : null
    }
    save(all)
    return { ...f }
  },
}
