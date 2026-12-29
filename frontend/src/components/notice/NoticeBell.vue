<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, useTemplateRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import Icon from '@/components/ui/Icon.vue'
import Modal from '@/components/ui/Modal.vue'
import { useIsMobile } from '@/composables/useMedia'
import { useAnnouncementStore } from '@/stores/announcements'
import { useSiteConfigStore } from '@/stores/siteConfig'
import NoticeList from './NoticeList.vue'

const store = useAnnouncementStore()
const site = useSiteConfigStore()
const route = useRoute()
const mobile = useIsMobile()
const open = ref(false)
const root = useTemplateRef<HTMLElement>('root')
const trigger = useTemplateRef<HTMLButtonElement>('trigger')
const panel = useTemplateRef<HTMLElement>('panel')
const label = computed(() => (store.unreadCount ? '公告，' + store.unreadCount + ' 条未读' : '公告'))

const links = () => [...(panel.value?.querySelectorAll<HTMLElement>('a') ?? [])]
async function show(focus: boolean) {
  open.value = true
  site.refreshIfStale()
  if (focus && !mobile.value) {
    await nextTick()
    links()[0]?.focus()
  }
}
function hide(restore = false) {
  open.value = false
  if (restore) trigger.value?.focus()
}
// detail 为 0 表示由键盘触发
const toggle = (e: MouseEvent) => (open.value ? hide() : show(e.detail === 0))

function onKey(e: KeyboardEvent) {
  if (mobile.value) return
  if (e.key === 'Escape' && open.value) {
    e.stopPropagation()
    hide(true)
    return
  }
  if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return
  e.preventDefault()
  if (!open.value) return void show(true)
  const all = links()
  const i = all.indexOf(document.activeElement as HTMLElement)
  const step = e.key === 'ArrowDown' ? 1 : -1
  all[i < 0 ? (step > 0 ? 0 : all.length - 1) : (i + step + all.length) % all.length]?.focus()
}
function onOutside(e: PointerEvent) {
  if (!root.value?.contains(e.target as Node)) hide()
}
function onFocusOut(e: FocusEvent) {
  const to = e.relatedTarget as Node | null
  if (!mobile.value && to && !root.value?.contains(to)) hide()
}
const unbind = () => document.removeEventListener('pointerdown', onOutside)
watch(open, (v) => {
  unbind()
  if (v && !mobile.value) document.addEventListener('pointerdown', onOutside)
})
watch([() => route.fullPath, mobile], () => hide())
onBeforeUnmount(unbind)
</script>

<template>
  <div v-if="store.available" ref="root" class="bell" @keydown="onKey" @focusout="onFocusOut">
    <button ref="trigger" type="button" class="icon-btn trigger" :class="{ on: open }" :aria-label="label" :title="label" :aria-expanded="open" @click="toggle">
      <Icon name="bell" />
      <i v-if="store.unreadCount" class="unread" aria-hidden="true" />
    </button>
    <Modal v-if="mobile" :open="open" title="公告" variant="sheet" @close="hide()">
      <div class="sheet-list"><NoticeList :items="store.recent" @pick="hide()" /></div>
      <template #footer><RouterLink to="/notices" class="btn" @click="hide()">查看全部{{ store.hiddenUnread ? '（另有 ' + store.hiddenUnread + ' 条未读）' : '' }}</RouterLink></template>
    </Modal>
    <Transition v-else name="fade">
      <section v-if="open" ref="panel" class="panel bell-panel" aria-label="最近公告">
        <header><b>公告</b><span class="muted small">{{ store.unreadCount ? store.unreadCount + ' 条未读' : '已全部读过' }}</span></header>
        <NoticeList :items="store.recent" @pick="hide()" />
        <RouterLink to="/notices" class="all" @click="hide()">查看全部{{ store.hiddenUnread ? '（另有 ' + store.hiddenUnread + ' 条未读）' : '' }}<Icon name="chevron" :size="14" /></RouterLink>
      </section>
    </Transition>
  </div>
</template>

<style scoped>
.bell { position: relative; flex: none; }
.trigger { position: relative; }
.trigger.on { background: var(--paper-2); color: var(--ink); }
.unread { position: absolute; top: 7px; right: 8px; width: 9px; height: 9px; border-radius: 50%; background: #c0392b; box-shadow: 0 0 0 2px var(--paper); }
.panel { position: absolute; top: calc(100% + 10px); right: -8px; z-index: 70; width: 360px; background: var(--card); border: 1px solid var(--line-2); border-top: 2px solid var(--gold); border-radius: 6px; box-shadow: 0 12px 32px rgba(60, 45, 25, 0.18); overflow: hidden; }
header { display: flex; align-items: baseline; justify-content: space-between; padding: 12px 16px 10px; border-bottom: 1px solid var(--line); }
header b { font-family: var(--serif); font-size: 16px; letter-spacing: 0.15em; }
.all { display: flex; align-items: center; justify-content: center; gap: 4px; min-height: 42px; border-top: 1px solid var(--line); background: rgba(184, 139, 74, 0.07); color: var(--cinnabar); font-size: 14px; letter-spacing: 0.1em; }
.all:hover, .all:focus-visible { background: var(--gold-bg); outline-offset: -2px; }
.sheet-list { margin: -8px -16px; }
@media (max-width: 860px) { .trigger { width: 40px; }
  .unread { top: 10px; right: 9px; } }
</style>
