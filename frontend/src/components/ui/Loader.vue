<script setup lang="ts">
import Taiji from './Taiji.vue'
</script>
<template>
  <div class="loading" role="status" aria-label="加载中"><Taiji :size="36" class="spin" style="--taiji-bg: var(--paper)" /></div>
</template>
