<script setup lang="ts">
import { computed, onMounted, ref, shallowRef } from 'vue'
import { profileApi, type Profile } from '@/api'
import type { HepanItem, HepanSectionKey } from '@/api/hepan'
import HepanChart from '@/components/hepan/HepanChart.vue'
import HepanItemCard from '@/components/hepan/HepanItemCard.vue'
import PartyForm from '@/components/hepan/PartyForm.vue'
import { emptyDraft, fromInput, toInput, validateDraft } from '@/components/hepan/draft'
import { useHepanStore } from '@/stores/hepan'
import { useQuotaStore } from '@/stores/quota'

const store = useHepanStore()
const quota = useQuotaStore()
store.sync()

const a = ref(store.saved ? fromInput(store.saved.request.partyA) : emptyDraft())
const b = ref(store.saved ? fromInput(store.saved.request.partyB) : emptyDraft())
const editing = ref(!store.saved)
const error = ref('')
const profiles = shallowRef<Profile[]>([])
const tab = ref<HepanSectionKey | 'ALL'>('ALL')
const picked = ref<{ key: string; index: number } | null>(null)

onMounted(async () => {
  try {
    profiles.value = (await profileApi.list({ size: 100 }, { silent: true })).list
  } catch {
    /* 档案不可用时仍可手动填写 */
  }
})

const request = computed(() => ({ partyA: toInput(a.value), partyB: toInput(b.value) }))
const resume = computed(() => store.canResume(request.value))
const result = computed(() => (editing.value ? null : store.saved?.result ?? null))
const sections = computed(() => (result.value?.sections ?? []).filter((s) => tab.value === 'ALL' || s.key === tab.value))
const keyOf = (sec: string, i: number) => `${sec}-${i}`

const marked = computed(() => {
  const out = new Set<string>()
  if (!picked.value || !result.value) return out
  const [sec, i] = picked.value.key.split('-')
  const item: HepanItem | undefined = result.value.sections.find((s) => s.key === sec)?.items[Number(i)]
  const link = item?.links[picked.value.index]
  for (const m of link?.members ?? []) out.add(`${m.side}:${m.position}:${link!.type === 'HE' ? 'g' : 'z'}`)
  return out
})

function pick(key: string, index: number) {
  picked.value = picked.value?.key === key && picked.value.index === index ? null : { key, index }
}
function swap() {
  ;[a.value, b.value] = [b.value, a.value]
}
async function submit() {
  const ea = validateDraft(a.value), eb = validateDraft(b.value)
  error.value = ea ? '甲方：' + ea : eb ? '乙方：' + eb : ''
  if (error.value) return
  try {
    await store.submit(request.value)
    editing.value = false
    tab.value = 'ALL'
    picked.value = null
    window.scrollTo({ top: 0 })
  } catch {
    /* 错误已由请求层提示 */
  }
}
</script>

<template>
  <div class="page hepan">
    <div class="page-head">
      <div>
        <h1>八字合盘</h1>
        <p>并排对照两张命盘的干支关系，适用于家人、朋友、伙伴等任意关系。</p>
      </div>
      <button v-if="result" type="button" class="btn" @click="editing = true">修改信息</button>
      <button v-else-if="store.saved" type="button" class="btn" @click="editing = false">返回上次结果</button>
    </div>

    <form v-if="!result" class="stack" novalidate @submit.prevent="submit">
      <div class="grid-2 forms">
        <PartyForm v-model="a" label="甲方" :profiles="profiles" />
        <PartyForm v-model="b" label="乙方" :profiles="profiles" />
      </div>
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      <div class="row actions">
        <button type="submit" class="btn btn-primary go" :disabled="store.loading">{{ store.loading ? '正在对照…' : resume ? '查看结果' : '开始合盘' }}</button>
        <button type="button" class="btn" @click="swap">交换甲乙</button>
        <span v-if="quota.visible" class="muted small">{{ resume ? '信息未变，继续查看不重复扣次' : '每次合盘使用 1 次测算机会' }}</span>
      </div>
    </form>

    <template v-else>
      <div class="charts">
        <HepanChart :party="result.partyA" :marked="marked" />
        <HepanChart :party="result.partyB" :marked="marked" />
      </div>
      <div class="notice notices"><div><p v-for="n in result.notices" :key="n">{{ n }}</p></div></div>
      <div class="tabs" role="tablist" aria-label="对照项目">
        <button type="button" role="tab" :aria-selected="tab === 'ALL'" @click="tab = 'ALL'">全部</button>
        <button v-for="s in result.sections" :key="s.key" type="button" role="tab" :aria-selected="tab === s.key" @click="tab = s.key">{{ s.title }}</button>
      </div>
      <section v-for="s in sections" :key="s.key" class="card">
        <h2 class="card-title">{{ s.title }}</h2>
        <p class="muted small intro">{{ s.intro }}<template v-if="s.key === 'RELATIONS' && s.items.length">点击某条事实可在上方命盘中标出。</template></p>
        <p v-if="s.emptyText" class="muted">{{ s.emptyText }}</p>
        <HepanItemCard v-for="(it, i) in s.items" :key="i" :item="it" :active="picked?.key === keyOf(s.key, i) ? picked.index : null" @pick="pick(keyOf(s.key, i), $event)" />
      </section>
    </template>
  </div>
</template>

<style scoped>
.hepan > * { min-width: 0; }
.forms, .charts { gap: 16px; }
.charts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); }
.go { min-width: 140px; }
.tabs { display: flex; flex-wrap: wrap; gap: 8px; }
.tabs button { min-height: 36px; padding: 0 14px; border: 1px solid var(--line-2); border-radius: 18px; background: var(--card); font-size: 14px; color: var(--muted); }
.tabs button[aria-selected='true'] { background: var(--ink-2); border-color: var(--ink-2); color: var(--gold-l); }
.card-title { margin-bottom: 6px; }
.intro { margin-bottom: 12px; }
@media (max-width: 860px) {
  .charts { gap: 6px; }
  .go { flex: 1; }
  .actions .small { width: 100%; }
  .tabs { gap: 6px; }
  .tabs button { min-height: 40px; padding: 0 12px; font-size: 13px; }
}
</style>
