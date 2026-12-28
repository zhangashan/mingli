<script setup lang="ts">
import { computed } from 'vue'
import type { Chart, PillarKey } from '@/api'
import { ELEMENT_NAME, GENDER_TEXT, WEIGHT_TEXT, elClass, elementOf, formatDateTime } from '@/utils/bazi'

const props = defineProps<{ chart: Chart; hideBirth?: boolean }>()
const KEYS: { key: PillarKey; label: string }[] = [
  { key: 'year', label: '年柱' }, { key: 'month', label: '月柱' }, { key: 'day', label: '日柱' }, { key: 'hour', label: '时柱' },
]
const cols = computed(() => KEYS.map((k) => ({ ...k, p: props.chart.pillars[k.key] })))
const cal = computed(() => props.chart.calendar)
const masterEl = computed(() => elementOf(props.chart.dayMaster))
const policy = computed(() => (cal.value.lateZiDayPolicy === 'NO_CHANGE' ? '晚子时不换日' : cal.value.lateZiDayPolicy))
</script>

<template>
  <section class="card board">
    <header class="head">
      <span class="seal solid">{{ GENDER_TEXT[chart.gender] }}</span>
      <span class="meta">日主 <b class="serif" :class="elClass(chart.dayMaster)">{{ chart.dayMaster }}{{ masterEl ? ELEMENT_NAME[masterEl] : '' }}</b></span>
      <span v-if="chart.zodiac" class="meta">生肖 {{ chart.zodiac }}</span>
      <span v-if="chart.threePillarsOnly" class="seal gold">三柱</span>
      <span class="spacer" />
      <span v-if="hideBirth" class="muted small">出生日期已隐藏</span>
      <span v-else class="muted small dates">
        <span v-if="cal.solarDateTime">公历 {{ formatDateTime(cal.solarDateTime) }}</span>
        <span v-if="cal.lunarText">农历 {{ cal.lunarText }}</span>
      </span>
    </header>

    <div class="table" role="table" aria-label="四柱八字">
      <div class="r labels" role="row">
        <span class="rh" role="rowheader" />
        <span v-for="c in cols" :key="c.key" role="columnheader" :class="{ day: c.key === 'day' }">{{ c.label }}</span>
      </div>
      <div class="r" role="row">
        <span class="rh" role="rowheader">主星</span>
        <span v-for="c in cols" :key="c.key" role="cell" class="god" :class="[elClass(c.p?.gan), { day: c.key === 'day' }]">{{ c.p?.ganTenGod ?? '—' }}</span>
      </div>
      <div class="r big" role="row">
        <span class="rh" role="rowheader">天干</span>
        <span v-for="c in cols" :key="c.key" role="cell" class="gz serif" :class="[elClass(c.p?.gan), { day: c.key === 'day' }]">{{ c.p?.gan ?? '?' }}</span>
      </div>
      <div class="r big" role="row">
        <span class="rh" role="rowheader">地支</span>
        <span v-for="c in cols" :key="c.key" role="cell" class="gz serif" :class="[elClass(c.p?.zhi), { day: c.key === 'day' }]">{{ c.p?.zhi ?? '?' }}</span>
      </div>
      <div class="r" role="row">
        <span class="rh" role="rowheader">藏干</span>
        <span v-for="c in cols" :key="c.key" role="cell" class="hidden" :class="{ day: c.key === 'day' }">
          <span v-for="h in c.p?.hiddenStems ?? []" :key="h.gan" :title="WEIGHT_TEXT[h.weight]">
            <b :class="elClass(h.gan)">{{ h.gan }}</b><small>{{ h.tenGod }}</small>
          </span>
          <span v-if="!c.p?.hiddenStems.length" class="muted">—</span>
        </span>
      </div>
      <div class="r minor" role="row">
        <span class="rh" role="rowheader">纳音</span>
        <span v-for="c in cols" :key="c.key" role="cell" :class="{ day: c.key === 'day' }">{{ c.p?.naYin ?? '—' }}</span>
      </div>
      <div class="r minor" role="row">
        <span class="rh" role="rowheader">宫分</span>
        <span v-for="c in cols" :key="c.key" role="cell" :class="{ day: c.key === 'day' }">{{ c.p?.palace ?? '—' }}</span>
      </div>
    </div>

    <footer class="foot muted small">
      <template v-if="!hideBirth && cal.trueSolarTimeApplied">
        <span v-if="cal.beijingTime">北京时间 {{ formatDateTime(cal.beijingTime) }}</span>
        <span v-if="cal.trueSolarDateTime" class="jade">真太阳时 {{ formatDateTime(cal.trueSolarDateTime) }}<template v-if="cal.birthplace">（{{ cal.birthplace.name }}）</template></span>
      </template>
      <span v-else-if="!hideBirth && cal.beijingTime">按北京时间排盘</span>
      <span v-if="policy">{{ policy }}</span>
      <span class="legend" aria-label="五行配色">
        <i v-for="(n, k) in ELEMENT_NAME" :key="k" :class="'el-' + k">{{ n }}</i>
      </span>
    </footer>
  </section>
</template>

<style scoped>
.head { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 16px; }
.meta { font-size: 14px; color: var(--muted); }
.meta b { font-size: 18px; margin-left: 2px; }
.dates { display: flex; gap: 14px; flex-wrap: wrap; }
.table { border: 1px solid var(--line); border-radius: 8px; overflow: hidden; background: #fffdf8; }
.r { display: grid; grid-template-columns: 64px repeat(4, minmax(0, 1fr)); border-top: 1px solid var(--line); }
.r:first-child { border-top: 0; }
.r > span { display: flex; align-items: center; justify-content: center; padding: 8px 4px; text-align: center; border-left: 1px solid var(--line); min-width: 0; }
.r > .rh { border-left: 0; color: var(--muted); font-size: 13px; background: #f8f3e8; font-family: var(--serif); }
.labels > span { font-family: var(--serif); color: var(--muted); letter-spacing: 0.2em; background: #f8f3e8; }
.r > .day { background: rgba(184, 139, 74, 0.1); }
.labels > .day { color: var(--cinnabar); }
.god { font-weight: 600; font-size: 14px; }
.big > .gz { font-size: 40px; line-height: 1.2; font-weight: 700; padding: 10px 0; }
.hidden { flex-direction: column; gap: 2px; }
.hidden > span { display: flex; gap: 4px; align-items: baseline; }
.hidden b { font-family: var(--serif); }
.hidden small { color: var(--muted); font-size: 12px; }
.minor { font-size: 13px; color: var(--muted); }
.foot { display: flex; flex-wrap: wrap; gap: 6px 16px; margin-top: 12px; align-items: center; }
.jade { color: var(--jade); }
.legend { margin-left: auto; display: flex; gap: 8px; }
.legend i { font-style: normal; font-family: var(--serif); font-weight: 700; }
@media (max-width: 860px) {
  .r { grid-template-columns: 40px repeat(4, minmax(0, 1fr)); }
  .r > span { padding: 7px 2px; }
  .r > .rh { font-size: 12px; }
  .labels > span { letter-spacing: 0.05em; font-size: 13px; }
  .big > .gz { font-size: 30px; padding: 6px 0; }
  .god { font-size: 13px; }
  .hidden small { font-size: 11px; }
  .minor { font-size: 12px; }
  .head .spacer { display: none; }
  .dates { width: 100%; }
}
</style>
