import type { DailyCount, ReportOverview, ReportQuery, RetentionPoint } from '../reports'
import { dateStr, delay, seeded } from './mockUtil'

const MODULES: [string, string, number][] = [
  ['BAZI', '八字排盘', 1],
  ['ANNUAL', '流年运势', 0.6],
  ['MARRIAGE', '婚姻', 0.45],
  ['WEALTH', '财运', 0.5],
  ['CAREER', '事业', 0.4],
  ['TIAO_HOU', '穷通调候', 0.25],
  ['XIAOLIUREN', '小六壬', 0.7],
  ['MEIHUA', '梅花易数', 0.55],
  ['LIUYAO', '六爻', 0.65],
]

function daysBetween(from: string, to: string): string[] {
  const out: string[] = []
  const d = new Date(from + 'T00:00:00')
  const end = new Date(to + 'T00:00:00')
  while (d.getTime() <= end.getTime() && out.length < 366) {
    out.push(dateStr(d))
    d.setDate(d.getDate() + 1)
  }
  return out
}

export const reportsMock = {
  async overview(params: ReportQuery): Promise<ReportOverview> {
    await delay(300)
    const days = daysBetween(params.from, params.to)
    const rnd = seeded(Number(params.from.replace(/-/g, '')) + days.length)
    const registrations: DailyCount[] = days.map((date) => ({ date, count: 8 + Math.floor(rnd() * 25) }))
    const readingsDaily: DailyCount[] = days.map((date) => ({ date, count: 60 + Math.floor(rnd() * 140) }))
    const giftDaily: DailyCount[] = days.map((date) => ({ date, count: Math.floor(rnd() * 9) }))
    const readingsTotal = readingsDaily.reduce((s, x) => s + x.count, 0)
    const weights = MODULES.map(([, , w]) => w * (0.8 + rnd() * 0.4))
    const weightSum = weights.reduce((s, w) => s + w, 0)
    const byModule = MODULES.map(([module, moduleName], i) => ({ module, moduleName, count: Math.round((readingsTotal * weights[i]) / weightSum) })).sort((a, b) => b.count - a.count)
    const regTotal = registrations.reduce((s, x) => s + x.count, 0)
    const invited = Math.round(regTotal * (0.18 + rnd() * 0.12))
    const today = new Date()
    today.setHours(0, 0, 0, 0)
    const cohorts: RetentionPoint[] = registrations.map((r) => {
      const age = Math.floor((today.getTime() - new Date(r.date + 'T00:00:00').getTime()) / 86400000)
      return {
        date: r.date,
        cohortSize: r.count,
        nextDay: age >= 1 ? 0.35 + rnd() * 0.2 : null,
        day7: age >= 7 ? 0.15 + rnd() * 0.15 : null,
        day30: age >= 30 ? 0.05 + rnd() * 0.1 : null,
      }
    })
    const avg = (key: 'nextDay' | 'day7' | 'day30') => {
      const valid = cohorts.filter((c) => c[key] != null)
      if (!valid.length) return null
      const size = valid.reduce((s, c) => s + c.cohortSize, 0)
      return size ? valid.reduce((s, c) => s + (c[key] ?? 0) * c.cohortSize, 0) / size : null
    }
    const giftTotal = giftDaily.reduce((s, x) => s + x.count, 0)
    return {
      from: params.from,
      to: params.to,
      registrations: { total: regTotal, daily: registrations },
      readings: { total: readingsTotal, byModule, daily: readingsDaily },
      inviteConversion: { registrations: regTotal, invitedRegistrations: invited, inviters: Math.round(invited * 0.6), conversionRate: regTotal ? invited / regTotal : 0 },
      retention: { summary: { nextDay: avg('nextDay'), day7: avg('day7'), day30: avg('day30') }, cohorts },
      giftRedemptions: { total: giftTotal, quotaGranted: giftTotal * 15, daily: giftDaily },
    }
  },
}
