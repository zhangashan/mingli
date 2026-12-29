<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { historyApi, formatTime, type HistoryDetail } from '@/api/retention'
import type { HepanRequest, HepanResult } from '@/api/hepan'
import { useHepanStore } from '@/stores/hepan'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import NoteEditor from '@/components/retention/NoteEditor.vue'
import SaveFavoriteButton from '@/components/retention/SaveFavoriteButton.vue'
import { toast } from '@/composables/useToast'

const route = useRoute()
const router = useRouter()
const detail = ref<HistoryDetail | null>(null)
const loading = ref(true)
const error = ref('')
const confirmDelete = ref(false)

async function load() {
  loading.value = true
  error.value = ''
  try {
    detail.value = await historyApi.open(Number(route.params.id))
    if (detail.value.readingPass) {
      try { sessionStorage.setItem('zw_history_pass', detail.value.readingPass) } catch { /* ignore */ }
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '无法打开这条历史'
  } finally {
    loading.value = false
  }
}
watch(() => route.params.id, load, { immediate: true })

interface Line { label: string; text: string }

/** 从结果快照中提取可读文字，全部按纯文本展示。 */
function collect(node: unknown, out: Line[], depth = 0) {
  if (out.length >= 80 || depth > 6 || node == null) return
  if (Array.isArray(node)) { node.forEach((x) => collect(x, out, depth + 1)); return }
  if (typeof node !== 'object') return
  const o = node as Record<string, unknown>
  const title = typeof o.title === 'string' ? o.title : ''
  const text = typeof o.plainText === 'string' && o.plainText ? o.plainText : typeof o.text === 'string' ? o.text : typeof o.verdict === 'string' ? o.verdict : ''
  if (text && (title || 'polarity' in o || 'ruleId' in o || 'verdict' in o)) out.push({ label: title, text })
  for (const [k, v] of Object.entries(o)) {
    if (k === 'citations' || k === 'input' || k === 'methodCitations') continue
    if (v && typeof v === 'object') collect(v, out, depth + 1)
  }
}
const lines = computed(() => {
  const out: Line[] = []
  collect(detail.value?.result, out)
  return out
})

const hepan = useHepanStore()
const extras = useSiteExtrasStore()
const hepanResult = computed(() => {
  const d = detail.value
  const r = d?.module === 'HEPAN' ? (d.result as HepanResult | null) : null
  return r?.partyA?.chart && r.partyB?.chart && Array.isArray(r.sections) && d?.input ? r : null
})
function openHepan() {
  const d = detail.value
  if (!d || !hepanResult.value) return
  hepan.restore(d.input as HepanRequest, hepanResult.value, d.readingPass ?? null)
  router.push('/hepan')
}

async function remove() {
  if (!detail.value) return
  if (!confirmDelete.value) { confirmDelete.value = true; return }
  try {
    await historyApi.remove(detail.value.id)
    toast('已删除这条历史', 'success')
    router.replace({ path: '/profile', query: { tab: 'timeline' } })
  } catch { /* handled */ }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h1>测算历史详情</h1><p>重新打开保存时的结果，不扣次数</p></div>
      <RouterLink class="btn" :to="{ path: '/profile', query: { tab: 'timeline' } }">返回测算历史</RouterLink>
    </div>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="error" class="empty">{{ error }}</p>
    <template v-else-if="detail">
      <section class="card head">
        <div class="row">
          <span class="mod">{{ detail.moduleName }}</span>
          <b class="title">{{ detail.title }}</b>
        </div>
        <div v-if="detail.module === 'HEPAN'" class="parties">
          <p><span class="side">甲方</span>{{ detail.partyASummary ?? '—' }}</p>
          <p><span class="side">乙方</span>{{ detail.partyBSummary ?? '—' }}</p>
        </div>
        <p v-else-if="detail.inputSummary" class="muted">输入：{{ detail.inputSummary }}</p>
        <p v-if="detail.resultSummary" class="sum">{{ detail.resultSummary }}</p>
        <p class="muted small">{{ formatTime(detail.createdAt) }}</p>
        <div class="acts">
          <RouterLink v-if="detail.recordId && detail.recordAvailable" class="btn btn-sm" :to="'/report/' + detail.recordId">打开完整报告</RouterLink>
          <button v-if="hepanResult && extras.isOn('BAZI')" type="button" class="btn btn-sm" @click="openHepan">打开完整合盘</button>
          <SaveFavoriteButton v-if="detail.resultSummary" kind="CONCLUSION" :title="detail.title" :content="detail.resultSummary" :module="detail.module" />
          <button type="button" class="btn btn-sm danger" @click="remove">{{ confirmDelete ? '确认删除' : '删除' }}</button>
        </div>
      </section>
      <section v-if="lines.length" class="card">
        <h2 class="card-title">结果内容</h2>
        <ul class="lines">
          <li v-for="(l, i) in lines" :key="i">
            <div class="lrow"><b v-if="l.label">{{ l.label }}</b><span class="spacer" /><SaveFavoriteButton kind="CONCLUSION" :title="l.label || detail.title" :content="l.text" :module="detail.module" /></div>
            <p>{{ l.text }}</p>
          </li>
        </ul>
      </section>
      <section class="card">
        <NoteEditor target-type="HISTORY" :target-id="detail.id" />
      </section>
    </template>
  </div>
</template>

<style scoped>
.head { display: flex; flex-direction: column; gap: 6px; }
.row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; min-width: 0; }
.title { font-size: 18px; overflow-wrap: anywhere; }
.mod { font-size: 12px; padding: 1px 8px; border-radius: 10px; background: var(--paper-2); color: var(--cinnabar); }
.parties { display: flex; flex-direction: column; gap: 4px; }
.side { display: inline-block; margin-right: 6px; padding: 0 6px; border-radius: 8px; background: var(--paper-2); color: var(--cinnabar); font-size: 13px; }
.sum { overflow-wrap: anywhere; }
.acts { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 6px; }
.btn-sm { min-height: 34px; padding: 0 12px; font-size: 14px; }
.danger { color: var(--cinnabar); }
.lines { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 12px; }
.lines li { border-bottom: 1px dashed var(--line); padding-bottom: 10px; min-width: 0; }
.lines p { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; }
.lrow { display: flex; align-items: center; gap: 8px; }
.lrow .spacer { flex: 1; }
</style>
