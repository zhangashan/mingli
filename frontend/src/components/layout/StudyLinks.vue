<script setup lang="ts">
// 预渲染静态页不在 SPA 路由内，必须用普通 <a> 整页跳转
const LINKS = [
  { href: '/gua/', text: '六十四卦' },
  { href: '/jiazi/', text: '六十甲子' },
  { href: '/term/', text: '术语词条' },
  { href: '/books/', text: '古籍导读' },
]
</script>

<template>
  <nav class="study-links muted small" aria-label="研习资料">
    <span>研习资料：</span>
    <a v-for="l in LINKS" :key="l.href" :href="l.href">{{ l.text }}</a>
  </nav>
</template>

<style scoped>
.study-links { flex-basis: 100%; display: flex; flex-wrap: wrap; justify-content: center; align-items: center; gap: 4px 14px; }
.study-links a { color: var(--ink-3); white-space: nowrap; transition: color 0.2s; }
.study-links a:hover { color: var(--cinnabar); }
@media (max-width: 860px) { .study-links { font-size: 12px; gap: 4px 10px; } }
</style>
