<script setup lang="ts">
import { computed } from 'vue'
import type { Chart } from '@/api'
import { CHART_RELATION_TEXT, STRENGTH_TEXT, elClass } from '@/utils/bazi'

const props = defineProps<{ chart: Chart }>()
const f = computed(() => props.chart.features)
const mc = computed(() => props.chart.monthCommand)
const pattern = computed(() => (f.value.pattern ? (f.value.pattern.endsWith('格') ? f.value.pattern : f.value.pattern + '格') : null))
const POS: Record<string, string> = { year: '年', month: '月', day: '日', hour: '时' }
const posText = (p: string) => {
  const k = Object.keys(POS).find((x) => p.startsWith(x))
  return k ? POS[k] + (p.endsWith('Gan') ? '干' : p.endsWith('Zhi') ? '支' : '柱') : p
}
const show = (v: unknown) => (typeof v === 'string' ? v : v && typeof v === 'object' ? String((v as Record<string, unknown>).tenGod ?? (v as Record<string, unknown>).name ?? '') : '')
</script>

<template>
  <section class="card">
    <h2 class="card-title">命局要点<span class="spacer" /><span v-if="pattern" class="seal solid">{{ pattern }}</span></h2>
    <dl class="facts">
      <div><dt>日主强弱</dt><dd>{{ f.dayMasterStrength ? STRENGTH_TEXT[f.dayMasterStrength] ?? f.dayMasterStrength : '待定' }}<small v-if="f.strengthScore != null">（{{ f.strengthScore }}）</small></dd></div>
      <div><dt>格局</dt><dd>{{ pattern ?? '待定' }}</dd></div>
      <div><dt>用神</dt><dd>{{ show(f.usefulGod) || '待定' }}</dd></div>
      <div v-if="mc"><dt>月令</dt><dd><b :class="elClass(mc.monthZhi)">{{ mc.monthZhi }}</b>月<template v-if="mc.rulingStem"> · <b :class="elClass(mc.rulingStem)">{{ mc.rulingStem }}</b>司令</template></dd></div>
      <div v-if="mc?.solarTerm"><dt>节气</dt><dd>{{ mc.solarTerm }}<template v-if="mc.daysAfterTerm != null">后 {{ mc.daysAfterTerm }} 天</template></dd></div>
      <div><dt>喜神</dt><dd class="row tags"><span v-for="(x, i) in f.favorable ?? []" :key="i" class="tag lv-GOOD">{{ show(x) }}</span><span v-if="!f.favorable?.length" class="muted">—</span></dd></div>
      <div><dt>忌神</dt><dd class="row tags"><span v-for="(x, i) in f.unfavorable ?? []" :key="i" class="tag lv-CAUTION">{{ show(x) }}</span><span v-if="!f.unfavorable?.length" class="muted">—</span></dd></div>
    </dl>
    <div v-if="f.relations?.length" class="rels">
      <span class="label">干支关系</span>
      <div class="row">
        <span v-for="(r, i) in f.relations" :key="i" class="rel" :class="{ resolved: r.resolved }">
          <b>{{ CHART_RELATION_TEXT[r.type] ?? r.type }}</b>
          <span v-for="(m, j) in r.members" :key="j" :class="elClass(m)" class="serif">{{ m }}</span>
          <small>{{ r.positions.map(posText).join('·') }}{{ r.resolved ? ' · 已解' : '' }}</small>
        </span>
      </div>
    </div>
  </section>
</template>

<style scoped>
.facts { margin: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 14px 18px; }
dt { font-size: 12px; color: var(--muted); letter-spacing: 0.1em; }
dd { margin: 2px 0 0; font-family: var(--serif); font-size: 16px; font-weight: 600; }
dd small { font-family: var(--sans); font-weight: 400; color: var(--muted); }
.tags { gap: 6px; }
.rels { margin-top: 16px; padding-top: 14px; border-top: 1px dashed var(--line-2); display: flex; flex-direction: column; gap: 8px; }
.rel { display: inline-flex; gap: 4px; align-items: center; padding: 3px 10px; border: 1px solid var(--line); border-radius: 6px; font-size: 13px; }
.rel b { color: var(--cinnabar); margin-right: 2px; }
.rel small { color: var(--muted); margin-left: 4px; }
.rel.resolved { opacity: 0.6; }
@media (max-width: 860px) { .facts { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
