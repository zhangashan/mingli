<script setup lang="ts">
import { computed } from 'vue'
import type { MyInvites } from '@/api/quota'
import { formatQuotaTime, inviteState } from '@/utils/quota'

const { invitees, total } = defineProps<{ invitees: MyInvites['invitees']; total: number }>()
const rows = computed(() => invitees.flatMap((it) => {
  const state = inviteState(it.status)
  return state ? [{ ...it, state }] : []
}))
const rewarded = computed(() => rows.value.filter((r) => r.state.kind === 'rewarded').length)
</script>

<template>
  <section class="card">
    <h2 class="card-title">邀请记录</h2>
    <p v-if="!rows.length" class="muted small">还没有邀请记录，把链接分享给好友吧。</p>
    <ul v-else class="rows">
      <li v-for="(it, i) in rows" :key="i" class="item" :class="it.state.kind">
        <div class="line"><span class="name">{{ it.name }}</span><span class="muted small">{{ formatQuotaTime(it.registeredAt) }}</span></div>
        <div class="line">
          <span class="state">{{ it.state.label }}</span>
          <span v-if="it.state.kind === 'rewarded'" class="gain">+{{ it.reward }} 次</span>
        </div>
        <span v-if="it.state.hint" class="hint muted small">{{ it.state.hint }}</span>
      </li>
    </ul>
    <p v-if="total > rewarded" class="muted small">仅显示最近 {{ rows.length }} 条</p>
  </section>
</template>

<style scoped>
.rows { list-style: none; margin: 0; padding: 0; max-height: 420px; overflow-y: auto; }
.item { display: flex; flex-direction: column; gap: 6px; padding: 12px 0; border-bottom: 1px dashed var(--line); }
.item:last-child { border-bottom: 0; }
.line { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 4px 10px; }
.name { min-width: 0; overflow-wrap: anywhere; }
.state { padding: 0 8px; border: 1px solid; border-radius: 3px; font-size: 12px; line-height: 1.8; }
.rewarded .state { border-color: rgba(46, 107, 94, 0.4); background: var(--jade-bg); color: var(--jade); }
.pending .state { border-color: rgba(184, 139, 74, 0.5); background: var(--gold-bg); color: #8a6229; }
.capped .state { border-style: dashed; border-color: rgba(166, 52, 41, 0.5); background: var(--cinnabar-bg); color: var(--cinnabar-d); }
.gain { color: var(--jade); font-weight: 600; }
</style>
