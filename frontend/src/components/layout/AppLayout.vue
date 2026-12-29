<script setup lang="ts">
import { computed, defineAsyncComponent, watch } from 'vue'
import { useRoute } from 'vue-router'
import NoticeBell from '@/components/notice/NoticeBell.vue'
import QuotaBadge from '@/components/quota/QuotaBadge.vue'
import { useQuotaStore } from '@/stores/quota'
import Icon from '@/components/ui/Icon.vue'
import { useIsMobile } from '@/composables/useMedia'
import { useAuthStore } from '@/stores/auth'
import { useUiStore } from '@/stores/ui'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { MODULE_DISABLED_TEXT, modulesOfPath } from '@/utils/modules'
import FooterLinks from './FooterLinks.vue'
import ModuleClosed from './ModuleClosed.vue'
import Sidebar from './Sidebar.vue'
import SpeedDial from './SpeedDial.vue'

// 仅开发环境加载 Mock/后端切换入口；生产构建中该分支被静态消除，ModeSwitch 不会打包进产物
const ModeSwitch = import.meta.env.DEV ? defineAsyncComponent(() => import('./ModeSwitch.vue')) : null

const route = useRoute()
const ui = useUiStore()
const auth = useAuthStore()
const mobile = useIsMobile()
const site = useSiteConfigStore()
const extras = useSiteExtrasStore()
const closed = computed(() => extras.closedFor(route.fullPath, modulesOfPath(route.path, String(route.query.topic ?? ''))))
const title = computed(() => (closed.value ? MODULE_DISABLED_TEXT : String(route.meta.title ?? '知微札记')))
const crumb = computed(() => (closed.value && mobile.value ? '暂未开放' : title.value))
const isTiaoHou = computed(() => route.path === '/bazi' && String(route.query.topic ?? '').toUpperCase() === 'TIAO_HOU')
const isBazi = computed(() => route.path === '/bazi' && !isTiaoHou.value)
const quota = useQuotaStore()
watch(() => route.fullPath, () => {
  ui.drawerOpen = false
  quota.refreshIfStale()
  site.refreshIfStale()
})
watch(mobile, () => (ui.drawerOpen = false))
</script>

<template>
  <div class="shell">
    <a class="skip" href="#main">跳到主要内容</a>
    <Sidebar v-if="!mobile" />
    <Transition name="drawer">
      <div v-if="mobile && ui.drawerOpen" class="drawer-mask" @click.self="ui.drawerOpen = false" @keydown.esc="ui.drawerOpen = false">
        <Sidebar drawer role="dialog" aria-modal="true" @navigate="ui.drawerOpen = false" />
      </div>
    </Transition>
    <div class="main">
      <header class="topbar">
        <button v-if="mobile" type="button" class="icon-btn" aria-label="打开菜单" :aria-expanded="ui.drawerOpen" @click="ui.drawerOpen = true"><Icon name="menu" :size="22" /></button>
        <span class="crumb serif">{{ crumb }}</span>
        <nav class="quicknav" aria-label="快捷导航">
          <RouterLink to="/" exact-active-class="on">首页</RouterLink>
          <RouterLink v-if="extras.isOn('BAZI')" to="/bazi" :class="{ on: isBazi }">八字排盘</RouterLink>
          <RouterLink v-if="extras.isOn('QIONGTONG')" :to="{ path: '/bazi', query: { topic: 'TIAO_HOU' } }" :class="{ on: isTiaoHou }">穷通调候</RouterLink>
          <RouterLink v-if="extras.isOn('XIAOLIUREN')" to="/xiaoliuren" exact-active-class="on">小六壬</RouterLink>
          <RouterLink v-if="extras.isOn('MEIHUA')" to="/meihua" exact-active-class="on">梅花易数</RouterLink>
          <RouterLink v-if="extras.isOn('LIUYAO')" to="/liuyao" exact-active-class="on">六爻</RouterLink>
        </nav>
        <span class="spacer" />
        <QuotaBadge />
        <NoticeBell />
        <ModeSwitch v-if="ModeSwitch" />
        <RouterLink v-if="!auth.isLoggedIn" to="/auth" class="btn btn-ink login">登录</RouterLink>
        <template v-else>
          <RouterLink v-if="auth.user?.role === 'ADMIN'" to="/admin" class="btn admin-entry" exact-active-class="on">管理后台</RouterLink>
          <RouterLink to="/profile" class="icon-btn" aria-label="个人中心"><Icon name="user" /></RouterLink>
        </template>
      </header>
      <main id="main" tabindex="-1">
        <RouterView v-slot="{ Component }">
          <Transition name="rise" mode="out-in"><ModuleClosed v-if="closed" key="module-closed" :module="closed.module" /><component :is="Component" v-else /></Transition>
        </RouterView>
      </main>
      <footer v-if="route.name !== 'landing'" class="site-foot muted small">
        <span>知微札记 · zhiweizj.site</span>
        <span class="dot" aria-hidden="true">·</span>
        <span>传统历法与古籍研习笔记</span>
        <FooterLinks />
        <!-- ICP 备案号预留：下号后在此填写 -->
      </footer>
    </div>
    <SpeedDial />
  </div>
</template>

<style scoped>
.shell { display: flex; min-height: 100dvh; }
.main { flex: 1; min-width: 0; background-image: radial-gradient(rgba(150, 120, 80, 0.05) 1px, transparent 1px); background-size: 6px 6px; }
main { outline: none; }
.skip { position: fixed; left: -999px; top: 8px; z-index: 300; background: var(--ink); color: #fff; padding: 8px 12px; }
.skip:focus { left: 8px; }
.topbar { position: sticky; top: 0; z-index: 15; height: 60px; display: flex; align-items: center; gap: 10px; padding: 0 32px;
  background: rgba(246, 242, 233, 0.88); backdrop-filter: blur(10px); border-bottom: 1px solid var(--line); }
.crumb { font-size: 17px; letter-spacing: 0.12em; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; min-width: 0; }
.admin-entry { min-height: 34px; padding: 0 12px; font-size: 13px; border-color: rgba(184, 139, 74, 0.5); color: #8f6a33; }
.admin-entry.on { background: var(--gold-bg); }
.login { min-height: 34px; padding: 0 14px; }
.quicknav { display: flex; gap: 4px; margin-left: 18px; }
.quicknav a { font-family: var(--serif); font-size: 14px; letter-spacing: 0.08em; padding: 5px 12px; border-radius: 999px; color: var(--muted); border: 1px solid transparent; white-space: nowrap; transition: all 0.2s; }
.quicknav a:hover { color: var(--cinnabar); }
.quicknav a.on { color: var(--cinnabar); border-color: rgba(166, 52, 41, 0.35); background: var(--cinnabar-bg); }
@media (max-width: 860px) { .quicknav { display: none; } }
.drawer-mask { position: fixed; inset: 0; z-index: 80; background: rgba(22, 21, 19, 0.5); }
.drawer-enter-active, .drawer-leave-active { transition: opacity 0.25s; }
.drawer-enter-active :deep(.sidebar), .drawer-leave-active :deep(.sidebar) { transition: transform 0.32s var(--ease); }
.drawer-enter-from, .drawer-leave-to { opacity: 0; }
.drawer-enter-from :deep(.sidebar), .drawer-leave-to :deep(.sidebar) { transform: translateX(-100%); }
@media (max-width: 860px) {
  .topbar { height: calc(56px + env(safe-area-inset-top)); padding: env(safe-area-inset-top) 8px 0; gap: 4px; }
  .login { min-height: 44px; padding: 0 12px; }
  .crumb { font-size: 16px; letter-spacing: 0.04em; }
  .topbar { gap: 2px; }
  .topbar .icon-btn { width: 40px; flex: none; }
  .admin-entry { min-height: 40px; padding: 0 10px; }
}

.site-foot {
  display: flex; flex-wrap: wrap; justify-content: center; align-items: center; gap: 6px 8px;
  margin: 8px 24px 18px; padding: 10px 12px 12px;
  border-top: 1px dashed var(--line); letter-spacing: 0.06em; text-align: center;
}
.site-foot .dot { opacity: 0.55; }
@media (max-width: 860px) {
  .site-foot { margin: 4px 14px calc(18px + env(safe-area-inset-bottom)); padding-bottom: 10px; font-size: 12px; }
  /* 移动端页脚链接避开悬浮按钮与固定底栏 */
  .site-foot .foot-links { padding: 0 48px; gap: 0 10px; }
  .main:has(.bottom-bar) .site-foot { padding-bottom: 84px; }
}
</style>
