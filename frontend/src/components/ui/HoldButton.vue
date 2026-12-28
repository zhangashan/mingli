<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import Icon from './Icon.vue'

const props = withDefaults(defineProps<{ label?: string; duration?: number; disabled?: boolean }>(), { label: '长按删除', duration: 1500 })
const emit = defineEmits<{ confirm: [] }>()
const progress = ref(0)
const holding = ref(false)
let raf = 0
let startAt = 0

function tick(now: number) {
  if (holding.value) {
    progress.value = Math.min(1, (now - startAt) / props.duration)
    if (progress.value >= 1) {
      holding.value = false
      progress.value = 0
      emit('confirm')
      return
    }
  } else {
    progress.value = Math.max(0, progress.value - 0.06)
    if (progress.value === 0) return
  }
  raf = requestAnimationFrame(tick)
}
function begin() {
  if (props.disabled || holding.value) return
  cancelAnimationFrame(raf)
  holding.value = true
  startAt = performance.now() - progress.value * props.duration
  raf = requestAnimationFrame(tick)
}
function end() {
  holding.value = false
}
function onKey(e: KeyboardEvent, down: boolean) {
  if (e.key !== 'Enter' && e.key !== ' ') return
  e.preventDefault()
  if (down && !e.repeat) begin()
  if (!down) end()
}
onBeforeUnmount(() => cancelAnimationFrame(raf))
</script>

<template>
  <button type="button" class="hold" :class="{ holding }" :disabled="disabled" :aria-label="`${label}（按住 1.5 秒确认）`"
    @pointerdown.prevent="begin" @pointerup="end" @pointerleave="end" @pointercancel="end" @contextmenu.prevent
    @keydown="onKey($event, true)" @keyup="onKey($event, false)" @blur="end">
    <span class="fill" :style="{ transform: `scaleX(${progress})` }" />
    <svg class="meter" viewBox="0 0 20 20" aria-hidden="true">
      <circle cx="10" cy="10" r="8" class="bg" />
      <circle cx="10" cy="10" r="8" class="fg" :stroke-dashoffset="50.27 * (1 - progress)" />
    </svg>
    <Icon v-if="!progress" name="trash" :size="15" />
    <span class="lbl">{{ holding ? '继续按住…' : label }}</span>
  </button>
</template>

<style scoped>
.hold { position: relative; overflow: hidden; display: inline-flex; align-items: center; justify-content: center; gap: 6px; min-height: 40px; padding: 0 14px;
  border: 1px solid rgba(166, 52, 41, 0.45); border-radius: var(--r-s); background: var(--card); color: var(--cinnabar); font-size: 14px;
  user-select: none; -webkit-user-select: none; -webkit-touch-callout: none; touch-action: none; white-space: nowrap; }
.fill { position: absolute; inset: 0; background: rgba(166, 52, 41, 0.16); transform-origin: left; }
.lbl, .icon { position: relative; }
.meter { width: 16px; height: 16px; transform: rotate(-90deg); display: none; }
.meter circle { fill: none; stroke-width: 2.5; }
.bg { stroke: rgba(166, 52, 41, 0.2); }
.fg { stroke: var(--cinnabar); stroke-dasharray: 50.27; }
.hold:not(:has(.icon)) .meter { display: block; }
@media (max-width: 860px) { .hold { min-height: 44px; } }
</style>
