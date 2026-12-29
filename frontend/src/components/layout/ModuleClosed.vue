<script setup lang="ts">
import { computed } from 'vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Taiji from '@/components/ui/Taiji.vue'
import { MODULE_DISABLED_TEXT, MODULE_NAMES, type ModuleKey } from '@/utils/modules'

const { module = null } = defineProps<{ module?: ModuleKey | null }>()
const name = computed(() => (module ? MODULE_NAMES[module] : ''))
</script>

<template>
  <div class="page wrap">
    <section class="card closed" role="status">
      <Taiji class="bg" :size="300" bagua />
      <span class="seal solid mark" aria-hidden="true">闭卷</span>
      <h1>{{ MODULE_DISABLED_TEXT }}</h1>
      <CloudDivider class="rule" />
      <p class="muted">{{ name ? name + '板块正在整理中，此卷暂封，' : '此卷暂封，' }}请稍后再来，或先研读其他内容。</p>
      <div class="row actions">
        <RouterLink to="/" class="btn btn-primary">返回首页</RouterLink>
        <RouterLink to="/about" class="btn">典籍依据</RouterLink>
      </div>
    </section>
  </div>
</template>

<style scoped>
.wrap { width: 100%; max-width: 720px; margin: 0 auto; }
.wrap.page { justify-content: center; min-height: calc(100dvh - 200px); }
.closed { overflow: hidden; display: flex; flex-direction: column; align-items: center; gap: 18px; text-align: center; padding: 64px 32px; outline: 1px solid var(--line); outline-offset: -8px; }
.closed > :not(.bg) { position: relative; }
.bg { position: absolute; left: 50%; top: 50%; transform: translate(-50%, -50%); color: var(--gold); opacity: 0.1; }
.mark { writing-mode: vertical-rl; font-size: 18px; padding: 10px 6px; letter-spacing: 0.3em; }
h1 { font-size: 26px; letter-spacing: 0.16em; }
.rule { width: min(280px, 80%); }
.actions { justify-content: center; }
@media (max-width: 860px) { .closed { padding: 48px 20px; } h1 { font-size: 22px; letter-spacing: 0.08em; } }
</style>
