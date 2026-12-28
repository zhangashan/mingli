<script setup lang="ts">
import { computed } from 'vue'
import { elClass } from '@/utils/bazi'
const props = defineProps<{ text: string | null | undefined; large?: boolean }>()
const parts = computed(() => (props.text ?? '').split(/\s+/).filter(Boolean))
</script>
<template>
  <span v-if="!parts.length" class="pt missing muted" :class="{ large }">八字暂未返回</span>
  <span v-else class="pt serif" :class="{ large }" :aria-label="text ?? ''">
    <span v-for="(p, i) in parts" :key="i" class="p"><b :class="elClass(p[0])">{{ p[0] }}</b><b :class="elClass(p[1])">{{ p[1] }}</b></span>
  </span>
</template>
<style scoped>
.pt { display: inline-flex; gap: 12px; font-size: 18px; line-height: 1.25; }
.p { display: inline-flex; flex-direction: column; align-items: center; }
.large { gap: 18px; font-size: 28px; }
.missing { font-size: 14px; letter-spacing: 0.04em; }
</style>
