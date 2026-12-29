<script setup lang="ts">
import { ref, watch } from 'vue'
import { quotaApi, type LedgerEntry } from '@/api/quota'
import Pager from '@/components/profile/Pager.vue'
import Loader from '@/components/ui/Loader.vue'
import { useQuotaStore } from '@/stores/quota'
import { formatQuotaTime, readingSystem, signed } from '@/utils/quota'

const SIZE = 10
const quota = useQuotaStore()
const page = ref(1)
const total = ref(0)
const list = ref<LedgerEntry[]>([])
const loading = ref(true)
const error = ref('')

watch([page, () => quota.status?.remaining], async ([p], _o, onCleanup) => {
  let live = true
  onCleanup(() => (live = false))
  error.value = ''
  try {
    const res = await quotaApi.ledger(p, SIZE)
    if (live) { list.value = res.list; total.value = res.total }
  } catch (e) {
    if (live) error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    if (live) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <section class="card stack">
    <h2 class="card-title">次数明细</h2>
    <Loader v-if="loading" />
    <p v-else-if="error" class="notice error">{{ error }}</p>
    <p v-else-if="!list.length" class="muted small">暂无记录</p>
    <ul v-else class="rows">
      <li v-for="it in list" :key="it.id" class="item">
        <div>
          <p>{{ it.reasonText }}<span v-if="it.reason === 'READING' && readingSystem(it.ref)" class="muted small"> · {{ readingSystem(it.ref) }}</span></p>
          <p class="muted small">{{ formatQuotaTime(it.createdAt) }}</p>
        </div>
        <div class="amount">
          <b :class="it.delta > 0 ? 'gain' : 'loss'">{{ signed(it.delta) }}</b>
          <p class="muted small">余 {{ it.balanceAfter }}</p>
        </div>
      </li>
    </ul>
    <Pager v-model="page" :total="total" :size="SIZE" />
  </section>
</template>

<style scoped>
.card-title { margin-bottom: 0; }
.rows { list-style: none; margin: 0; padding: 0; }
.item { display: flex; justify-content: space-between; gap: 8px; padding: 8px 0; border-bottom: 1px dashed var(--line); }
.item:last-child { border-bottom: 0; }
.amount { text-align: right; }
.gain { color: var(--jade); }
.loss { color: var(--cinnabar); }
</style>
