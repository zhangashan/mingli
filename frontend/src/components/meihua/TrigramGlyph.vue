<script setup lang="ts">
import { computed } from 'vue'
const props = withDefaults(defineProps<{ binary?: string | null; size?: number }>(), { binary: '111', size: 44 })
const rows = computed(() => [...(props.binary && /^[01]{3}$/.test(props.binary) ? props.binary : '111')].map((b) => b === '1').reverse())
</script>

<template>
  <span class="glyph" :style="{ width: size + 'px' }" aria-hidden="true">
    <span v-for="(yang, i) in rows" :key="i" class="ln"><i /><i v-if="!yang" /></span>
  </span>
</template>

<style scoped>
.glyph { display: inline-flex; flex-direction: column; gap: 4px; flex: none; }
.ln { display: flex; gap: 14%; height: 5px; }
.ln i { flex: 1; background: var(--ink-3); border-radius: 1px; }
</style>
