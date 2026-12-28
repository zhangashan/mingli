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
        { path: '', name: 'home', component: () => import('@/views/HomeView.vue'), meta: { title: '快速排盘' } },
        { path: 'report/:recordId', name: 'report', component: () => import('@/views/ReportView.vue'), meta: { title: '命盘报告' } },
        { path: 'reading/:topic', name: 'reading', component: () => import('@/views/ReportView.vue'), meta: { title: '专项推算' } },
        { path: 'profile', name: 'profile', component: () => import('@/views/ProfileView.vue'), meta: { title: '个人中心' } },
        { path: 'about', name: 'about', component: () => import('@/views/AboutView.vue'), meta: { title: '典籍说明' } },
      ],
    },
    { path: '/auth', name: 'auth', component: () => import('@/views/AuthView.vue'), meta: { title: '登录注册' } },
    { path: '/share/:shareCode', name: 'share', component: () => import('@/views/ShareView.vue'), meta: { title: '分享报告' } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.afterEach((to) => {
  document.title = `${String(to.meta.title ?? '')} · 观象 Foresight`
})

export default router
