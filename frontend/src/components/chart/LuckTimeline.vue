<script setup lang="ts">
import type { Chart, YearInfo } from '@/api'
import { LEVEL_TEXT, currentYear, elClass, formatDateTime } from '@/utils/bazi'

const props = defineProps<{ chart: Chart; trend?: YearInfo['trend']; activeYear?: number | null; hideDates?: boolean }>()
/** 公历年份被隐藏（脱敏分享）或缺失时，改用虚岁展示 */
const yearsHidden = (d: Chart['luck']['decades'][number]) => !!props.hideDates || d.startYear == null
const decadeLabel = (d: Chart['luck']['decades'][number]) =>
  !yearsHidden(d) ? String(d.startYear) : d.startAge != null ? d.startAge + '岁起' : ''
const isCurrent = (d: Chart['luck']['decades'][number]) =>
  !props.hideDates && d.startYear != null && d.endYear != null && now >= d.startYear && now <= d.endYear
const emit = defineEmits<{ year: [year: number] }>()
const now = currentYear()
</script>

<template>
  <section class="card">
    <h2 class="card-title">大运流年<span class="spacer" /><span class="seal gold">{{ chart.luck.direction === 'FORWARD' ? '顺排' : '逆排' }}</span></h2>
    <p class="muted small intro">
      <template v-if="chart.luck.startAgeText">起运：出生后 {{ chart.luck.startAgeText }}</template>
      <template v-if="chart.luck.startDateTime && !hideDates"> · 交运 {{ formatDateTime(chart.luck.startDateTime) }}</template>
    </p>
    <ol class="track" aria-label="大运">
      <li v-for="d in chart.luck.decades" :key="d.index" :class="{ now: isCurrent(d) }">
        <span class="yr">{{ decadeLabel(d) }}</span>
        <span class="dot" />
        <span class="gz serif"><b :class="elClass(d.ganZhi[0])">{{ d.ganZhi[0] }}</b><b :class="elClass(d.ganZhi[1])">{{ d.ganZhi[1] }}</b></span>
        <span class="god">{{ d.ganTenGod }}</span>
        <span class="age">{{ !yearsHidden(d) && d.startAge != null ? d.startAge + '岁起' : '' }}</span>
      </li>
    </ol>
    <template v-if="trend?.length">
      <div class="label sub">近年流年</div>
      <div class="years">
        <button v-for="t in trend" :key="t.year" type="button" class="year" :class="{ on: t.year === activeYear }" :aria-pressed="t.year === activeYear" @click="emit('year', t.year)">
          <span class="y">{{ t.year }}</span>
          <span class="serif g"><b :class="elClass(t.ganZhi[0])">{{ t.ganZhi[0] }}</b><b :class="elClass(t.ganZhi[1])">{{ t.ganZhi[1] }}</b></span>
          <span v-if="t.level" class="tag" :class="'lv-' + t.level">{{ LEVEL_TEXT[t.level] }}</span>
        </button>
      </div>
    </template>
  </section>
</template>

<style scoped>
.intro { margin: -8px 0 14px; }
.track { list-style: none; margin: 0; padding: 0 0 6px; display: grid; grid-auto-flow: column; grid-auto-columns: minmax(72px, 1fr); overflow-x: auto; scrollbar-width: thin; }
.track li { position: relative; display: flex; flex-direction: column; align-items: center; gap: 2px; padding: 6px 2px; }
.track li::before { content: ""; position: absolute; top: 33px; left: 0; right: 0; height: 1px; background: var(--line-2); }
.yr { font-size: 12px; color: var(--muted); height: 18px; }
.dot { width: 9px; height: 9px; border-radius: 50%; background: var(--card); border: 2px solid var(--gold); position: relative; margin: 3px 0 6px; }
.now .dot { background: var(--cinnabar); border-color: var(--cinnabar); box-shadow: 0 0 0 4px rgba(166, 52, 41, 0.15); }
.now .yr { color: var(--cinnabar); font-weight: 600; }
.gz { display: flex; flex-direction: column; font-size: 22px; line-height: 1.2; }
.god { font-size: 12px; }
.age { font-size: 11px; color: var(--faint); }
.sub { margin: 16px 0 8px; }
.years { display: grid; grid-template-columns: repeat(auto-fill, minmax(78px, 1fr)); gap: 8px; }
.year { display: flex; flex-direction: column; align-items: center; gap: 2px; padding: 8px 4px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; transition: border-color 0.2s, transform 0.2s; }
.year:hover { border-color: var(--gold); }
.year.on { border-color: var(--cinnabar); box-shadow: 0 0 0 2px rgba(166, 52, 41, 0.15); }
.y { font-size: 12px; color: var(--muted); }
.g { font-size: 18px; }
</style>
