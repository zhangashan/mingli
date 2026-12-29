<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import Icon from '@/components/ui/Icon.vue'
import { useAnnouncementStore } from '@/stores/announcements'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { oneLine } from '@/utils/announcement'

const route = useRoute()
const site = useSiteConfigStore()
const notices = useAnnouncementStore()
const inAdmin = computed(() => route.path === '/admin' || route.path.startsWith('/admin/'))
const maintenanceVisible = computed(() => site.config.maintenanceMode && !inAdmin.value && route.path !== '/auth')
const notice = computed(() => (inAdmin.value ? null : notices.banner))
const maintenanceText = computed(() => site.config.maintenanceMessage.trim() || '站点正在维护中，部分功能可能暂时不可用，敬请谅解。')
</script>

<template>
  <div v-if="maintenanceVisible || notice" class="site-banners">
    <div v-if="maintenanceVisible" class="banner maintenance" role="alert">
      <span class="seal solid" aria-hidden="true">维护</span>
      <p>{{ maintenanceText }}</p>
    </div>
    <div v-if="notice" class="banner announcement thin" role="status">
      <span class="seal gold" aria-hidden="true">修</span>
      <p><b>{{ notice.title }}</b><span class="brief"><span class="sep" aria-hidden="true">｜</span>{{ oneLine(notice.content) }}</span></p>
      <RouterLink :to="'/notices/' + notice.id" class="more">详情</RouterLink>
      <button type="button" class="close" aria-label="关闭维护公告" @click="notices.closeBanner(notice.id)"><Icon name="close" :size="16" /></button>
    </div>
  </div>
</template>

<style scoped>
.site-banners { position: relative; z-index: 20; }
.banner { display: flex; align-items: center; gap: 12px; padding: 8px max(16px, env(safe-area-inset-right)) 8px max(16px, env(safe-area-inset-left)); font-size: 14px; }
.banner p { margin: 0; flex: 1; min-width: 0; line-height: 1.6; word-break: break-word; }
.banner .seal { flex: none; font-size: 12px; }
.announcement { background: linear-gradient(90deg, #fbf6ea, var(--gold-bg)); color: #6b4f24; border-bottom: 1px solid rgba(184, 139, 74, 0.45); box-shadow: inset 0 -1px 0 rgba(212, 178, 122, 0.35); }
.maintenance { background: linear-gradient(90deg, var(--cinnabar-d), var(--cinnabar)); color: #fbf1e3; border-bottom: 1px solid rgba(0, 0, 0, 0.15); }
.maintenance .seal.solid { background: #fbf1e3; color: var(--cinnabar-d); box-shadow: none; }
.close { flex: none; width: 32px; height: 32px; display: grid; place-items: center; border: 0; border-radius: 50%; background: transparent; color: #8f6a33; }
.close:hover { background: rgba(184, 139, 74, 0.18); }
.thin { padding-top: 4px; padding-bottom: 4px; }
.thin p { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.thin .close { width: 28px; height: 28px; }
.sep { opacity: 0.5; margin: 0 4px; }
.more { flex: none; color: var(--cinnabar); text-decoration: underline; text-underline-offset: 3px; }
@media (max-width: 860px) {
  .thin { padding-top: 2px; padding-bottom: 2px; }
  .thin .close { width: 36px; height: 36px; }
  .more { padding: 6px 2px; }
  .brief { display: none; }
  .banner { padding-top: 8px; font-size: 13px; gap: 8px; }
  .close { width: 40px; height: 40px; }
}
</style>
