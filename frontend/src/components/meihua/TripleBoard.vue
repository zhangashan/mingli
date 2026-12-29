<script setup lang="ts">
import { computed } from 'vue'
import type { MeihuaChart, MeihuaHexagram, MeihuaLunarInfo, MeihuaResult, MeihuaTrigramInfo } from '@/api'
import HexagramLines from './HexagramLines.vue'
import { ELEMENT_CLASS, ELEMENT_NAME, LINE_NAMES, RELATION_NAME, RELATION_TONE, STRENGTH_NAME, asTrigram, hexLines } from './meihua'

const props = defineProps<{ result: MeihuaResult; trigrams: MeihuaTrigramInfo[] }>()
const chart = computed<MeihuaChart>(() => props.result.chart)

interface Side { name: string; element: string; role: '体' | '用' | null; sub: string }
interface Panel { key: 'ben' | 'hu' | 'bian'; stage: string; caption: string; gua: MeihuaHexagram; lines: number[]; moving: number | null; upper: Side; lower: Side; foot: string }

function side(gua: MeihuaHexagram, pos: 'upper' | 'lower', role: '体' | '用' | null, sub: string): Side {
  const t = asTrigram(pos === 'upper' ? gua.upperTrigram : gua.lowerTrigram, props.trigrams)
  return { name: t.name, element: String(t.elementName ?? ELEMENT_NAME[String(t.element)] ?? ''), role, sub }
}

const panels = computed<Panel[]>(() => {
  const c = chart.value
  const mv = Number(c.movingLine)
  const tiUpper = String(c.tiPosition).toUpperCase() !== 'LOWER'
  const huTiUpper = tiUpper
  const relName = (r?: { code?: string; name?: string } | null) => (r ? RELATION_NAME[r.code ?? ''] ?? r.name ?? RELATION_NAME[r.name ?? ''] ?? '' : '')
  const ben: Panel = {
    key: 'ben', stage: '本卦', caption: '事之始', gua: c.benGua, lines: hexLines(c.benGua, props.trigrams), moving: mv,
    upper: side(c.benGua, 'upper', tiUpper ? '体' : '用', '上卦'),
    lower: side(c.benGua, 'lower', tiUpper ? '用' : '体', '下卦'),
    foot: LINE_NAMES[mv - 1] ? LINE_NAMES[mv - 1] + '动' : '',
  }
  const hu: Panel = {
    key: 'hu', stage: '互卦', caption: '事之中', gua: c.huGua, lines: hexLines(c.huGua, props.trigrams), moving: null,
    upper: side(c.huGua, 'upper', null, huTiUpper ? '体互' : '用互'),
    lower: side(c.huGua, 'lower', null, huTiUpper ? '用互' : '体互'),
    foot: [c.huTiRelation ? '体互' + relName(c.huTiRelation) : '', c.huYongRelation ? '用互' + relName(c.huYongRelation) : ''].filter(Boolean).join(' · ') || (c.huFromBian ? '纯乾坤无互，互其变卦' : ''),
  }
  const bianUpperChanged = mv > 3
  const bian: Panel = {
    key: 'bian', stage: '变卦', caption: '事之终', gua: c.bianGua, lines: hexLines(c.bianGua, props.trigrams), moving: null,
    upper: side(c.bianGua, 'upper', bianUpperChanged ? '用' : '体', bianUpperChanged ? '变出' : '不变'),
    lower: side(c.bianGua, 'lower', bianUpperChanged ? '体' : '用', bianUpperChanged ? '不变' : '变出'),
    foot: c.bianRelation ? '变出之卦与体：' + relName(c.bianRelation) : '',
  }
  return [ben, hu, bian]
})

const relation = computed(() => {
  const r = chart.value.tiYongRelation
  if (!r) return { name: '', tone: 'gold' }
  if (typeof r === 'string') return { name: RELATION_NAME[r] ?? r, tone: RELATION_TONE[r] ?? 'gold' }
  return { name: RELATION_NAME[r.code] ?? r.name ?? '', tone: RELATION_TONE[r.code] ?? 'gold' }
})
const ti = computed(() => asTrigram(chart.value.tiTrigram, props.trigrams))
const yong = computed(() => asTrigram(chart.value.yongTrigram, props.trigrams))
const season = computed(() => chart.value.monthSeason)
const elName = (e: unknown) => ELEMENT_NAME[String(e ?? '')] ?? String(e ?? '')
const strName = (s: unknown) => STRENGTH_NAME[String(s ?? '')] ?? String(s ?? '')

const lunar = computed<MeihuaLunarInfo | null>(() => {
  const l = props.result.lunarInfo
  if (!l) return null
  return typeof l === 'string' ? { lunarText: l } : l
})
const castText = computed(() => {
  const t = props.result.castTime ?? lunar.value?.solarDateTime ?? ''
  return t.replace('T', ' ').slice(0, 16)
})
const ganzhi = computed(() => {
  const l = lunar.value
  if (!l) return ''
  return [l.yearGanZhi && l.yearGanZhi + '年', l.monthGanZhi && l.monthGanZhi + '月', l.dayGanZhi && l.dayGanZhi + '日', l.hourGanZhi && l.hourGanZhi + '时'].filter(Boolean).join(' ')
})
</script>

<template>
  <section class="card board" aria-labelledby="mh-board-title">
    <header class="board-head">
      <h2 id="mh-board-title" class="card-title">三卦盘面</h2>
      <div class="when">
        <span v-if="castText" class="muted small">起卦 {{ castText }}</span>
        <span v-if="lunar?.lunarText" class="serif lunar">{{ lunar.lunarText }}{{ lunar.hourName ? ' ' + lunar.hourName : '' }}</span>
        <span v-if="ganzhi" class="muted small">{{ ganzhi }}</span>
      </div>
    </header>

    <div class="summary-strip">
      <div class="rel" :class="'t-' + relation.tone">
        <span class="rel-label">体用生克</span>
        <b class="serif">{{ relation.name || '—' }}</b>
      </div>
      <div class="pill ti"><span class="badge ti">体</span><b class="serif">{{ ti.name }}</b><span :class="ELEMENT_CLASS[String(ti.element)]">{{ elName(ti.elementName ?? ti.element) }}</span><span class="muted small">{{ String(chart.tiPosition).toUpperCase() === 'LOWER' ? '下卦' : '上卦' }}</span></div>
      <div class="pill yong"><span class="badge yong">用</span><b class="serif">{{ yong.name }}</b><span :class="ELEMENT_CLASS[String(yong.element)]">{{ elName(yong.elementName ?? yong.element) }}</span><span class="muted small">{{ String(chart.yongPosition).toUpperCase() === 'UPPER' ? '上卦' : '下卦' }}</span></div>
      <div v-if="season" class="pill season">
        <span class="muted small">月令</span><b class="serif">{{ season.name || season.monthBranch }}</b>
        <span class="st" :class="'s-' + season.tiStrength">体{{ season.tiStrengthName || strName(season.tiStrength) }}</span>
        <span class="st" :class="'s-' + season.yongStrength">用{{ season.yongStrengthName || strName(season.yongStrength) }}</span>
      </div>
    </div>

    <div class="triple">
      <template v-for="(p, i) in panels" :key="p.key">
        <article class="gua" :class="p.key">
          <header class="gua-head">
            <span class="stage serif">{{ p.stage }}</span>
            <span class="muted small">{{ p.caption }}</span>
          </header>
          <h3 class="gua-name serif">{{ p.gua?.fullName || p.gua?.name }}</h3>
          <p class="gua-sub muted small">{{ p.gua?.name }}<template v-if="p.gua?.kingWenNumber"> · 周易第{{ p.gua.kingWenNumber }}卦</template></p>

          <div class="draw">
            <div class="sides" aria-hidden="true">
              <div class="side" :class="{ 'is-ti': p.upper.role === '体', 'is-yong': p.upper.role === '用' }">
                <span class="tri serif">{{ p.upper.name }}</span>
                <span v-if="p.upper.role" class="badge" :class="p.upper.role === '体' ? 'ti' : 'yong'">{{ p.upper.role }}卦</span>
                <span v-else class="sub small">{{ p.upper.sub }}</span>
              </div>
              <div class="side" :class="{ 'is-ti': p.lower.role === '体', 'is-yong': p.lower.role === '用' }">
                <span class="tri serif">{{ p.lower.name }}</span>
                <span v-if="p.lower.role" class="badge" :class="p.lower.role === '体' ? 'ti' : 'yong'">{{ p.lower.role }}卦</span>
                <span v-else class="sub small">{{ p.lower.sub }}</span>
              </div>
            </div>
            <HexagramLines :lines="p.lines" :moving-line="p.moving" />
          </div>

          <p v-if="p.foot" class="foot small serif">{{ p.foot }}</p>
          <p v-if="p.gua?.guaci" class="guaci serif"><span>卦辞</span>{{ p.gua.guaci }}</p>
          <p v-if="p.gua?.summary" class="gsum small">{{ p.gua.summary }}</p>
        </article>
        <div v-if="i < panels.length - 1" class="arrow" aria-hidden="true"><span>→</span></div>
      </template>
    </div>
    <p v-if="chart.huFromBian" class="notice small">本卦为纯乾或纯坤，原典「乾坤无互，互其变卦」，互卦取自变卦。</p>
    <ul v-if="chart.notes?.length" class="notes small muted"><li v-for="n in chart.notes" :key="n">{{ n }}</li></ul>
  </section>
</template>

<style scoped>
.board { display: flex; flex-direction: column; gap: 16px; }
.board-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.board-head .card-title { margin-bottom: 0; }
.when { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.lunar { color: #5b4a35; }

.summary-strip { display: flex; flex-wrap: wrap; gap: 10px; align-items: stretch; }
.rel { display: flex; flex-direction: column; justify-content: center; padding: 6px 18px; border-radius: var(--r-s); border: 1.5px solid currentColor; min-width: 120px; }
.rel-label { font-size: 11px; letter-spacing: 0.12em; opacity: 0.8; }
.rel b { font-size: 22px; letter-spacing: 0.14em; line-height: 1.3; }
.t-jade { color: var(--jade); background: var(--jade-bg); }
.t-gold { color: #8f6a33; background: var(--gold-bg); }
.t-cinnabar { color: var(--cinnabar); background: var(--cinnabar-bg); }
.pill { display: flex; align-items: center; gap: 6px; padding: 6px 12px; border-radius: var(--r-s); background: var(--paper); border: 1px solid var(--line); }
.pill b { font-size: 18px; }
.badge { display: inline-flex; align-items: center; justify-content: center; min-width: 22px; padding: 0 5px; height: 22px; border-radius: 3px; font-family: var(--serif); font-size: 12px; letter-spacing: 0.05em; white-space: nowrap; }
.badge.ti { background: var(--ink-2); color: var(--gold-l); }
.badge.yong { background: var(--cinnabar); color: #fbf1e3; }
.st { font-size: 12px; padding: 0 6px; border-radius: 3px; border: 1px solid var(--line-2); }
.s-WANG, .s-旺 { color: var(--jade); border-color: #bcd4cc; background: var(--jade-bg); }
.s-SHUAI, .s-衰 { color: var(--cinnabar); border-color: #e4c3bc; background: var(--cinnabar-bg); }
.s-PING, .s-平 { color: #8f6a33; background: var(--gold-bg); }

.triple { display: grid; grid-template-columns: minmax(0, 1fr) 28px minmax(0, 1fr) 28px minmax(0, 1fr); gap: 8px; align-items: stretch; }
.arrow { display: grid; place-items: center; color: var(--gold); font-size: 22px; font-family: var(--serif); }
.gua { position: relative; display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 16px 14px 14px; text-align: center;
  background: linear-gradient(180deg, #fdf9ef, #f7f0df); border: 1px solid #e2d3b4; border-radius: 4px 8px 8px 4px; min-width: 0; }
.gua::before { content: ""; position: absolute; left: 0; top: 0; bottom: 0; width: 6px; border-right: 1px solid #dccba8; background: repeating-linear-gradient(180deg, transparent 0 18px, #b89a68 18px 19px); }
.gua.ben { border-top: 3px solid var(--cinnabar); }
.gua.hu { border-top: 3px solid var(--gold); }
.gua.bian { border-top: 3px solid var(--jade); }
.gua-head { display: flex; align-items: baseline; gap: 8px; }
.stage { font-size: 15px; letter-spacing: 0.2em; color: #6f5226; }
.gua-name { font-size: 24px; letter-spacing: 0.12em; margin-top: 2px; }
.gua-sub { margin-bottom: 6px; }
.draw { display: flex; align-items: stretch; justify-content: center; gap: 6px; width: 100%; }
.sides { display: flex; flex-direction: column; width: 58px; flex: none; }
.side { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 3px; border-right: 1px dashed #dccba8; padding-right: 6px; }
.tri { font-size: 18px; line-height: 1.2; }
.sub { color: #8a7352; }
.draw :deep(.hex) { justify-content: center; padding: 2px 0; }
.foot { margin-top: 8px; color: #6f5226; letter-spacing: 0.06em; }
.guaci { margin-top: 6px; font-size: 15px; line-height: 1.8; color: #3a2e22; overflow-wrap: anywhere; }
.guaci span { display: inline-block; margin-right: 6px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 4px; font-family: var(--sans); vertical-align: 1px; }
.gsum { color: var(--muted); line-height: 1.7; }
.notes { margin: 0; padding-left: 18px; line-height: 1.7; }

@media (max-width: 900px) {
  .triple { grid-template-columns: minmax(0, 1fr); gap: 6px; }
  .arrow { height: 22px; }
  .arrow span { transform: rotate(90deg); }
  .gua { padding: 14px 12px 12px 18px; }
}
@media (max-width: 520px) {
  .rel { flex: 1 1 100%; flex-direction: row; align-items: baseline; gap: 10px; }
  .pill { flex: 1 1 calc(50% - 5px); flex-wrap: wrap; }
  .pill.season { flex-basis: 100%; }
}
</style>
