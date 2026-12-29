<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ bits: string }>()
const lines = computed(() => [...props.bits].reverse())
</script>

<template>
  <svg class="glyph" viewBox="0 0 60 52" aria-hidden="true">
    <g v-for="(b, i) in lines" :key="i" fill="currentColor">
      <rect v-if="b === '1'" x="0" :y="i * 9" width="60" height="6" />
      <template v-else>
        <rect x="0" :y="i * 9" width="26" height="6" />
        <rect x="34" :y="i * 9" width="26" height="6" />
      </template>
    </g>
  </svg>
</template>
