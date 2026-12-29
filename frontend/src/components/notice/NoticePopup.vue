<script setup lang="ts">
import { computed, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import type { Announcement } from '@/api/announcements'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Icon from '@/components/ui/Icon.vue'
import { useOverlay } from '@/composables/useOverlay'
import { useAnnouncementStore } from '@/stores/announcements'
import { useQuotaStore } from '@/stores/quota'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useUiStore } from '@/stores/ui'
import { noticeTime } from '@/utils/announcement'
import NoticeBody from './NoticeBody.vue'
import NoticeSeal from './NoticeSeal.vue'

const store = useAnnouncementStore()
const route = useRoute()
const quota = useQuotaStore()
const site = useSiteConfigStore()
const extras = useSiteExtrasStore()
const ui = useUiStore()
const shown = shallowRef<Announcement | null>(null)
const ready = ref(false)
const panel = ref<HTMLElement>()

// 登录注册、协议阅读、公告中心与后台不打扰，离开后再弹
const quiet = computed(() => /^\/(admin|auth|terms|privacy|disclaimer|notices)(\/|$)/.test(route.path))
const busy = computed(() => !!quota.exhausted || extras.contactOpen || !!ui.profileEditor || ui.drawerOpen || site.config.maintenanceMode)
const otherOverlay = () => !!document.querySelector('[aria-modal="true"], .bell-panel')

let timer = 0
function tryShow() {
  clearTimeout(timer)
  if (!ready.value || shown.value || !store.popup || quiet.value || busy.value) return
  // 留出间隔，等页面上的其他弹窗先出现
  timer = window.setTimeout(() => {
    if (quiet.value || busy.value || !store.popup) return
    if (otherOverlay()) return tryShow()
    shown.value = store.popup
  }, 800)
}
void site.load().then(() => {
  ready.value = true
  tryShow()
})
watch([() => store.popup, quiet, busy], tryShow)
onBeforeUnmount(() => clearTimeout(timer))

function close() {
  if (!shown.value) return
  store.closePopup(shown.value.id)
  shown.value = null
}
// 弹出期间出现其他全局弹窗时让位，不记为已读
watch(busy, (b) => { if (b) shown.value = null })
watch(quiet, (q) => { if (q) close() })
useOverlay(computed(() => !!shown.value), panel, close)
</script>

<template>
  <Teleport to="body">
    <Transition name="fade">
      <div v-if="shown" class="mask" @click.self="close">
        <section ref="panel" class="pop" role="dialog" aria-modal="true" aria-labelledby="notice-pop-title" tabindex="-1">
          <button type="button" class="icon-btn x" aria-label="关闭" @click="close"><Icon name="close" /></button>
          <header>
            <NoticeSeal type="IMPORTANT" large />
            <span class="kicker">重要公告</span>
            <h2 id="notice-pop-title">{{ shown.title }}</h2>
            <time :datetime="shown.publishedAt">{{ noticeTime(shown.publishedAt) }}</time>
          </header>
          <CloudDivider />
          <div class="scroll" tabindex="0"><NoticeBody :text="shown.content" /></div>
          <footer>
            <RouterLink :to="'/notices/' + shown.id" class="btn" @click="close">查看详情</RouterLink>
            <button type="button" class="btn btn-primary" @click="close">我知道了</button>
          </footer>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.mask { position: fixed; inset: 0; z-index: 100; display: grid; place-items: center; padding: 20px; background: rgba(22, 21, 19, 0.5); backdrop-filter: blur(2px); }
.pop { position: relative; width: min(480px, 100%); max-height: calc(100dvh - 40px); display: flex; flex-direction: column; gap: 14px; padding: 28px 30px 24px; background: var(--card); border: 1px solid var(--line-2); border-top: 3px solid var(--cinnabar); border-radius: 6px; box-shadow: 0 20px 60px rgba(0, 0, 0, 0.28); outline: none; }
.pop::before { content: ""; position: absolute; inset: 6px; border: 1px solid rgba(184, 139, 74, 0.25); border-radius: 3px; pointer-events: none; }
.x { position: absolute; top: 10px; right: 10px; color: var(--muted); }
header { display: flex; flex-direction: column; align-items: center; gap: 6px; text-align: center; }
.kicker { font: 12px/1.6 var(--serif); letter-spacing: 0.3em; color: var(--cinnabar); }
h2 { font-size: 21px; line-height: 1.45; overflow-wrap: anywhere; }
time { font-size: 12px; color: var(--muted); }
.scroll { min-height: 0; max-height: min(36dvh, 300px); overflow-y: auto; overscroll-behavior: contain; padding-right: 8px; font-size: 14px; }
footer { display: flex; justify-content: flex-end; gap: 10px; padding-top: 14px; border-top: 1px dashed var(--line-2); }
@media (max-width: 860px) {
  .pop { padding: 24px 20px 20px; gap: 12px; }
  h2 { font-size: 19px; }
  footer .btn { flex: 1; min-height: 44px; }
}
</style>
