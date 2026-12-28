<script setup lang="ts">
import { ref, toRef } from 'vue'
import { useOverlay } from '@/composables/useOverlay'
import Icon from './Icon.vue'

const props = withDefaults(defineProps<{ open: boolean; title: string; variant?: 'modal' | 'sheet'; width?: number }>(), { variant: 'modal', width: 640 })
const emit = defineEmits<{ close: [] }>()
const panel = ref<HTMLElement>()
useOverlay(toRef(props, 'open'), panel, () => emit('close'))
</script>

<template>
  <Teleport to="body">
    <Transition name="ov">
      <div v-if="open" class="overlay" :class="variant" @click.self="emit('close')">
        <section ref="panel" class="panel" role="dialog" aria-modal="true" :aria-label="title" tabindex="-1" :style="{ '--w': width + 'px' }">
          <span class="grab" aria-hidden="true" />
          <header>
            <h2>{{ title }}</h2>
            <button type="button" class="icon-btn" aria-label="关闭" @click="emit('close')"><Icon name="close" /></button>
          </header>
          <div class="body"><slot /></div>
          <footer v-if="$slots.footer"><slot name="footer" /></footer>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.overlay { position: fixed; inset: 0; z-index: 100; background: rgba(22, 21, 19, 0.5); display: grid; place-items: center; padding: 24px; backdrop-filter: blur(2px); }
.panel { width: min(var(--w), 100%); max-height: calc(100dvh - 48px); display: flex; flex-direction: column; background: var(--card);
  border: 1px solid var(--line); border-radius: 12px; box-shadow: 0 20px 60px rgba(0, 0, 0, 0.25); outline: none; }
.grab { display: none; }
header { display: flex; align-items: center; justify-content: space-between; padding: 14px 16px 14px 24px; border-bottom: 1px solid var(--line); }
h2 { font-size: 19px; }
.body { padding: 20px 24px; overflow-y: auto; flex: 1; overscroll-behavior: contain; }
footer { display: flex; justify-content: flex-end; gap: 10px; padding: 12px 24px; border-top: 1px solid var(--line); background: var(--card); border-radius: 0 0 12px 12px; }
.ov-enter-active, .ov-leave-active { transition: opacity 0.22s; }
.ov-enter-active .panel, .ov-leave-active .panel { transition: transform 0.3s var(--ease); }
.ov-enter-from, .ov-leave-to { opacity: 0; }
.ov-enter-from .panel, .ov-leave-to .panel { transform: translateY(16px) scale(0.98); }

@media (max-width: 860px) {
  .overlay { padding: 0; place-items: stretch; }
  .panel { width: 100%; max-height: none; height: 100dvh; border-radius: 0; border: 0; }
  header { padding: calc(6px + env(safe-area-inset-top)) 8px 6px 16px; }
  .body { padding: 16px; }
  footer { padding: 10px 16px calc(10px + env(safe-area-inset-bottom)); border-radius: 0; }
  footer > :deep(*) { flex: 1; }
  .sheet { place-items: end stretch; }
  .sheet .panel { height: auto; max-height: 82dvh; border-radius: 16px 16px 0 0; }
  .sheet .grab { display: block; width: 40px; height: 4px; border-radius: 2px; background: var(--line-2); margin: 8px auto 0; }
  .sheet header { padding-top: 2px; border-bottom: 0; }
  .sheet .body { padding: 4px 16px calc(16px + env(safe-area-inset-bottom)); }
  .sheet.ov-enter-from .panel, .sheet.ov-leave-to .panel { transform: translateY(100%); }
}
</style>
