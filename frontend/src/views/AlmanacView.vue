<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { almanacApi, type Almanac } from '@/api/retention'

const route = useRoute()
const router = useRouter()
const data = ref<Almanac | null>(null)
const loading = ref(true)
const error = ref('')
const date = ref(typeof route.query.date === 'string' ? route.query.date : '')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await almanacApi.get(date.value || undefined)
    if (!date.value) date.value = data.value.date
  } catch (e) {
    error.value = e instanceof Error ? e.message : '查询失败'
  } finally { loading.value = false }
}
onMounted(load)
watch(date, (d) => {
  if (!d) return
  router.replace({ query: { ...route.query, date: d } })
  load()
})

function shift(days: number) {
  const base = data.value?.date ?? date.value
  if (!base) return
  const d = new Date(base + 'T12:00:00Z')
  d.setUTCDate(d.getUTCDate() + days)
  date.value = d.toISOString().slice(0, 10)
}
function today() {
  const now = new Date(Date.now() + 8 * 3600_000)
  date.value = now.toISOString().slice(0, 10)
}
const fmt = (t: string | null | undefined) => (t ? t.replace('T', ' ').slice(0, 16) : '—')
/** 查询日期当天交节的节气（北京时间日期与查询日期相同）；不是交节日时为 null */
const termOnDay = computed(() => {
  const d = data.value
  if (!d) return null
  const all = [...d.yearTerms, d.previousTerm, d.currentTerm, d.nextTerm].filter((t): t is NonNullable<typeof t> => !!t)
  return all.find((t) => t.time.slice(0, 10) === d.date) ?? null
})
const lead = computed(() => {
  if (!data.value?.monthDays.length) return 0
  const d = new Date(data.value.monthDays[0].date + 'T12:00:00Z')
  return (d.getUTCDay() + 6) % 7
})
</script>

<template>
  <div class="page almanac">
    <div class="page-head">
      <div><h1>干支历与节气</h1><p>年月日干支、农历与二十四节气时刻（北京时间）</p></div>
      <div class="picker">
        <button type="button" class="btn btn-sm" @click="shift(-1)">前一天</button>
        <input v-model="date" type="date" min="1900-01-01" max="2100-12-31" aria-label="选择日期" />
        <button type="button" class="btn btn-sm" @click="shift(1)">后一天</button>
        <button type="button" class="btn btn-sm" @click="today">今天</button>
      </div>
    </div>
    <p v-if="loading && !data" class="muted">加载中…</p>
    <p v-if="error" class="empty">{{ error }}</p>
    <template v-if="data">
      <section class="card day">
        <div class="date-line"><b>{{ data.date }}</b><span>{{ data.weekday }}</span><span class="muted">农历{{ data.lunarText }}</span><span class="muted">{{ data.lunarYearGanzhi }}年 · 属{{ data.zodiac }}</span></div>
        <div class="pillars">
          <div class="pillar"><span class="lbl">年柱</span><span class="gz serif">{{ data.year.ganZhi }}</span></div>
          <div class="pillar"><span class="lbl">月柱</span><span class="gz serif">{{ data.month.ganZhi }}</span></div>
          <div class="pillar"><span class="lbl">日柱</span><span class="gz serif">{{ data.day.ganZhi }}</span></div>
        </div>
        <p v-if="termOnDay" class="term-day" data-testid="term-on-day">当日交节：<b>{{ termOnDay.name }}</b> {{ fmt(termOnDay.time) }}（北京时间）</p>
        <div class="terms">
          <div><span class="lbl">当前节气</span><b>{{ data.currentTerm?.name ?? '—' }}</b><span class="muted small">{{ fmt(data.currentTerm?.time) }} 交节</span></div>
          <div><span class="lbl">下一节气</span><b>{{ data.nextTerm?.name ?? '—' }}</b><span class="muted small">{{ fmt(data.nextTerm?.time) }}</span></div>
        </div>
        <p class="muted small">{{ data.note }}</p>
      </section>

      <section class="card">
        <h2 class="card-title">{{ data.date.slice(0, 7) }} 日柱</h2>
        <div class="grid week"><span v-for="w in ['一','二','三','四','五','六','日']" :key="w">{{ w }}</span></div>
        <div class="grid">
          <span v-for="i in lead" :key="'b' + i" />
          <button v-for="d in data.monthDays" :key="d.date" type="button" class="cell" :class="{ on: d.date === data.date }" @click="date = d.date">
            <span class="d">{{ Number(d.date.slice(8)) }}</span><span class="g serif">{{ d.dayGanzhi }}</span><span class="l">{{ d.lunarText }}</span>
          </button>
        </div>
      </section>

      <section class="card">
        <h2 class="card-title">{{ data.date.slice(0, 4) }} 年二十四节气</h2>
        <ul class="terms24">
          <li v-for="t in data.yearTerms" :key="t.name" :class="{ cur: t.name === data.currentTerm?.name }">
            <b>{{ t.name }}</b><span class="muted small">{{ fmt(t.time) }}</span>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped>
.picker { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.picker input { min-height: 36px; padding: 0 8px; border: 1px solid var(--line-2); border-radius: var(--r-s); background: #fffdf8; font: inherit; max-width: 100%; }
.btn-sm { min-height: 36px; padding: 0 10px; font-size: 14px; }
.day { display: flex; flex-direction: column; gap: 14px; }
.date-line { display: flex; gap: 10px; flex-wrap: wrap; align-items: baseline; font-size: 16px; }
.pillars { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.pillar { display: flex; flex-direction: column; align-items: center; padding: 12px 4px; border: 1px solid var(--line); border-radius: var(--r-s); background: var(--paper-2); }
.gz { font-size: 34px; letter-spacing: 0.1em; color: var(--cinnabar); }
.lbl { color: var(--muted); font-size: 13px; }
.term-day { margin: 0; padding: 8px 12px; border-radius: var(--r-s); background: var(--gold-bg, #f6efe0); font-size: 14px; }
.terms { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.terms > div { display: flex; flex-direction: column; gap: 2px; padding: 10px 12px; border: 1px solid var(--line); border-radius: var(--r-s); min-width: 0; }
.grid { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 4px; }
.week { margin-bottom: 4px; }
.week span { text-align: center; color: var(--muted); font-size: 13px; }
.cell { display: flex; flex-direction: column; align-items: center; padding: 4px 0; border: 1px solid transparent; border-radius: 6px; background: none; min-width: 0; }
.cell.on { border-color: var(--cinnabar); background: #fbf1ec; }
.cell .d { font-size: 14px; }
.cell .g { font-size: 13px; color: var(--cinnabar); }
.cell .l { font-size: 11px; color: var(--muted); }
.terms24 { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 6px; }
.terms24 li { display: flex; justify-content: space-between; gap: 6px; padding: 6px 10px; border: 1px solid var(--line); border-radius: 6px; min-width: 0; }
.terms24 li.cur { border-color: var(--cinnabar); background: #fbf1ec; }
@media (max-width: 420px) { .gz { font-size: 28px; } .cell .l { display: none; } .terms { grid-template-columns: minmax(0, 1fr); } }
</style>
