import type { RouteLocationRaw } from 'vue-router'
import type { IconName } from '@/components/ui/icons'

export interface NavItem {
  id: string
  label: string
  icon: IconName
  to: RouteLocationRaw
}

export const NAV_ITEMS: NavItem[] = [
  { id: 'home', label: '快速排盘', icon: 'home', to: '/' },
  { id: 'readings', label: '专项推算', icon: 'book', to: '/reading/overall' },
  { id: 'profiles', label: '命盘档案', icon: 'folder', to: { path: '/profile', query: { tab: 'profiles' } } },
  { id: 'history', label: '测算记录', icon: 'history', to: { path: '/profile', query: { tab: 'history' } } },
  { id: 'favorites', label: '我的收藏', icon: 'star', to: { path: '/profile', query: { tab: 'favorites' } } },
  { id: 'profile', label: '个人中心', icon: 'user', to: '/profile' },
  { id: 'about', label: '典籍说明', icon: 'info', to: '/about' },
]

export function activeNav(path: string, tab: unknown): string {
  if (path === '/') return 'home'
  if (path.startsWith('/report') || path.startsWith('/reading')) return 'readings'
  if (path === '/profile') return tab === 'profiles' || tab === 'history' || tab === 'favorites' ? tab : 'profile'
  if (path === '/about') return 'about'
  return ''
}
