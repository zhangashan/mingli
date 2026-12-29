<script setup lang="ts">
import { RESULT_DISCLAIMER } from '@/legal/links'
</script>

<template>
  <aside class="result-disclaimer" aria-label="免责提示">
    <span class="seal gold">识</span>
    <p>{{ RESULT_DISCLAIMER }}<RouterLink to="/disclaimer" class="more">查看免责声明</RouterLink></p>
  </aside>
</template>

<style scoped>
.result-disclaimer { display: flex; align-items: center; justify-content: center; gap: 10px; padding: 12px 16px; border: 1px dashed var(--line-2); border-radius: var(--r-s); background: rgba(239, 232, 218, 0.45); color: var(--muted); font-size: 13px; line-height: 1.7; }
.result-disclaimer .seal { flex: none; }
.more { margin-left: 6px; color: var(--cinnabar); text-decoration: underline; text-underline-offset: 3px; white-space: nowrap; }
@media (max-width: 860px) { .result-disclaimer { align-items: flex-start; padding: 10px 12px; } }
</style>
