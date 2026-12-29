<script setup lang="ts">
import { computed } from 'vue'
import { useQuotaStore } from '@/stores/quota'

const quota = useQuotaStore()
const guest = computed(() => quota.status?.kind === 'GUEST')
const left = computed(() => quota.status?.remaining ?? 0)
</script>

<template>
  <RouterLink v-if="quota.visible" to="/invite" class="quota-badge" :class="{ out: left <= 0 }" :title="guest ? `今日游客测算剩余 ${left} 次` : `剩余 ${left} 次免费测算，点击邀请好友`">
    <span class="quota-label">{{ guest ? '今日剩' : '剩余' }}</span><b class="quota-num">{{ left }}</b>次
  </RouterLink>
</template>

<style scoped>
.quota-badge { display: inline-flex; align-items: center; gap: 3px; flex: none; min-height: 32px; padding: 0 12px; border: 1px solid rgba(184, 139, 74, 0.5); border-radius: 999px; background: var(--gold-bg); color: #7d5c2c; font-size: 13px; white-space: nowrap; }
.quota-num { font-family: var(--serif); font-size: 15px; }
.out { border-color: rgba(166, 52, 41, 0.4); background: var(--cinnabar-bg); color: var(--cinnabar); }
@media (max-width: 860px) { .quota-badge { padding: 0 8px; font-size: 12px; } }
</style>
