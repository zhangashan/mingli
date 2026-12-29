<script setup lang="ts">
import { computed } from 'vue'
import type { MyInvites } from '@/api/quota'
import { formatQuotaTime, invitePendingHint } from '@/utils/quota'

const { invitees, total } = defineProps<{ invitees: MyInvites['invitees']; total: number }>()
const rows = computed(() => invitees.map((it) => ({ ...it, pending: invitePendingHint(it.status) })))
const rewarded = computed(() => rows.value.filter((r) => !r.pending).length)
</script>

<template>
  <section class="card">
    <h2 class="card-title">邀请记录</h2>
    <p v-if="!invitees.length" class="muted small">还没有邀请记录，把链接分享给好友吧。</p>
    <ul v-else class="rows">
      <li v-for="(it, i) in rows" :key="i" class="item">
        <span>{{ it.name }}</span><span class="muted small">{{ formatQuotaTime(it.registeredAt) }}</span>
        <span v-if="it.pending" class="pending">待发放</span>
        <span v-else class="gain">+{{ it.reward }}</span>
        <span v-if="it.pending" class="hint muted small">{{ it.pending }}</span>
      </li>
    </ul>
    <p v-if="total > rewarded" class="muted small">仅显示最近 {{ invitees.length }} 条</p>
  </section>
</template>

<style scoped>
.rows { list-style: none; margin: 0; padding: 0; max-height: 420px; overflow-y: auto; }
.item { display: grid; grid-template-columns: minmax(0, 1fr) auto 56px; justify-items: start; align-items: center; gap: 4px 10px; padding: 10px 0; border-bottom: 1px dashed var(--line); }
.item:last-child { border-bottom: 0; }
.gain, .pending { justify-self: end; }
.gain { color: var(--jade); font-weight: 600; }
.pending { padding: 0 8px; border: 1px solid rgba(184, 139, 74, 0.5); border-radius: 3px; background: var(--gold-bg); color: #8a6229; font-size: 12px; line-height: 1.8; }
.hint { grid-column: 1 / -1; }
</style>
