<script setup lang="ts">
defineProps<{ placeholder: string }>()
const emit = defineEmits<{ search: [] }>()
const keyword = defineModel<string>({ required: true })
</script>

<template>
  <form class="admin-search" role="search" @submit.prevent="emit('search')">
    <input v-model="keyword" class="input" maxlength="64" :placeholder="placeholder" :aria-label="placeholder" />
    <button type="submit" class="btn">搜索</button>
  </form>
</template>

<style scoped>
.admin-search { display: flex; gap: 10px; }
</style>
