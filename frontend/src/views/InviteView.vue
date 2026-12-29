<script setup lang="ts">
import { shallowRef, watch } from 'vue'
import { quotaApi, type MyInvites } from '@/api/quota'
import InviteCodeCard from '@/components/quota/InviteCodeCard.vue'
import InviteeList from '@/components/quota/InviteeList.vue'
import QuotaLedger from '@/components/quota/QuotaLedger.vue'
import Loader from '@/components/ui/Loader.vue'
import { useAuthStore } from '@/stores/auth'
import { useQuotaStore } from '@/stores/quota'

const auth = useAuthStore()
const quota = useQuotaStore()
const invites = shallowRef<MyInvites | null>(null)
const error = shallowRef('')
let seq = 0

async function load() {
  const id = ++seq
  error.value = ''
  if (!auth.isLoggedIn) { invites.value = null; return }
  quota.refreshIfStale(10_000)
  try {
    const res = await quotaApi.invites()
    if (id === seq) invites.value = res
  } catch (e) {
    if (id === seq) error.value = e instanceof Error ? e.message : '加载失败'
  }
}
watch(() => auth.token, () => { invites.value = null; load() }, { immediate: true })
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1>我的邀请</h1>
        <p>邀请好友注册使用知微札记，可获得免费测算次数</p>
      </div>
      <p v-if="quota.visible && quota.status" class="balance">{{ auth.isLoggedIn ? '剩余次数' : '今日剩余' }} <b class="serif">{{ quota.status.remaining }}</b></p>
    </div>
    <section v-if="!auth.isLoggedIn" class="card empty">
      <p v-if="quota.status">游客每天可免费测算 {{ quota.status.guestDailyLimit }} 次，今天还剩 {{ quota.status.remaining }} 次。注册可得 {{ quota.status.initialQuota }} 次<template v-if="quota.status.inviteReward > 0">，此后每邀请 1 位好友再得 {{ quota.status.inviteReward }} 次</template>。</p>
      <p v-else>登录后查看专属邀请码。</p>
      <div class="row">
        <RouterLink :to="{ path: '/auth', query: { mode: 'register', redirect: '/invite' } }" class="btn btn-primary">免费注册</RouterLink>
        <RouterLink :to="{ path: '/auth', query: { redirect: '/invite' } }" class="btn">登录</RouterLink>
      </div>
    </section>
    <section v-else-if="error" class="card empty">
      <p>{{ error }}</p>
      <button type="button" class="btn" @click="load">重试</button>
    </section>
    <Loader v-else-if="!invites" />
    <template v-else>
      <InviteCodeCard :invites="invites" />
      <div class="cols">
        <InviteeList :invitees="invites.invitees" :total="invites.invitedCount" />
        <QuotaLedger />
      </div>
    </template>
  </div>
</template>

<style scoped>
.balance b { font-size: 26px; color: var(--cinnabar); margin-left: 6px; }
.cols { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; align-items: start; }
@media (max-width: 860px) { .cols { grid-template-columns: minmax(0, 1fr); } }
</style>
