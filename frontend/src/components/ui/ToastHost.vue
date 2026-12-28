<script setup lang="ts">
import { useToast } from '@/composables/useToast'
const { toasts } = useToast()
</script>

<template>
  <div class="toasts" role="status" aria-live="polite">
    <TransitionGroup name="t">
      <div v-for="t in toasts" :key="t.id" class="toast" :class="t.kind">{{ t.text }}</div>
    </TransitionGroup>
  </div>
</template>

<style scoped>
.toasts { position: fixed; top: 72px; left: 50%; transform: translateX(-50%); z-index: 200; display: flex; flex-direction: column; align-items: center; gap: 8px; pointer-events: none; width: min(92vw, 420px); }
.toast { background: var(--ink-2); color: #f3ead9; padding: 10px 18px; border-radius: 8px; border-left: 3px solid var(--gold); font-size: 14px; box-shadow: 0 8px 24px rgba(0, 0, 0, 0.2); }
.toast.error { border-left-color: #d0533f; }
.toast.success { border-left-color: #5aa593; }
.t-enter-active, .t-leave-active { transition: all 0.25s var(--ease); }
.t-enter-from, .t-leave-to { opacity: 0; transform: translateY(-8px); }
</style>
