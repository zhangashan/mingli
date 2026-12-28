<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ total: number; size: number }>()
const page = defineModel<number>({ required: true })
const pages = computed(() => Math.max(1, Math.ceil(props.total / props.size)))
</script>
<template>
  <nav v-if="pages > 1" class="pager" aria-label="分页">
    <button type="button" class="btn" :disabled="page <= 1" @click="page--">上一页</button>
    <span class="muted small">{{ page }} / {{ pages }} · 共 {{ total }} 条</span>
    <button type="button" class="btn" :disabled="page >= pages" @click="page++">下一页</button>
  </nav>
</template>
<style scoped>
.pager { display: flex; justify-content: center; align-items: center; gap: 12px; }
</style>
