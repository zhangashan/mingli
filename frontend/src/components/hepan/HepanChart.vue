<script setup lang="ts">
import { computed } from 'vue'
import type { PillarKey } from '@/api'
import type { HepanParty } from '@/api/hepan'
import { ELEMENT_NAME, GENDER_TEXT, STRENGTH_TEXT, elClass, elementOf } from '@/utils/bazi'

const props = defineProps<{ party: HepanParty; marked: Set<string> }>()
const COLS: { key: PillarKey; label: string }[] = [
  { key: 'year', label: '年柱' }, { key: 'month', label: '月柱' }, { key: 'day', label: '日柱' }, { key: 'hour', label: '时柱' },
]
const chart = computed(() => props.party.chart)
const cols = computed(() => COLS.map((c) => ({ ...c, p: chart.value.pillars[c.key] })))
const on = (k: PillarKey, part: 'g' | 'z') => props.marked.has(`${props.party.side}:${k}:${part}`)
const dm = computed(() => {
  const e = elementOf(chart.value.dayMaster)
  return chart.value.dayMaster + (e ? ELEMENT_NAME[e] : '')
})
const meta = computed(() => {
  const f = chart.value.features
  return [f?.dayMasterStrength ? STRENGTH_TEXT[f.dayMasterStrength] : '', f?.pattern ? '格局 ' + f.pattern : '', f?.usefulGod ? '用神 ' + f.usefulGod : ''].filter(Boolean)
})
</script>

<template>
  <section class="card hc" :aria-label="party.label + '命盘'">
    <header>
      <span class="seal" :class="party.side === 'A' ? 'solid' : 'jade'">{{ party.label }}</span>
      <b v-if="party.profileName" class="name serif">{{ party.profileName }}</b>
      <span class="muted small">{{ GENDER_TEXT[chart.gender] }}</span>
    </header>
    <p v-if="chart.calendar?.lunarText" class="muted small lunar">{{ chart.calendar.lunarText }}</p>
    <div class="grid">
      <div v-for="c in cols" :key="c.key" class="col" :class="{ day: c.key === 'day' }">
        <span class="cap">{{ c.label }}</span>
        <template v-if="c.p">
          <span class="god">{{ c.p.ganTenGod }}</span>
          <span class="ch serif" :class="[elClass(c.p.gan), { on: on(c.key, 'g') }]">{{ c.p.gan }}</span>
          <span class="ch serif" :class="[elClass(c.p.zhi), { on: on(c.key, 'z') }]">{{ c.p.zhi }}</span>
          <span class="hidden">
            <span v-for="h in c.p.hiddenStems" :key="h.gan"><i :class="elClass(h.gan)">{{ h.gan }}</i><em>{{ h.tenGod }}</em></span>
          </span>
        </template>
        <template v-else>
          <span class="god">不详</span>
          <span class="ch serif muted">?</span>
          <span class="ch serif muted">?</span>
        </template>
      </div>
    </div>
    <p class="foot small">日主 <b :class="elClass(chart.dayMaster)">{{ dm }}</b><span v-for="m in meta" :key="m" class="muted"> · {{ m }}</span></p>
  </section>
</template>

<style scoped>
.hc { min-width: 0; display: flex; flex-direction: column; gap: 8px; }
header { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.name { overflow-wrap: anywhere; min-width: 0; }
.grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 6px; flex: 1; }
.col { display: flex; flex-direction: column; align-items: center; gap: 2px; padding: 8px 2px; border-radius: var(--r-s); background: #f8f3e8; min-width: 0; }
.col.day { background: var(--gold-bg); }
.cap { font-size: 12px; color: var(--muted); }
.god { font-size: 13px; color: var(--text); }
.ch { font-size: 30px; line-height: 1.3; font-weight: 600; width: 1.5em; text-align: center; border-radius: 6px; transition: background 0.2s, box-shadow 0.2s; }
.ch.on { background: #fff; box-shadow: inset 0 0 0 2px var(--cinnabar); }
.hidden { display: flex; flex-direction: column; align-items: center; font-size: 12px; color: var(--muted); line-height: 1.5; }
.hidden i, .hidden em { font-style: normal; }
.hidden em { margin-left: 3px; }
@media (max-width: 860px) {
  .hc { padding: 10px 6px; gap: 6px; }
  header { gap: 4px; padding: 0 2px; }
  .lunar, .foot { padding: 0 2px; font-size: 12px; }
  .grid { gap: 2px; }
  .col { padding: 6px 0; }
  .cap, .god { font-size: 11px; white-space: nowrap; }
  .ch { font-size: 21px; width: 1.4em; }
  .hidden { font-size: 11px; }
  .hidden em { display: none; }
}
</style>
