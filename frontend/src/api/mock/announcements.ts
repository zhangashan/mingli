/* DEV-only 公告演示数据。localStorage['foresight.mock.notices'] 设 { fail: true } 可模拟取不到公告 */
import type { Announcement, AnnouncementType } from '../announcements'
import { readStore } from '@/utils/storage'

export const mockNoticeCfg = () => readStore<{ fail?: boolean }>('foresight.mock.notices', {})

const at = (day: number, h = 10) => '2026-12-' + String(day).padStart(2, '0') + 'T' + String(h).padStart(2, '0') + ':30:00+08:00'
const mk = (id: number, day: number, type: AnnouncementType, pinned: boolean, title: string, content: string): Announcement => ({ id, title, type, pinned, content, startAt: null, endAt: null, publishedAt: at(day, 9 + (id % 9)) })

const LONG = [
  '各位读者：',
  '为方便查阅站内消息，本站上线了公告中心。今后的文献更新、维护安排与使用说明，都会集中发布在这里。',
  '本次更新包括：\n一、顶栏新增铃铛入口，有未读消息时以朱点提示；\n二、重要公告置顶展示；\n三、维护安排在页面顶部提醒。',
  '使用前请阅读《用户协议》：https://zhiweizj.site/terms。\n隐私说明见 https://zhiweizj.site/privacy?from=notice&lang=zh#rights',
  '旧版示例地址 http://example.com/old-notice 仅作文字记录。',
  ...Array.from({ length: 4 }, (_, i) => '附记' + '一二三四'[i] + '：本站所录条文均出自传统历法与古籍文献的整理，同一事项在不同典籍中或有异说。研读时宜对照原文、参看上下文，留意版本与流派的差别。若发现错漏，欢迎通过「联系作者」入口指正。'),
  '知微札记 谨启',
].join('\n\n')

const FILLER = ['《穷通宝鉴》调候条文校订', '小六壬掌诀盘交互优化', '梅花易数类象速查补充', '六爻纳甲排盘显示调整', '手机端阅读体验改进', '《三命通会》纳音条目补遗', '真太阳时服务升级维护', '分享报告的脱敏说明', '历史记录检索优化', '白话释义第二轮修订', '节气交接时刻核对完成', '研习笔记栏目说明']

const LIST: Announcement[] = [
  mk(20, 28, 'IMPORTANT', true, '公告中心上线说明', LONG),
  mk(18, 24, 'IMPORTANT', true, '用户协议与隐私政策发布', '本站用户协议、隐私政策与免责声明已经发布。\n详情：https://zhiweizj.site/terms'),
  mk(17, 22, 'NORMAL', true, '新读者入门指引', '初次来访，可先浏览典籍依据，再从干支历法排盘开始。'),
  mk(21, 29, 'MAINTENANCE', false, '12 月 31 日凌晨例行维护', '12 月 31 日 02:00–04:00（北京时间）进行例行维护，期间部分功能可能暂时无法使用。\n维护结束后自动恢复，给您带来不便，敬请谅解。'),
  mk(19, 26, 'IMPORTANT', false, '邀请奖励发放规则调整', '好友通过邀请注册并完成首次测算后，奖励次数才会发放。'),
  ...FILLER.map((t, i) => mk(16 - i, 25 - i, i === 6 ? 'MAINTENANCE' : 'NORMAL', false, t, (i === 6 ? '本次维护已结束，服务恢复正常。' : t + '。\n\n本次整理已完成，相关页面即时生效。感谢各位读者的耐心与指正。'))),
].sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.publishedAt.localeCompare(a.publishedAt))

const BY_TIME = [...LIST].sort((a, b) => b.publishedAt.localeCompare(a.publishedAt) || b.id - a.id)

export function mockNoticeSummary() {
  if (mockNoticeCfg().fail) return null
  return {
    activeCount: LIST.length,
    latest: LIST.slice(0, 3).map(({ id, title, type, pinned, publishedAt }) => ({ id, title, type, pinned, publishedAt })),
    latestPublishedAt: BY_TIME[0]?.publishedAt ?? null,
    recentIds: BY_TIME.slice(0, 20).map((a) => a.id),
    latestImportantId: BY_TIME.find((a) => a.type === 'IMPORTANT')?.id ?? null,
  }
}

export function handleNotices(path: string, q: Record<string, unknown>, fail: (code: number, msg: string) => never): unknown {
  if (mockNoticeCfg().fail) fail(50000, '服务暂不可用')
  if (path === '/announcements') {
    const page = Math.max(1, Number(q.page) || 1)
    const size = Math.min(100, Math.max(1, Number(q.size) || 20))
    const type = String(q.type ?? '').trim().toUpperCase()
    if (type && !['NORMAL', 'IMPORTANT', 'MAINTENANCE'].includes(type)) fail(40001, 'type 须为 NORMAL、IMPORTANT 或 MAINTENANCE')
    const all = type ? LIST.filter((a) => a.type === type) : LIST
    return { list: all.slice((page - 1) * size, page * size), page, size, total: all.length }
  }
  const id = Number(path.split('/')[2])
  return LIST.find((a) => a.id === id) ?? fail(40401, '公告不存在')
}
