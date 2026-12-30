import type { LocationQuery, RouteLocationRaw } from 'vue-router'
import type { IconName } from '@/components/ui/icons'

export interface NavItem {
  id: string
  label: string
  icon: IconName
  to: RouteLocationRaw
  badge?: string
}

export const NAV_ITEMS: NavItem[] = [
  { id: 'landing', label: '首页', icon: 'home', to: '/' },
  { id: 'bazi', label: '八字排盘', icon: 'chart', to: '/bazi' },
  { id: 'hepan', label: '八字合盘', icon: 'user', to: '/hepan' },
  { id: 'tiaohou', label: '穷通调候', icon: 'book', to: { path: '/bazi', query: { topic: 'TIAO_HOU' } }, badge: '独立' },
  { id: 'sanming', label: '三命通会', icon: 'book', to: { path: '/bazi', query: { topic: 'SANMING' } }, badge: '独立' },
  { id: 'xiaoliuren', label: '小六壬', icon: 'palm', to: '/xiaoliuren' },
  { id: 'meihua', label: '梅花易数', icon: 'plum', to: '/meihua' },
  { id: 'liuyao', label: '六爻纳甲', icon: 'coin', to: '/liuyao' },
  { id: 'ziwei', label: '紫微斗数', icon: 'star', to: '/ziwei' },
  { id: 'readings', label: '专项推算', icon: 'folder', to: '/reading/overall' },
  { id: 'history', label: '历史与收藏', icon: 'history', to: '/history' },
  { id: 'profiles', label: '命盘档案', icon: 'user', to: { path: '/profile', query: { tab: 'profiles' } } },
  { id: 'invite', label: '我的邀请', icon: 'share', to: '/invite' },
  { id: 'almanac', label: '干支历与节气', icon: 'info', to: '/almanac' },
  { id: 'about', label: '典籍依据', icon: 'info', to: '/about' },
]

export function activeNav(path: string, query: LocationQuery): string {
  if (path === '/') return 'landing'
  if (path === '/bazi') {
    const t = String(query.topic ?? '').toUpperCase()
    return t === 'TIAO_HOU' ? 'tiaohou' : t === 'SANMING' ? 'sanming' : 'bazi'
  }
  if (path === '/hepan') return 'hepan'
  if (path === '/xiaoliuren') return 'xiaoliuren'
  if (path === '/meihua') return 'meihua'
  if (path === '/liuyao') return 'liuyao'
  if (path === '/ziwei') return 'ziwei'
  if (path.startsWith('/report') || path.startsWith('/reading') || path.startsWith('/deep-report')) return 'readings'
  if (path === '/history') return 'history'
  if (path === '/profile') {
    const tab = query.tab
    if (tab === 'history' || tab === 'favorites') return 'history'
    return 'profiles'
  }
  if (path === '/about') return 'about'
  if (path === '/almanac') return 'almanac'
  if (path === '/invite') return 'invite'
  return ''
}
