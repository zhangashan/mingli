import { createRouter, createWebHistory } from 'vue-router'
import AppLayout from '@/components/layout/AppLayout.vue'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { MODULE_DISABLED_TEXT, modulesOfPath } from '@/utils/modules'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: (_to, _from, saved) => saved ?? { top: 0 },
  routes: [
    {
      path: '/',
      component: AppLayout,
      children: [
        { path: '', name: 'landing', component: () => import('@/views/LandingView.vue'), meta: { title: '首页' } },
        { path: 'bazi', name: 'bazi', component: () => import('@/views/HomeView.vue'), meta: { title: '干支历法排盘' } },
        { path: 'hepan', name: 'hepan', component: () => import('@/views/HepanView.vue'), meta: { title: '八字合盘' } },
        { path: 'report/:recordId', name: 'report', component: () => import('@/views/ReportView.vue'), meta: { title: '排盘报告' } },
        { path: 'deep-report', name: 'deep-report', component: () => import('@/views/DeepReportView.vue'), meta: { title: '八字深度报告' } },
        { path: 'reading/:topic', name: 'reading', component: () => import('@/views/ReportView.vue'), meta: { title: '专题研读' } },
        { path: 'xiaoliuren', name: 'xiaoliuren', component: () => import('@/views/XiaoLiuRenView.vue'), meta: { title: '小六壬' } },
        { path: 'meihua', name: 'meihua', component: () => import('@/views/MeihuaView.vue'), meta: { title: '梅花易数' } },
        { path: 'liuyao', name: 'liuyao', component: () => import('@/views/LiuyaoView.vue'), meta: { title: '六爻' } },
        { path: 'ziwei', name: 'ziwei', component: () => import('@/views/ZiweiView.vue'), meta: { title: '紫微斗数' } },
        { path: 'history', redirect: { path: '/profile', query: { tab: 'history' } } },
        { path: 'notices/:id?', name: 'notices', component: () => import('@/views/NoticesView.vue'), meta: { title: '公告中心' } },
        { path: 'invite', name: 'invite', component: () => import('@/views/InviteView.vue'), meta: { title: '我的邀请' } },
        { path: 'profile', name: 'profile', component: () => import('@/views/ProfileView.vue'), meta: { title: '个人中心' } },
        { path: 'history/:id(\\d+)', name: 'history-detail', component: () => import('@/views/HistoryDetailView.vue'), meta: { title: '测算历史详情' } },
        { path: 'feedback', name: 'feedback', component: () => import('@/views/FeedbackView.vue'), meta: { title: '留言反馈' } },
        { path: 'almanac', name: 'almanac', component: () => import('@/views/AlmanacView.vue'), meta: { title: '干支历与节气' } },
        { path: 'about', name: 'about', component: () => import('@/views/AboutView.vue'), meta: { title: '典籍依据' } },
        { path: 'terms', name: 'terms', component: () => import('@/views/LegalView.vue'), meta: { title: '用户协议' } },
        { path: 'privacy', name: 'privacy', component: () => import('@/views/LegalView.vue'), meta: { title: '隐私政策' } },
        { path: 'disclaimer', name: 'disclaimer', component: () => import('@/views/LegalView.vue'), meta: { title: '免责声明' } },
      ],
    },
    { path: '/register', redirect: (to) => ({ path: '/auth', query: { ...to.query, mode: 'register' } }) },
    { path: '/auth', name: 'auth', component: () => import('@/views/AuthView.vue'), meta: { title: '登录注册' } },
    { path: '/share/:shareCode', name: 'share', component: () => import('@/views/ShareView.vue'), meta: { title: '分享报告' } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to, from) => {
  const extras = useSiteExtrasStore()
  if (to.fullPath !== from.fullPath) extras.unblock()
  const needed = modulesOfPath(to.path, String(to.query.topic ?? ''))
  // 板块守卫：等开关就绪（有超时，失败按全开），已关闭时保留原地址，由 AppLayout 显示空状态页
  if (needed.length) await useSiteConfigStore().load()
  return true
})

router.afterEach((to) => {
  if (!useSiteExtrasStore().canVisit(modulesOfPath(to.path, String(to.query.topic ?? '')))) {
    document.title = `${MODULE_DISABLED_TEXT} · 知微札记`
    return
  }
  document.title = to.name === 'landing'
    ? '知微札记 · 传统历法与古籍研习笔记'
    : `${String(to.meta.title ?? '')} · 知微札记`
})

export default router
