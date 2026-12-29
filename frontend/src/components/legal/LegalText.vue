<script setup lang="ts">
import { computed } from 'vue'

const { text } = defineProps<{ text: string }>()
const parts = computed(() => text.split(/(【待确认：[^】]*】)/).filter(Boolean).map((t) => ({ t, pending: t.startsWith('【待确认：') })))
</script>

<template>
  <template v-for="(p, i) in parts" :key="i"><mark v-if="p.pending" class="pending">{{ p.t }}</mark><template v-else>{{ p.t }}</template></template>
</template>

<style scoped>
.pending { background: var(--gold-bg); color: #8a5a12; border-bottom: 1px dashed var(--gold); padding: 0 2px; border-radius: 2px; }
</style>
