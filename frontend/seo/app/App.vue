<script setup lang="ts">
import { RouterView, useRoute } from 'vue-router'
import { cats } from 'virtual:seo-pages'
const route = useRoute()
</script>

<template>
  <header class="top">
    <div class="wrap bar">
      <a class="brand" href="/"><img src="/favicon.svg" alt="" width="28" height="28">知微札记</a>
      <nav aria-label="栏目">
        <a v-for="c in cats" :key="c.key" :href="c.path" :class="{ on: route.path.startsWith(c.path) }">{{ c.name }}</a>
      </nav>
    </div>
  </header>
  <main class="wrap"><RouterView /></main>
  <footer class="foot">
    <div class="wrap">
      <p>本站内容基于传统历法与古籍文献整理，仅供文化研究与研习参考，不构成医疗、投资、婚育或其他任何决策建议。</p>
      <p>知微札记 · zhiweizj.site · <a href="/about">典籍依据</a></p>
      <!-- ICP 备案号预留：下号后在此填写 -->
    </div>
  </footer>
</template>
