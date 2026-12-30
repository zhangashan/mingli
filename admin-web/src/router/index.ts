import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { session } from '@/api/session'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    public?: boolean
  }
}

/**
 * 后台菜单与路由集中在此定义。后续新增页面（用户管理、站点配置、礼品码、数据报表等）
 * 只需在 children 中追加一项；「次数与邀请」已预留 /quota 位置。
 */
export const menuRoutes: RouteRecordRaw[] = [
  { path: 'stats', name: 'stats', component: () => import('@/views/StatsView.vue'), meta: { title: '流量看板' } },
  { path: 'users', name: 'users', component: () => import('@/views/UsersView.vue'), meta: { title: '用户与防刷' } },
  { path: 'quota', name: 'quota', component: () => import('@/views/QuotaInviteView.vue'), meta: { title: '次数与邀请' } },
  { path: 'site-config', name: 'site-config', component: () => import('@/views/SiteConfigView.vue'), meta: { title: '站点配置' } },
  { path: 'gift-codes', name: 'gift-codes', component: () => import('@/views/GiftCodesView.vue'), meta: { title: '礼品码管理' } },
  { path: 'reports', name: 'reports', component: () => import('@/views/ReportsView.vue'), meta: { title: '数据报表' } },
  { path: 'modules', name: 'modules', component: () => import('@/views/ModulesView.vue'), meta: { title: '功能开关' } },
  { path: 'content-switches', name: 'content-switches', component: () => import('@/views/ContentSwitchesView.vue'), meta: { title: '内容显示控制' } },
  { path: 'ziwei-rules', name: 'ziwei-rules', component: () => import('@/views/ZiweiRulesView.vue'), meta: { title: '紫微规则库' } },
  { path: 'announcements', name: 'announcements', component: () => import('@/views/AnnouncementsView.vue'), meta: { title: '公告管理' } },
  { path: 'feedback', name: 'feedback', component: () => import('@/views/FeedbackView.vue'), meta: { title: '留言反馈' } },
  { path: 'content', name: 'content', component: () => import('@/views/ContentView.vue'), meta: { title: '公告与分享' } },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { title: '管理员登录', public: true } },
    {
      path: '/',
      component: () => import('@/layouts/AdminLayout.vue'),
      children: [
        { path: '', redirect: { name: 'stats' } },
        ...menuRoutes,
        // 兼容用户站旧后台地址 /admin?tab=stats|users|content
        {
          path: 'admin',
          redirect: (to) => {
            const tab = typeof to.query.tab === 'string' ? to.query.tab : ''
            return { name: ['stats', 'users', 'content'].includes(tab) ? tab : 'stats' }
          },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (to.name === 'login' && session.accessToken) {
      if (!auth.user) await auth.fetchMe().catch(() => null)
      if (auth.isAdmin) return { path: '/' }
    }
    return true
  }
  if (!session.accessToken) return { path: '/login', query: { redirect: to.fullPath } }
  if (!auth.user) await auth.fetchMe().catch(() => null)
  if (!session.accessToken) return { path: '/login', query: { redirect: to.fullPath } }
  if (!auth.isAdmin) {
    auth.clear()
    return { path: '/login', query: { denied: '1' } }
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${String(to.meta.title)} · 知微札记管理后台` : '知微札记 · 管理后台'
})

export default router
