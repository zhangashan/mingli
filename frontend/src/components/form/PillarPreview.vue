<script setup lang="ts">
import { computed, toRef } from 'vue'
import type { BirthInput, ChartOptions, Pillar, PillarKey } from '@/api'
import { usePillarPreview } from '@/composables/usePillarPreview'
import { elClass } from '@/utils/bazi'

const props = defineProps<{ birth: BirthInput; options: ChartOptions }>()
const { status, chart, message, hint } = usePillarPreview(toRef(props, 'birth'), toRef(props, 'options'))

const COLS: { key: PillarKey; label: string }[] = [
  { key: 'year', label: '年柱' },
  { key: 'month', label: '月柱' },
  { key: 'day', label: '日柱' },
  { key: 'hour', label: '时柱' },
]

const visible = computed(() => props.birth.calendarType !== 'PILLARS')
const cols = computed(() => {
  const p = chart.value?.pillars
  return COLS.map((c) => ({ ...c, pillar: (p ? p[c.key] : null) as Pillar | null }))
})
const text = computed(() => cols.value.map((c) => c.pillar?.ganZhi).filter(Boolean).join(' '))
const lunar = computed(() => chart.value?.calendar.lunarText ?? '')
const solar = computed(() => {
  const dt = chart.value?.calendar.solarDateTime
  return dt ? dt.slice(0, 16).replace('T', ' ') : ''
})
const trueSolar = computed(() => {
  const c = chart.value?.calendar
  if (!c?.trueSolarTimeApplied || !c.trueSolarDateTime) return ''
  return `已按${c.birthplace?.name ?? '出生地'}校正为真太阳时 ${c.trueSolarDateTime.slice(11, 16)}`
})
</script>

<template>
  <section v-if="visible" class="preview" :class="status" aria-live="polite" aria-label="生辰八字预览">
    <header class="head">
      <span class="seal">八字</span>
      <h3>生辰八字</h3>
      <span class="spacer" />
      <span v-if="status === 'loading'" class="state">正在换算…</span>
      <span v-else-if="status === 'ready'" class="state ok">已自动换算</span>
    </header>

    <div class="cols" :class="{ dim: status !== 'ready' }">
      <div v-for="c in cols" :key="c.key" class="col">
        <span class="col-label">{{ c.label }}</span>
        <template v-if="status === 'ready' && c.pillar">
          <b class="gz serif" :class="elClass(c.pillar.gan)">{{ c.pillar.gan }}</b>
          <b class="gz serif" :class="elClass(c.pillar.zhi)">{{ c.pillar.zhi }}</b>
          <small class="god">{{ c.pillar.ganTenGod }}</small>
        </template>
        <template v-else-if="status === 'ready' && c.key === 'hour'">
          <b class="gz serif muted">—</b>
          <b class="gz serif muted">—</b>
          <small class="god">时辰不详</small>
        </template>
        <template v-else>
          <b class="gz serif ph" :class="{ pulse: status === 'loading' }">{{ status === 'loading' ? '◌' : '·' }}</b>
          <b class="gz serif ph" :class="{ pulse: status === 'loading' }">{{ status === 'loading' ? '◌' : '·' }}</b>
          <small class="god">&nbsp;</small>
        </template>
      </div>
    </div>

    <p v-if="status === 'ready'" class="line serif result">{{ text }}<span v-if="chart?.threePillarsOnly" class="muted small"> （时辰不详，仅三柱）</span></p>
    <p v-if="status === 'ready' && (lunar || solar)" class="muted small line">
      <span v-if="solar">公历 {{ solar }}</span><span v-if="solar && lunar"> · </span><span v-if="lunar">农历 {{ lunar }}</span>
    </p>
    <p v-if="status === 'ready' && trueSolar" class="muted small line">{{ trueSolar }}</p>
    <p v-else-if="status === 'idle'" class="muted small line">{{ hint }}</p>
    <p v-else-if="status === 'loading'" class="muted small line">正在根据出生年月日时换算四柱…</p>
    <p v-else-if="status === 'error'" class="small line err" role="status">{{ message }}</p>
  </section>
</template>

<style scoped>
.preview {
  position: relative; padding: 14px 16px 12px; border: 1px solid var(--line-2); border-radius: var(--r-s);
  background: linear-gradient(180deg, #fbf7ee, #f6efe0); overflow: hidden;
}
.preview::before { content: ""; position: absolute; inset: 4px; border: 1px solid rgba(184, 139, 74, 0.28); border-radius: 4px; pointer-events: none; }
.preview.error { border-color: #d9b3a8; }
.head { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.head h3 { font-size: 16px; letter-spacing: 0.14em; }
.state { font-size: 12px; color: var(--muted); }
.state.ok { color: #8f6a33; }
.cols { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; transition: opacity 0.2s; }
.col { display: flex; flex-direction: column; align-items: center; gap: 1px; padding: 8px 4px 6px; border-radius: 6px; background: rgba(255, 253, 248, 0.8); border: 1px solid var(--line); }
.col-label { font-family: var(--serif); font-size: 12px; letter-spacing: 0.2em; color: #8f6a33; margin-bottom: 2px; }
.gz { font-size: 28px; line-height: 1.2; font-weight: 600; }
.god { font-size: 12px; color: var(--muted); margin-top: 3px; }
.ph { color: var(--line-2); font-weight: 400; }
.pulse { animation: breathe 1.2s ease-in-out infinite; }
@keyframes breathe { 50% { opacity: 0.35; } }
.line { margin: 10px 0 0; text-align: center; }
.result { font-size: 17px; letter-spacing: 0.18em; color: #4a3b2a; }
.err { color: var(--cinnabar); }
@media (prefers-reduced-motion: reduce) { .pulse { animation: none; } }
@media (max-width: 860px) { .gz { font-size: 24px; } .cols { gap: 6px; } }
</style>
