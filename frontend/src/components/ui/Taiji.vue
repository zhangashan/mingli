<script setup lang="ts">
withDefaults(defineProps<{ size?: number; bagua?: boolean }>(), { size: 32, bagua: false })
// 先天八卦
const TRIGRAMS = [[1, 1, 1], [1, 1, 0], [1, 0, 1], [1, 0, 0], [0, 0, 0], [0, 0, 1], [0, 1, 0], [0, 1, 1]]
</script>

<template>
  <svg :width="size" :height="size" :viewBox="bagua ? '-50 -50 200 200' : '0 0 100 100'" aria-hidden="true" class="taiji">
    <g v-if="bagua" fill="currentColor">
      <circle cx="50" cy="50" r="96" fill="none" stroke="currentColor" stroke-width="1.2" />
      <circle cx="50" cy="50" r="58" fill="none" stroke="currentColor" stroke-width="1" />
      <g v-for="(t, i) in TRIGRAMS" :key="i" :transform="`rotate(${i * 45} 50 50)`">
        <template v-for="(line, j) in t" :key="j">
          <rect v-if="line" x="36" :y="-18 - j * 8" width="28" height="4.5" />
          <template v-else>
            <rect x="36" :y="-18 - j * 8" width="12" height="4.5" />
            <rect x="52" :y="-18 - j * 8" width="12" height="4.5" />
          </template>
        </template>
      </g>
    </g>
    <circle cx="50" cy="50" r="48" fill="none" stroke="currentColor" stroke-width="4" />
    <path d="M50 2a48 48 0 0 1 0 96a24 24 0 0 1 0-48a24 24 0 0 0 0-48z" fill="currentColor" />
    <circle cx="50" cy="26" r="7" fill="currentColor" />
    <circle cx="50" cy="74" r="7" fill="var(--taiji-bg, var(--ink))" />
  </svg>
</template>

<style scoped>
.taiji { display: block; flex: none; }
</style>
