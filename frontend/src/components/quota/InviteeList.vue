<script setup lang="ts">
import type { MyInvites } from '@/api/quota'
import { formatQuotaTime } from '@/utils/quota'

const { invitees, total } = defineProps<{ invitees: MyInvites['invitees']; total: number }>()
</script>

<template>
  <section class="card">
    <h2 class="card-title">邀请记录</h2>
    <p v-if="!invitees.length" class="muted small">还没有邀请记录，把链接分享给好友吧。</p>
    <ul v-else class="rows">
      <li v-for="(it, i) in invitees" :key="i" class="item">
        <span>{{ it.name }}</span><span class="muted small">{{ formatQuotaTime(it.registeredAt) }}</span>
        <span class="gain">+{{ it.reward }}</span>
      </li>
    </ul>
    <p v-if="total > invitees.length" class="muted small">仅显示最近 {{ invitees.length }} 条</p>
  </section>
</template>

<style scoped>
.rows { list-style: none; margin: 0; padding: 0; max-height: 420px; overflow-y: auto; }
.item { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; padding: 10px 0; border-bottom: 1px dashed var(--line); }
.item:last-child { border-bottom: 0; }
.gain { color: var(--jade); font-weight: 600; }
</style>
