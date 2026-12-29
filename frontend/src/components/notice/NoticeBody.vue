<script setup lang="ts">
import { computed } from 'vue'
import { splitLinks } from '@/utils/announcement'

const { text } = defineProps<{ text: string }>()
const parts = computed(() => splitLinks(text))
</script>

<template>
  <div class="nbody"><template v-for="(p, i) in parts" :key="i"><a v-if="p.href" :href="p.href" target="_blank" rel="noopener noreferrer">{{ p.text }}</a><template v-else>{{ p.text }}</template></template></div>
</template>

<style scoped>
.nbody { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.95; color: var(--text); }
a { color: var(--jade); text-decoration: underline; text-decoration-color: rgba(46, 107, 94, 0.45); text-underline-offset: 3px; }
a:hover { color: var(--cinnabar); text-decoration-color: currentColor; }
</style>
