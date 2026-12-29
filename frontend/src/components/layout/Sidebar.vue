<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/ui/Icon.vue'
import Taiji from '@/components/ui/Taiji.vue'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useReadingStore } from '@/stores/reading'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useUiStore } from '@/stores/ui'
import { TOPIC_GLYPH, parseTopic } from '@/utils/bazi'
import { NAV_ITEMS, activeNav, type NavItem } from './nav'

const props = defineProps<{ drawer?: boolean }>()
const emit = defineEmits<{ navigate: [] }>()
const route = useRoute()
const router = useRouter()
const ui = useUiStore()
const meta = useMetaStore()
const auth = useAuthStore()
const reading = useReadingStore()
const isAdmin = computed(() => auth.isLoggedIn && auth.user?.role === 'ADMIN')

const collapsed = computed(() => !props.drawer && ui.collapsed)
const active = computed(() => activeNav(route.path, route.query))
const activeTopic = computed(() => (route.path.startsWith('/reading/') ? parseTopic(route.params.topic) : route.path.startsWith('/report/') ? reading.current?.report.topic : null))

const extras = useSiteExtrasStore()
// 专项推算归属八字；穷通调候有独立入口
const topics = computed(() => extras.filterTopics(meta.topics))
const allItems = computed<NavItem[]>(() => {
  const rank = (id: string) => {
    const i = ui.order.indexOf(id)
    if (i !== -1) return i
    // 新入口插在默认顺序中前一项之后，避免被排到已保存菜单的末尾
    const at = NAV_ITEMS.findIndex((n) => n.id === id)
    const prev = at > 0 ? ui.order.indexOf(NAV_ITEMS[at - 1].id) : -1
    return prev !== -1 ? prev + 0.5 : 100 + at
  }
  return [...NAV_ITEMS].sort((a, b) => rank(a.id) - rank(b.id))
})
const items = computed(() => allItems.value.filter((n) => extras.canOpen(n.to)))

const expanded = ref(active.value === 'readings')
watch(active, (v) => {
  if (v === 'readings' && !collapsed.value) expanded.value = true
})

function go(item: NavItem) {
  if (item.id === 'readings') {
    if (collapsed.value) {
      toggleFlyout()
      return
    }
    expanded.value = !expanded.value
    return
  }
  router.push(item.to)
  emit('navigate')
}
function goTopic(topic: string) {
  closeFlyout()
  router.push(`/reading/${topic.toLowerCase()}`)
  emit('navigate')
}

/* Sliding indicator */
const list = ref<HTMLElement>()
const indicator = ref({ y: 0, h: 0, show: false })
function measure() {
  const root = list.value
  if (!root) return
  const target = root.querySelector<HTMLElement>('[data-active="true"]')
  if (!target || target.offsetParent === null) {
    indicator.value.show = false
    return
  }
  const top = target.getBoundingClientRect().top - root.getBoundingClientRect().top + root.scrollTop
  indicator.value = { y: top, h: target.offsetHeight, show: true }
}
let ro: ResizeObserver | undefined
let remeasure = 0
watch([active, activeTopic, expanded, collapsed, items], () => {
  nextTick(measure)
  // 入口随板块开关增减时，等离场与排序动画结束后再校准指示条
  clearTimeout(remeasure)
  remeasure = window.setTimeout(measure, 500)
})
onBeforeUnmount(() => clearTimeout(remeasure))
const subActive = computed(() => active.value === 'readings' && expanded.value && !collapsed.value && !!activeTopic.value)

/* Flyout */
const flyout = ref<{ top: number } | null>(null)
const flyoutEl = ref<HTMLElement>()
const readingsBtn = ref<HTMLElement>()
let flyTimer = 0
function openFlyout(focus = false) {
  clearTimeout(flyTimer)
  if (!collapsed.value || !readingsBtn.value) return
  const r = readingsBtn.value.getBoundingClientRect()
  flyout.value = { top: Math.max(12, Math.min(r.top - 8, window.innerHeight - 470)) }
  if (focus) nextTick(() => flyoutEl.value?.querySelector('button')?.focus())
}
function closeFlyout(restore = false) {
  clearTimeout(flyTimer)
  flyout.value = null
  if (restore) readingsBtn.value?.focus()
}
function scheduleClose() {
  clearTimeout(flyTimer)
  flyTimer = window.setTimeout(() => closeFlyout(), 180)
}
function toggleFlyout() {
  openFlyout(true)
}
function onDocClick(e: MouseEvent) {
  const t = e.target as Node
  if (flyout.value && !flyoutEl.value?.contains(t) && !readingsBtn.value?.contains(t)) closeFlyout()
}
watch(collapsed, () => closeFlyout())

/* Resize */
const resizing = ref(false)
const MIN = 200
const MAX = 360
function startResize(e: PointerEvent) {
  const startX = e.clientX
  const startW = ui.width
  resizing.value = true
  const move = (ev: PointerEvent) => (ui.width = Math.round(Math.min(MAX, Math.max(MIN, startW + ev.clientX - startX))))
  const up = () => {
    resizing.value = false
    window.removeEventListener('pointermove', move)
    window.removeEventListener('pointerup', up)
  }
  window.addEventListener('pointermove', move)
  window.addEventListener('pointerup', up)
}
function keyResize(e: KeyboardEvent) {
  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
    e.preventDefault()
    ui.width = Math.min(MAX, Math.max(MIN, ui.width + (e.key === 'ArrowRight' ? 16 : -16)))
  }
}

/* Drag reorder */
const dragging = ref<string | null>(null)
function reorder(fromId: string, toIndex: number) {
  const ids = items.value.map((i) => i.id)
  const from = ids.indexOf(fromId)
  if (from === -1 || toIndex < 0 || toIndex >= ids.length || from === toIndex) return
  ids.splice(toIndex, 0, ...ids.splice(from, 1))
  // 被隐藏的入口保留在原位置
  const queue = [...ids]
  ui.order = allItems.value.map((n) => (extras.canOpen(n.to) ? queue.shift()! : n.id))
}
function onDragStart(e: DragEvent, id: string) {
  dragging.value = id
  e.dataTransfer?.setData('text/plain', id)
  if (e.dataTransfer) e.dataTransfer.effectAllowed = 'move'
}
function onDragEnter(index: number) {
  if (dragging.value) reorder(dragging.value, index)
}
function onItemKey(e: KeyboardEvent, id: string, index: number) {
  if (e.altKey && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) {
    e.preventDefault()
    reorder(id, index + (e.key === 'ArrowUp' ? -1 : 1))
    nextTick(() => list.value?.querySelector<HTMLElement>(`[data-id="${id}"]`)?.focus())
    return
  }
  if (e.key === 'ArrowUp' || e.key === 'ArrowDown') {
    e.preventDefault()
    const all = [...(list.value?.querySelectorAll<HTMLElement>('button:not([inert] button)') ?? [])]
    const i = all.indexOf(e.target as HTMLElement)
    all[(i + (e.key === 'ArrowDown' ? 1 : -1) + all.length) % all.length]?.focus()
  }
}

function setBtn(id: string, el: unknown) {
  if (id === 'readings') readingsBtn.value = el as HTMLElement
}

onMounted(() => {
  ro = new ResizeObserver(measure)
  if (list.value?.firstElementChild) ro.observe(list.value.firstElementChild)
  document.addEventListener('click', onDocClick)
  nextTick(measure)
})
onBeforeUnmount(() => {
  ro?.disconnect()
  document.removeEventListener('click', onDocClick)
  clearTimeout(flyTimer)
})
</script>

<template>
  <aside class="sidebar" :class="{ collapsed, drawer, resizing }" :style="drawer ? undefined : { width: (collapsed ? 72 : ui.width) + 'px' }" aria-label="主导航">
    <div class="wm-clip" aria-hidden="true"><Taiji class="watermark" :size="260" bagua /></div>
    <div class="brand">
      <RouterLink to="/" class="logo" aria-label="知微札记首页" @click="emit('navigate')">
        <span class="logo-mark"><Taiji :size="24" style="--taiji-bg: var(--cinnabar)" /></span>
        <span class="brand-text"><b>知微札记</b><small>zhiweizj.site</small></span>
      </RouterLink>
      <button v-if="drawer" type="button" class="icon-btn close" aria-label="关闭菜单" @click="emit('navigate')"><Icon name="close" /></button>
    </div>

    <div class="section-label">常用入口</div>
    <nav ref="list" class="nav" aria-label="菜单">
      <span class="indicator" aria-hidden="true" :style="{ transform: `translateY(${indicator.y}px)`, height: indicator.h + 'px', opacity: indicator.show ? 1 : 0 }" />
      <TransitionGroup tag="ul" name="sort" class="menu">
        <li v-for="(item, i) in items" :key="item.id" :class="{ dragging: dragging === item.id }"
          @dragenter.prevent="onDragEnter(i)" @dragover.prevent @drop.prevent="dragging = null">
          <button :ref="(el) => setBtn(item.id, el)" type="button" class="item" :data-id="item.id"
            :class="{ current: active === item.id }" :data-active="active === item.id && !subActive"
            :aria-current="active === item.id ? 'page' : undefined"
            :aria-expanded="item.id === 'readings' ? (collapsed ? !!flyout : expanded) : undefined"
            :aria-haspopup="item.id === 'readings' && collapsed ? 'menu' : undefined"
            :aria-label="collapsed ? item.label : undefined" :title="collapsed && item.id !== 'readings' ? item.label : undefined"
            :draggable="!drawer && !collapsed" @dragstart="onDragStart($event, item.id)" @dragend="dragging = null"
            @mouseenter="item.id === 'readings' && openFlyout()" @mouseleave="item.id === 'readings' && scheduleClose()"
            @keydown="onItemKey($event, item.id, i)" @click="go(item)">
            <Icon :name="item.icon" />
            <span class="text">{{ item.label }}<span v-if="item.badge" class="indep">{{ item.badge }}</span></span>
            <Icon v-if="item.id === 'readings'" name="chevron" :size="16" class="arrow" :class="{ open: expanded }" />
            <Icon v-else-if="!drawer" name="grip" :size="14" class="grip" />
          </button>
          <div v-if="item.id === 'readings'" class="sub" :class="{ open: expanded && !collapsed }" :inert="!(expanded && !collapsed)">
            <ul>
              <li v-for="(t, j) in topics" :key="t.topic" :style="{ '--i': j }">
                <button type="button" class="subitem" :class="{ current: activeTopic === t.topic }" :data-active="subActive && activeTopic === t.topic"
                  :aria-current="activeTopic === t.topic ? 'page' : undefined" @keydown="onItemKey($event, '', -1)" @click="goTopic(t.topic)">
                  <span class="glyph" aria-hidden="true">{{ TOPIC_GLYPH[t.topic] }}</span>{{ t.name }}<span v-if="t.topic === 'TIAO_HOU'" class="indep">独立</span>
                </button>
              </li>
            </ul>
          </div>
        </li>
      </TransitionGroup>
    </nav>

    <div class="foot">
      <RouterLink v-if="isAdmin" to="/admin" class="item admin-link" :class="{ current: route.path === '/admin' }" :aria-current="route.path === '/admin' ? 'page' : undefined" @click="emit('navigate')">
        <Icon name="settings" /><span class="text">管理后台</span>
      </RouterLink>
      <RouterLink :to="auth.isLoggedIn ? '/profile' : '/auth'" class="account" @click="emit('navigate')" :aria-label="auth.isLoggedIn ? '个人中心' : '登录'">
        <span class="avatar">{{ auth.isLoggedIn ? (auth.user?.nickname ?? '我').slice(0, 1) : '客' }}</span>
        <span class="text"><b>{{ auth.isLoggedIn ? auth.user?.nickname ?? '已登录' : '游客' }}</b><small>{{ auth.isLoggedIn ? '已登录' : '点击登录 / 注册' }}</small></span>
      </RouterLink>
      <button v-if="!drawer" type="button" class="item toggle" :aria-label="collapsed ? '展开侧边栏' : '收起侧边栏'" :aria-expanded="!collapsed" @click="ui.collapsed = !ui.collapsed">
        <Icon name="collapse" :class="{ flip: collapsed }" /><span class="text">收起侧栏</span>
      </button>
    </div>

    <div v-if="!drawer && !collapsed" class="resizer" role="separator" aria-orientation="vertical" aria-label="调整侧边栏宽度" tabindex="0"
      :aria-valuenow="ui.width" :aria-valuemin="MIN" :aria-valuemax="MAX" @pointerdown.prevent="startResize" @keydown="keyResize" @dblclick="ui.width = 248" />

    <Teleport to="body">
      <Transition name="fly">
        <div v-if="flyout" ref="flyoutEl" class="flyout" role="menu" aria-label="专项推算" :style="{ top: flyout.top + 'px' }"
          @mouseenter="openFlyout()" @mouseleave="scheduleClose" @keydown.esc.stop="closeFlyout(true)">
          <div class="fly-title">专项推算</div>
          <button v-for="t in topics" :key="t.topic" type="button" role="menuitem" class="subitem" :class="{ current: activeTopic === t.topic }" @click="goTopic(t.topic)">
            <span class="glyph" aria-hidden="true">{{ TOPIC_GLYPH[t.topic] }}</span>{{ t.name }}<span v-if="t.topic === 'TIAO_HOU'" class="indep">独立</span>
          </button>
        </div>
      </Transition>
    </Teleport>
  </aside>
</template>

<style scoped>
.sidebar { position: sticky; top: 0; height: 100dvh; flex: none; display: flex; flex-direction: column; color: #cfc5b3;
  background: linear-gradient(180deg, var(--ink-2), var(--ink)); border-right: 1px solid #2e2a25; transition: width 0.32s var(--ease); z-index: 20; }
.sidebar.resizing { transition: none; user-select: none; }
.sidebar.drawer { width: min(84vw, 300px); height: 100%; }
.watermark { position: absolute; bottom: 90px; left: 50%; margin-left: -130px; color: var(--gold); opacity: 0.05; pointer-events: none; }
.wm-clip { position: absolute; inset: 0; overflow: hidden; pointer-events: none; }
.brand { display: flex; align-items: center; justify-content: space-between; height: 68px; padding: 0 16px; overflow: hidden; flex: none; }
.logo { display: flex; align-items: center; gap: 12px; color: #f1e6cf; min-width: 0; }
.logo-mark { width: 40px; height: 40px; flex: none; display: grid; place-items: center; background: var(--cinnabar); color: #f6e9d2; border-radius: 6px;
  box-shadow: inset 0 0 0 2px var(--cinnabar), inset 0 0 0 3px rgba(246, 233, 210, 0.5); }
.brand-text { display: flex; flex-direction: column; line-height: 1.2; white-space: nowrap; transition: opacity 0.2s; }
.brand-text b { font-family: var(--serif); font-size: 18px; letter-spacing: 0.12em; }
.brand-text small { font-size: 10px; letter-spacing: 0.06em; color: var(--gold); }
.close { color: #cfc5b3; }
.section-label { padding: 8px 24px 6px; font-size: 11px; letter-spacing: 0.2em; color: #7d7466; white-space: nowrap; overflow: hidden; transition: opacity 0.2s; }
.nav { position: relative; flex: 1; overflow-y: auto; overflow-x: hidden; padding: 0 12px; scrollbar-width: none; }
.indicator { position: absolute; left: 12px; right: 12px; top: 0; border-radius: 8px; background: linear-gradient(90deg, rgba(166, 52, 41, 0.38), rgba(184, 139, 74, 0.08));
  transition: transform 0.38s var(--ease), height 0.3s var(--ease), opacity 0.2s; pointer-events: none; }
.indicator::before { content: ""; position: absolute; left: 0; top: 9px; bottom: 9px; width: 3px; border-radius: 2px; background: linear-gradient(var(--gold-l), var(--cinnabar)); }
.menu, .sub ul { list-style: none; margin: 0; padding: 0; }
.menu > li { position: relative; }
.item { width: 100%; display: flex; align-items: center; gap: 14px; height: 44px; padding: 0 14px; margin: 2px 0; border: 0; border-radius: 8px;
  background: transparent; color: inherit; white-space: nowrap; overflow: hidden; transition: color 0.2s, background 0.2s; }
.item:hover { color: #f3e8d2; background: rgba(255, 255, 255, 0.04); }
.item.current { color: #f6e3bf; }
.item.current > .icon:first-child { color: var(--gold-l); }
.text { flex: 1; text-align: left; overflow: hidden; text-overflow: ellipsis; transition: opacity 0.2s, transform 0.3s var(--ease); }
.arrow { transition: transform 0.3s var(--ease), opacity 0.2s; }
.arrow.open { transform: rotate(90deg); }
.grip { opacity: 0; transition: opacity 0.2s; cursor: grab; }
.item:hover .grip { opacity: 0.45; }
.dragging { opacity: 0.4; }
.sort-move { transition: transform 0.3s var(--ease); }
.sub { display: grid; grid-template-rows: 0fr; transition: grid-template-rows 0.36s var(--ease); }
.sub.open { grid-template-rows: 1fr; }
.sub ul { overflow: hidden; min-height: 0; }
.sub li { opacity: 0; transform: translateY(-6px); transition: opacity 0.2s, transform 0.25s var(--ease); }
.sub.open li { opacity: 1; transform: none; transition-delay: calc(var(--i) * 28ms); }
.subitem { width: 100%; display: flex; align-items: center; gap: 10px; height: 38px; padding: 0 12px 0 22px; border: 0; border-radius: 8px;
  background: transparent; color: #b3a996; font-size: 14px; white-space: nowrap; transition: color 0.2s; }
.subitem:hover, .subitem.current { color: #f6e3bf; }
.glyph { width: 22px; height: 22px; display: grid; place-items: center; font-family: var(--serif); font-size: 12px; border: 1px solid rgba(184, 139, 74, 0.35); border-radius: 3px; color: var(--gold); flex: none; }
.subitem.current .glyph { background: var(--cinnabar); border-color: var(--cinnabar); color: #fbeedd; }
.admin-link { margin-bottom: 6px; text-decoration: none; }
.foot { padding: 10px 12px 14px; border-top: 1px solid #2a2622; position: relative; }
.account { display: flex; align-items: center; gap: 12px; padding: 8px 6px; border-radius: 8px; overflow: hidden; white-space: nowrap; }
.account:hover { background: rgba(255, 255, 255, 0.04); }
.account .text { display: flex; flex-direction: column; line-height: 1.35; }
.account b { color: #efe4cd; font-weight: 500; font-size: 14px; }
.account small { color: #8a8070; font-size: 12px; }
.avatar { width: 36px; height: 36px; flex: none; display: grid; place-items: center; border-radius: 50%; border: 1px solid var(--gold); color: var(--gold-l); font-family: var(--serif); }
.toggle { color: #8a8070; }
.flip { transform: scaleX(-1); }
.resizer { position: absolute; top: 0; right: -4px; width: 8px; height: 100%; cursor: col-resize; touch-action: none; }
.resizer::after { content: ""; position: absolute; left: 3px; top: 0; bottom: 0; width: 2px; background: var(--gold); opacity: 0; transition: opacity 0.2s; }
.resizer:hover::after, .resizer:focus-visible::after, .resizing .resizer::after { opacity: 0.8; }

.collapsed .text, .collapsed .brand-text, .collapsed .arrow, .collapsed .grip, .collapsed .section-label, .collapsed .indep { opacity: 0; transform: translateX(-8px); pointer-events: none; }
.collapsed .item { padding: 0 14px; }
.collapsed .watermark { opacity: 0; }

.drawer .subitem { height: 44px; }
.drawer .brand { height: calc(64px + env(safe-area-inset-top)); padding-top: env(safe-area-inset-top); }

.flyout { position: fixed; left: 80px; z-index: 90; width: 196px; padding: 8px; border-radius: 10px; background: var(--ink-2); border: 1px solid #3a342c; box-shadow: 0 14px 40px rgba(0, 0, 0, 0.35); }
.flyout::before { content: ""; position: absolute; left: -12px; top: 0; bottom: 0; width: 12px; }
.fly-title { padding: 4px 10px 8px; font-family: var(--serif); color: var(--gold-l); letter-spacing: 0.15em; font-size: 14px; }
.flyout .subitem { padding: 0 10px; }
.flyout .subitem:hover, .flyout .subitem.current { background: rgba(166, 52, 41, 0.3); }
.fly-enter-active, .fly-leave-active { transition: opacity 0.18s, transform 0.22s var(--ease); }
.fly-enter-from, .fly-leave-to { opacity: 0; transform: translateX(-8px); }
.indep { margin-left: 6px; padding: 0 5px; border: 1px solid rgba(126, 184, 166, 0.7); border-radius: 3px; color: #b7d8cc; font-size: 11px; line-height: 1.5; letter-spacing: 0.08em; }
.subitem.current .indep { border-color: rgba(251, 238, 221, 0.7); color: #fbeedd; }
</style>
