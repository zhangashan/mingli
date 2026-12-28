<script setup lang="ts">
import { ref, watch } from 'vue'

const model = defineModel<boolean>({ required: true })
defineProps<{ label: string; onText?: string; offText?: string; disabled?: boolean }>()
const anim = ref('')
watch(model, (v) => {
  anim.value = ''
  requestAnimationFrame(() => (anim.value = v ? 'go-on' : 'go-off'))
})
</script>

<template>
  <button type="button" role="switch" class="jelly" :class="[anim, { on: model, wide: onText }]" :aria-checked="model" :aria-label="label"
    :disabled="disabled" @click="model = !model">
    <span v-if="onText" class="side left" aria-hidden="true">{{ onText }}</span>
    <span v-if="offText" class="side right" aria-hidden="true">{{ offText }}</span>
    <span class="knob" aria-hidden="true" />
  </button>
</template>

<style scoped>
.jelly { --w: 52px; --h: 28px; position: relative; width: var(--w); height: var(--h); flex: none; border: 0; padding: 0; border-radius: 999px;
  background: #cfc4b0; transition: background 0.35s; }
.jelly::before { content: ""; position: absolute; inset: -8px -4px; }
.jelly.on { background: var(--jade); }
.jelly.wide { --w: 112px; --h: 32px; background: var(--ink-3); }
.jelly.wide.on { background: var(--cinnabar); }
.knob { position: absolute; top: 3px; left: 3px; width: calc(var(--h) - 6px); height: calc(var(--h) - 6px); border-radius: 999px;
  background: #fbf6ea; box-shadow: 0 1px 3px rgba(0, 0, 0, 0.3); transition: left 0.4s var(--spring); }
.on .knob { left: calc(var(--w) - var(--h) + 3px); }
.go-on .knob { animation: jelly-on 0.45s var(--ease); }
.go-off .knob { animation: jelly-off 0.45s var(--ease); }
@keyframes jelly-on { 0% { width: calc(var(--h) - 6px); } 40% { width: calc(var(--h) + 8px); transform: translateX(-6px); } 100% { width: calc(var(--h) - 6px); } }
@keyframes jelly-off { 0% { width: calc(var(--h) - 6px); } 40% { width: calc(var(--h) + 8px); } 100% { width: calc(var(--h) - 6px); } }
.side { position: absolute; top: 50%; transform: translateY(-50%); font-family: var(--serif); font-size: 13px; color: #f3e7d0; letter-spacing: 0.08em; transition: opacity 0.25s; }
.side.left { left: 14px; opacity: 0; }
.side.right { right: 14px; }
.on .side.left { opacity: 1; }
.on .side.right { opacity: 0; }
</style>
