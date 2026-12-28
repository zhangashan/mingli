<script setup lang="ts">
// 仅供开发环境 Mock 预览使用，由 AuthView 在 import.meta.env.DEV 时按需加载
const emit = defineEmits<{ fill: [account: { username: string; password: string }] }>()
</script>

<template>
  <button type="button" class="demo" @click="emit('fill', { username: 'demo', password: '123456' })">Mock 演示账号：demo / 123456（点击填入）</button>
</template>

<style scoped>
.demo { border: 0; background: none; color: var(--muted); font-size: 13px; min-height: 36px; }
@media (max-width: 860px) { .demo { min-height: 44px; } }
</style>
