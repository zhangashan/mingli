import { createRouter, createWebHistory } from 'vue-router'
import AppLayout from '@/components/layout/AppLayout.vue'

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
        { path: 'report/:recordId', name: 'report', component: () => import('@/views/ReportView.vue'), meta: { title: '排盘报告' } },
        { path: 'reading/:topic', name: 'reading', component: () => import('@/views/ReportView.vue'), meta: { title: '专题研读' } },
        { path: 'xiaoliuren', name: 'xiaoliuren', component: () => import('@/views/XiaoLiuRenView.vue'), meta: { title: '小六壬' } },
        { path: 'meihua', name: 'meihua', component: () => import('@/views/MeihuaView.vue'), meta: { title: '梅花易数' } },
        { path: 'liuyao', name: 'liuyao', component: () => import('@/views/LiuyaoView.vue'), meta: { title: '六爻' } },
        { path: 'history', redirect: { path: '/profile', query: { tab: 'history' } } },
        { path: 'invite', name: 'invite', component: () => import('@/views/InviteView.vue'), meta: { title: '我的邀请' } },
        { path: 'profile', name: 'profile', component: () => import('@/views/ProfileView.vue'), meta: { title: '个人中心' } },
        { path: 'about', name: 'about', component: () => import('@/views/AboutView.vue'), meta: { title: '典籍依据' } },
      ],
    },
    { path: '/register', redirect: (to) => ({ path: '/auth', query: { ...to.query, mode: 'register' } }) },
    { path: '/auth', name: 'auth', component: () => import('@/views/AuthView.vue'), meta: { title: '登录注册' } },
    { path: '/share/:shareCode', name: 'share', component: () => import('@/views/ShareView.vue'), meta: { title: '分享报告' } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.afterEach((to) => {
  document.title = to.name === 'landing'
    ? '知微札记 · 传统历法与古籍研习笔记'
    : `${String(to.meta.title ?? '')} · 知微札记`
})

export default router
