<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { historyApi, MODULE_NAMES, formatTime, type HistoryItem, type HistoryModule } from '@/api/retention'
import { toast } from '@/composables/useToast'

const router = useRouter()
const MODULES = Object.keys(MODULE_NAMES) as HistoryModule[]
const module = ref<HistoryModule | ''>('')
const page = ref(1)
const size = 10
const total = ref(0)
const list = ref<HistoryItem[]>([])
const loading = ref(true)
const confirmId = ref<number | null>(null)

async function load() {
  loading.value = true
  try {
    const r = await historyApi.list({ module: module.value || undefined, page: page.value, size })
    list.value = r.list
    total.value = r.total
  } catch {
    list.value = []
  } finally {
    loading.value = false
  }
}
watch(module, () => { page.value = 1 })
watch([module, page], load)
onMounted(load)

async function remove(id: number) {
  if (confirmId.value !== id) { confirmId.value = id; return }
  try {
    await historyApi.remove(id)
    toast('已删除这条历史', 'success')
    confirmId.value = null
    if (list.value.length === 1 && page.value > 1) page.value--
    else await load()
  } catch { /* handled */ }
}
const pages = () => Math.max(1, Math.ceil(total.value / size))
</script>

<template>
  <section class="card hist">
    <div class="filters" role="group" aria-label="按板块筛选">
      <button type="button" class="chip" :class="{ on: module === '' }" @click="module = ''">全部</button>
      <button v-for="m in MODULES" :key="m" type="button" class="chip" :class="{ on: module === m }" @click="module = m">{{ MODULE_NAMES[m] }}</button>
    </div>
    <p class="muted small">每次测算自动记录，最多保留最近 500 条；重新打开不扣次数。</p>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="!list.length" class="empty">暂无测算历史</p>
    <ul v-else class="items">
      <li v-for="h in list" :key="h.id" class="item">
        <div class="main">
          <div class="row"><span class="mod">{{ h.moduleName }}</span><b class="title">{{ h.title }}</b><span v-if="h.hasNote" class="note-flag">有笔记</span></div>
          <div v-if="h.module === 'HEPAN'" class="parties">
            <p class="muted small"><span class="side">甲方</span>{{ h.partyASummary ?? '—' }}</p>
            <p class="muted small"><span class="side">乙方</span>{{ h.partyBSummary ?? '—' }}</p>
          </div>
          <p v-else-if="h.inputSummary" class="muted small">输入：{{ h.inputSummary }}</p>
          <p v-if="h.resultSummary" class="sum">{{ h.resultSummary }}</p>
          <p class="muted small">{{ formatTime(h.createdAt) }}</p>
        </div>
        <div class="acts">
          <button type="button" class="btn btn-sm" @click="router.push('/history/' + h.id)">查看</button>
          <button type="button" class="btn btn-sm danger" @click="remove(h.id)">{{ confirmId === h.id ? '确认删除' : '删除' }}</button>
        </div>
      </li>
    </ul>
    <div v-if="total > size" class="pager">
      <button type="button" class="btn btn-sm" :disabled="page <= 1" @click="page--">上一页</button>
      <span>{{ page }} / {{ pages() }}</span>
      <button type="button" class="btn btn-sm" :disabled="page >= pages()" @click="page++">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.hist { display: flex; flex-direction: column; gap: 12px; }
.filters { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { min-height: 34px; padding: 0 12px; border: 1px solid var(--line-2); border-radius: 17px; background: var(--card); font-size: 14px; }
.chip.on { background: var(--cinnabar); border-color: var(--cinnabar); color: #fbf3e6; }
.items { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.item { display: flex; gap: 12px; justify-content: space-between; padding: 12px; border: 1px solid var(--line); border-radius: var(--r-s); min-width: 0; }
.main { min-width: 0; flex: 1; display: flex; flex-direction: column; gap: 4px; }
.row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; min-width: 0; }
.title { overflow-wrap: anywhere; }
.mod { flex: none; font-size: 12px; padding: 1px 8px; border-radius: 10px; background: var(--paper-2); color: var(--cinnabar); }
.parties { display: flex; flex-direction: column; gap: 2px; }
.side { display: inline-block; margin-right: 6px; padding: 0 6px; border-radius: 8px; background: var(--paper-2); color: var(--cinnabar); }
.note-flag { font-size: 12px; color: var(--gold); }
.sum { overflow-wrap: anywhere; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.acts { display: flex; flex-direction: column; gap: 6px; flex: none; }
.btn-sm { min-height: 34px; padding: 0 12px; font-size: 14px; }
.danger { color: var(--cinnabar); }
.pager { display: flex; align-items: center; justify-content: center; gap: 12px; }
@media (max-width: 480px) { .item { flex-direction: column; } .acts { flex-direction: row; } }
</style>
