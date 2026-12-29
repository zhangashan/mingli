<script setup lang="ts">
import { computed } from 'vue'
import type { AnnouncementType } from '@/api/announcements'
import { NOTICE_TYPES } from '@/utils/announcement'

const { type, large = false } = defineProps<{ type: AnnouncementType; large?: boolean }>()
const meta = computed(() => NOTICE_TYPES[type])
</script>

<template>
  <span class="nseal" :class="[type, { large }]" role="img" :aria-label="meta.label" :title="meta.label">{{ meta.seal }}</span>
</template>

<style scoped>
.nseal { --c: var(--jade); flex: none; display: inline-grid; place-items: center; width: 26px; height: 26px; border: 1.5px solid var(--c); border-radius: 3px; color: var(--c); font: 600 14px/1 var(--serif); background: var(--card); box-shadow: inset 0 0 0 1.5px var(--card), inset 0 0 0 2.3px color-mix(in srgb, var(--c) 40%, transparent); }
.IMPORTANT { --c: var(--cinnabar); background: var(--c); color: #fbf1e3; box-shadow: inset 0 0 0 1.5px var(--c), inset 0 0 0 2.3px rgba(251, 241, 227, 0.55); }
.MAINTENANCE { --c: #9a6f33; border-color: var(--gold); background: var(--gold-bg); color: #8a6229; box-shadow: inset 0 0 0 1.5px var(--gold-bg), inset 0 0 0 2.3px rgba(184, 139, 74, 0.5); }
.large { width: 38px; height: 38px; font-size: 20px; border-radius: 4px; }
</style>
