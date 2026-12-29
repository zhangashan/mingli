<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import type { ModuleKey } from '@/utils/modules'
import { useRouter } from 'vue-router'
import Icon from '@/components/ui/Icon.vue'
import type { IconName } from '@/components/ui/icons'
import Taiji from '@/components/ui/Taiji.vue'
import { useUiStore } from '@/stores/ui'

const router = useRouter()
const ui = useUiStore()
const open = ref(false)
const root = ref<HTMLElement>()
const extras = useSiteExtrasStore()
interface DialAction { label: string; icon: IconName; module?: ModuleKey; run: () => void }
const allActions: DialAction[] = [
  { module: 'BAZI', label: '八字排盘', icon: 'chart', run: () => router.push('/bazi') },
  { module: 'QIONGTONG', label: '穷通调候', icon: 'book', run: () => router.push({ path: '/bazi', query: { topic: 'TIAO_HOU' } }) },
  { module: 'SANMING', label: '三命通会', icon: 'book', run: () => router.push({ path: '/bazi', query: { topic: 'SANMING' } }) },
  { module: 'XIAOLIUREN', label: '小六壬', icon: 'palm', run: () => router.push('/xiaoliuren') },
  { module: 'MEIHUA', label: '梅花易数', icon: 'plum', run: () => router.push('/meihua') },
  { module: 'LIUYAO', label: '六爻纳甲', icon: 'coin', run: () => router.push('/liuyao') },
  { label: '新建命盘', icon: 'plus', run: () => ui.openProfileEditor() },
  { label: '历史记录', icon: 'history', run: () => router.push('/history') },
]
const actions = computed(() => allActions.filter((a) => !a.module || extras.isOn(a.module)))
function pick(a: DialAction) {
  open.value = false
  a.run()
}
function outside(e: Event) {
  if (open.value && !root.value?.contains(e.target as Node)) open.value = false
}
onMounted(() => document.addEventListener('pointerdown', outside))
onBeforeUnmount(() => document.removeEventListener('pointerdown', outside))
</script>

<template>
  <div ref="root" class="dial" :class="{ open }" @keydown.esc="open = false">
    <ul id="speed-dial" :inert="!open">
      <li v-for="(a, i) in actions" :key="a.label" :style="{ '--i': actions.length - 1 - i }">
        <button type="button" class="act" @click="pick(a)"><span>{{ a.label }}</span><i><Icon :name="a.icon" :size="18" /></i></button>
      </li>
    </ul>
    <button type="button" class="fab" :aria-expanded="open" aria-controls="speed-dial" aria-label="快捷操作" @click="open = !open">
      <Taiji :size="28" style="--taiji-bg: var(--ink-2)" />
    </button>
  </div>
</template>

<style scoped>
.dial { position: fixed; right: 28px; bottom: 28px; z-index: 40; display: flex; flex-direction: column; align-items: flex-end; gap: 10px; pointer-events: none; }
ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; align-items: flex-end; gap: 8px; }
li { opacity: 0; transform: translateY(14px) scale(0.9); transform-origin: right center; transition: opacity 0.2s, transform 0.3s var(--spring); }
.open li { opacity: 1; transform: none; transition-delay: calc(var(--i) * 50ms); pointer-events: auto; }
.act { min-height: 44px; display: flex; align-items: center; gap: 8px; border: 0; background: none; padding: 0; }
.act span { background: var(--card); border: 1px solid var(--line); border-radius: 6px; padding: 4px 10px; font-size: 13px; box-shadow: var(--shadow); font-family: var(--serif); }
.act i { width: 44px; height: 44px; margin-right: 5px; display: grid; place-items: center; border-radius: 50%; background: var(--card); border: 1px solid var(--gold); color: var(--cinnabar); box-shadow: var(--shadow); }
.fab { pointer-events: auto; width: 54px; height: 54px; border-radius: 50%; border: 1px solid var(--gold); background: var(--ink-2); color: var(--gold-l);
  display: grid; place-items: center; box-shadow: 0 0 0 4px rgba(22, 21, 19, 0.08), 0 8px 20px rgba(0, 0, 0, 0.25); }
.fab :deep(svg) { transition: transform 0.5s var(--spring); }
.open .fab :deep(svg) { transform: rotate(180deg); }
@media (max-width: 860px) { .dial { right: 14px; bottom: calc(84px + env(safe-area-inset-bottom)); } .fab { width: 48px; height: 48px; } .act i { margin-right: 2px; } }
</style>
