<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useQuotaStore } from '@/stores/quota'

const quota = useQuotaStore()
const guest = computed(() => quota.status?.kind === 'GUEST')
onMounted(() => quota.refreshIfStale(10_000))
</script>

<template>
  <section v-if="quota.visible && quota.status" class="card quota-summary">
    <div>
      <p class="muted small">{{ guest ? '今日游客剩余次数' : '剩余免费测算次数' }}</p>
      <p class="quota-big serif">{{ quota.status.remaining }} <small v-if="guest" class="muted">/ {{ quota.status.guestDailyLimit }}</small></p>
    </div>
    <p class="quota-tip muted small">
      <template v-if="guest">每天 0 点（北京时间）恢复。注册可得 {{ quota.status.initialQuota }} 次免费测算。</template>
      <template v-else>每次新测算消耗 1 次，同一份报告内切换专题、大运不重复扣次。<template v-if="quota.status.inviteReward > 0">每邀请 1 位好友注册并完成首次测算，可得 {{ quota.status.inviteReward }} 次免费测算。</template></template>
    </p>
    <RouterLink v-if="guest" :to="{ path: '/auth', query: { mode: 'register' } }" class="btn btn-primary">免费注册</RouterLink>
    <RouterLink v-else to="/invite" class="btn btn-primary">我的邀请</RouterLink>
  </section>
</template>

<style scoped>
.quota-summary { display: flex; align-items: center; gap: 16px 24px; flex-wrap: wrap; padding: 16px 24px; }
.quota-big { font-size: 30px; line-height: 1.2; color: var(--cinnabar); }
.quota-big small { font-size: 16px; }
.quota-tip { flex: 1 1 240px; }
</style>
