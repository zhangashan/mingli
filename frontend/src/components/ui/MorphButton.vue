<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'

const props = withDefaults(
  defineProps<{
    action: () => Promise<unknown> | unknown
    label: string
    block?: boolean
    magnetic?: boolean
    disabled?: boolean
    type?: 'button' | 'submit'
  }>(),
  { type: 'button' },
)

const state = ref<'idle' | 'loading' | 'done'>('idle')
const offset = ref({ x: 0, y: 0 })
const el = ref<HTMLButtonElement>()
let timer = 0

const canMagnet = () => props.magnetic && window.matchMedia('(hover: hover) and (pointer: fine)').matches

function onMove(e: PointerEvent) {
  if (!canMagnet() || e.pointerType !== 'mouse' || state.value !== 'idle' || !el.value) return
  const r = el.value.getBoundingClientRect()
  offset.value = { x: (e.clientX - (r.left + r.width / 2)) * 0.12, y: (e.clientY - (r.top + r.height / 2)) * 0.25 }
}
function onLeave() {
  offset.value = { x: 0, y: 0 }
}

async function run() {
  if (state.value !== 'idle' || props.disabled) return
  state.value = 'loading'
  onLeave()
  try {
    const ok = await props.action()
    if (ok === false) {
      state.value = 'idle'
      return
    }
    state.value = 'done'
    timer = window.setTimeout(() => (state.value = 'idle'), 900)
  } catch {
    state.value = 'idle'
  }
}
defineExpose({ run })
onBeforeUnmount(() => clearTimeout(timer))

const style = computed(() => (offset.value.x || offset.value.y ? { transform: `translate(${offset.value.x}px, ${offset.value.y}px)` } : undefined))
</script>

<template>
  <span class="morph-wrap" :class="{ block }" @pointermove="onMove" @pointerleave="onLeave">
    <button ref="el" type="button" class="morph" :class="[state, { magnetic }]" :style="style" :disabled="disabled"
      :aria-busy="state === 'loading'" :aria-label="label" @click="run">
      <span class="text">{{ label }}</span>
      <span class="ring" aria-hidden="true" />
      <svg class="tick" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5" /></svg>
    </button>
  </span>
</template>

<style scoped>
.morph-wrap { display: inline-flex; justify-content: center; min-height: 46px; }
.morph-wrap.block { display: flex; width: 100%; }
.morph {
  position: relative; display: inline-grid; place-items: center; height: 46px; min-width: 140px; padding: 0 26px;
  border: 1px solid var(--cinnabar); border-radius: 8px; background: linear-gradient(180deg, #b03a2e, var(--cinnabar-d));
  color: #fbf1e3; font-family: var(--serif); font-size: 16px; letter-spacing: 0.18em; overflow: hidden;
  box-shadow: inset 0 0 0 2px rgba(166, 52, 41, 0.9), inset 0 0 0 3px rgba(212, 178, 122, 0.45), 0 4px 14px rgba(166, 52, 41, 0.22);
  transition: min-width 0.35s var(--ease), width 0.35s var(--ease), border-radius 0.35s var(--ease), padding 0.35s var(--ease), background 0.3s, transform 0.45s var(--spring);
}
.block .morph { width: 100%; }
.morph:active:not(:disabled) { transform: scale(0.96) !important; transition-duration: 0.1s; }
.morph.loading, .morph.done { width: 46px; min-width: 46px; padding: 0; border-radius: 23px; }
.morph.done { background: var(--jade); border-color: var(--jade); box-shadow: inset 0 0 0 2px var(--jade), inset 0 0 0 3px rgba(255, 255, 255, 0.35); }
.text { transition: opacity 0.15s; white-space: nowrap; }
.loading .text, .done .text { opacity: 0; position: absolute; }
.ring, .tick { position: absolute; opacity: 0; }
.ring { width: 22px; height: 22px; border-radius: 50%; border: 2px solid rgba(251, 241, 227, 0.3); border-top-color: #fbf1e3; }
.loading .ring { opacity: 1; animation: spin 0.7s linear infinite; }
.tick { width: 24px; height: 24px; fill: none; stroke: #fff; stroke-width: 2.4; stroke-linecap: round; stroke-linejoin: round; stroke-dasharray: 24; stroke-dashoffset: 24; }
.done .tick { opacity: 1; stroke-dashoffset: 0; transition: stroke-dashoffset 0.35s 0.1s ease-out; }
@media (max-width: 860px) { .morph-wrap { display: flex; width: 100%; } .morph.idle { width: 100%; } }
</style>
