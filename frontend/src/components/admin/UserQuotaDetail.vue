<script setup lang="ts">
import { shallowRef } from 'vue'
import { adminQuotaApi, type AdminQuotaDetail } from '@/api/quota'
import Loader from '@/components/ui/Loader.vue'
import { useQuotaStore } from '@/stores/quota'
import { formatQuotaTime, signed } from '@/utils/quota'
import AdminInviteList from './AdminInviteList.vue'
import QuotaAdjustForm from './QuotaAdjustForm.vue'

/** 父组件以 userId 为 key，切换用户时重建 */
const { userId } = defineProps<{ userId: number }>()
const emit = defineEmits<{ open: [userId: number]; changed: [] }>()
const quota = useQuotaStore()
const detail = shallowRef<AdminQuotaDetail | null>(null)
const failed = shallowRef(false)

adminQuotaApi.detail(userId).then((d) => (detail.value = d)).catch(() => (failed.value = true))

function onAdjusted(d: AdminQuotaDetail) {
  detail.value = d
  emit('changed')
  void quota.refresh()
}
</script>

<template>
  <p v-if="failed" class="notice error">加载失败</p>
  <Loader v-else-if="!detail" />
  <div v-else class="stack">
    <dl class="facts">
      <div><dt class="muted small">用户</dt><dd>{{ detail.user.username }}</dd></div>
      <div><dt class="muted small">剩余次数</dt><dd>{{ detail.user.remaining }}</dd></div>
      <div><dt class="muted small">邀请码</dt><dd>{{ detail.user.inviteCode }}</dd></div>
      <div><dt class="muted small">成功邀请 / 获得奖励</dt><dd>{{ detail.user.invitedCount }} 人 / {{ detail.rewardsEarned }} 次</dd></div>
    </dl>
    <p>邀请人：<template v-if="detail.inviter"><button type="button" class="q-link" @click="emit('open', detail.inviter.inviter.userId)">{{ detail.inviter.inviter.username }}</button> <span class="tag">{{ detail.inviter.statusText }}</span></template><span v-else class="muted">无</span></p>

    <h3>调整次数</h3>
    <QuotaAdjustForm :user-id="userId" :remaining="detail.user.remaining" @adjusted="onAdjusted" />

    <h3>该用户邀请的人</h3>
    <AdminInviteList :inviter-id="userId" @open="emit('open', $event)" />

    <h3>次数流水（最近 50 条）</h3>
    <div class="q-wrap">
      <table class="q-table">
        <thead><tr><th>时间</th><th>类型</th><th>变动</th><th>余额</th><th>说明</th></tr></thead>
        <tbody>
          <tr v-for="it in detail.ledger" :key="it.id">
            <td>{{ formatQuotaTime(it.createdAt) }}</td><td>{{ it.reasonText }}</td><td>{{ signed(it.delta) }}</td><td>{{ it.balanceAfter }}</td>
            <td class="note">{{ it.note || it.ref || '—' }}<span v-if="it.operatorId" class="muted small">（管理员 #{{ it.operatorId }}）</span></td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.facts { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 10px; margin: 0; }
.facts > div { padding: 10px 12px; background: var(--paper-2); border-radius: var(--r-s); }
.facts dd { margin: 0; font-weight: 600; overflow-wrap: anywhere; }
h3 { margin-top: 8px; font-size: 16px; }
.note { white-space: normal !important; min-width: 160px; overflow-wrap: anywhere; }
</style>
