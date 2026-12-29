<script setup lang="ts">
import { computed } from 'vue'
import type { Chart, SanmingDayHourModule, SanmingLayerKey, SanmingNayinModule, SanmingNayinRelation, SanmingResult, SanmingSpecialModule } from '@/api'
import { ELEMENT_NAME, elClass, elementOf } from '@/utils/bazi'
import SanmingConclusion from './SanmingConclusion.vue'

const props = defineProps<{ result: SanmingResult; chart?: Chart | null }>()

const DISCLAIMER = '以上为《三命通会》古法文献参考，与子平正格结论可能存在口径差异'

const dayHour = computed(() => props.result.modules.find((m): m is SanmingDayHourModule => m.module === 'day_hour') ?? null)
const nayin = computed(() => props.result.modules.find((m): m is SanmingNayinModule => m.module === 'nayin') ?? null)
const special = computed(() => props.result.modules.find((m): m is SanmingSpecialModule => m.module === 'special_patterns') ?? null)

/** 展示顺序：条件分论 → 分论 → 总论（engine-spec §7.1） */
const LAYER_ORDER: SanmingLayerKey[] = ['combo_cond', 'combo', 'stem_hour']
const LAYER_TITLE: Record<SanmingLayerKey, string> = { combo_cond: '条件分论', combo: '分论', stem_hour: '总论' }
const LAYER_HINT: Record<SanmingLayerKey, string> = {
  combo_cond: '结合年月等条件的细分断语',
  combo: '日柱与时柱组合的断语',
  stem_hour: '日干与时柱的总括断语',
}
const layers = computed(() => {
  const ls = dayHour.value?.layers ?? []
  return LAYER_ORDER.map((k) => {
    const found = ls.find((l) => l.layer === k)
    return { layer: k, title: found?.title || LAYER_TITLE[k], conclusions: found?.conclusions ?? [] }
  })
})
const dayHourEmpty = computed(() => layers.value.every((l) => !l.conclusions.length))

const POS_TEXT: Record<string, string> = { year: '年柱', month: '月柱', day: '日柱', hour: '时柱' }
const RELATION_TEXT: Record<SanmingNayinRelation, string> = {
  SAME: '与年命同类',
  GENERATES_YEAR: '生年命',
  GENERATED_BY_YEAR: '年命所生',
  CONTROLS_YEAR: '克年命',
  CONTROLLED_BY_YEAR: '年命所克',
}
const elementName = (e: string) => ELEMENT_NAME[elementOf(e) ?? 'earth'] ?? e
const relationText = (r: SanmingNayinRelation | null | undefined) => (r ? RELATION_TEXT[r] ?? r : '')

const nayinPillars = computed(() => {
  const order = ['year', 'month', 'day', 'hour']
  return [...(nayin.value?.pillars ?? [])].sort((a, b) => order.indexOf(a.position) - order.indexOf(b.position))
})
const hourMissing = computed(() => (props.chart ? !props.chart.pillars.hour : !!dayHour.value && dayHour.value.available === false))

const specialList = computed(() => (special.value?.conclusions ?? []).slice(0, 3))

const anchors = computed(() => [
  dayHour.value ? { id: 'sanming-day-hour', label: '六十甲子日时断' } : null,
  nayin.value ? { id: 'sanming-nayin', label: '纳音五行' } : null,
  special.value ? { id: 'sanming-special', label: '特殊外格' } : null,
].filter((x): x is { id: string; label: string } => !!x))

function jump(id: string) {
  document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

const notices = computed(() => (props.result.notices ?? []).filter((n) => n && n.trim()))
</script>

<template>
  <article class="sanming" aria-label="三命通会古法文献参考">
    <section class="card head">
      <div class="title-row">
        <span class="seal gold">三命</span>
        <h2 class="serif">《三命通会》古法参考</h2>
        <span class="seal">独立板块</span>
      </div>
      <p class="lead">明·万民英所辑《三命通会》，此处对照六十甲子日时断、纳音五行与特殊外格三类古法条文，古文断语、白话解读与原文出处并呈。</p>
      <nav v-if="anchors.length > 1" class="anchors" aria-label="板块内导航">
        <button v-for="a in anchors" :key="a.id" type="button" @click="jump(a.id)">{{ a.label }}</button>
      </nav>
      <p v-for="n in notices" :key="n" class="notice">{{ n }}</p>
    </section>

    <!-- 一、六十甲子日时断 -->
    <section v-if="dayHour" id="sanming-day-hour" class="block">
      <header class="block-head">
        <span class="idx serif">壹</span>
        <h3 class="serif">{{ dayHour.title || '六十甲子日时断' }}</h3>
        <span v-if="dayHour.available !== false && dayHour.key" class="key serif">日时 <b>{{ dayHour.key }}</b></span>
      </header>
      <div v-if="dayHour.available === false" class="card empty-hour">
        <span class="seal">时辰</span>
        <div>
          <b class="serif">需要出生时辰</b>
          <p>六十甲子日时断以日柱与时柱组合取断。当前命盘未提供出生时辰，请返回排盘补充出生时辰后再查阅此部分。</p>
        </div>
      </div>
      <template v-else>
        <div v-for="l in layers" :key="l.layer" class="layer">
          <h4 class="layer-title"><span class="serif">{{ l.title }}</span><small>{{ LAYER_HINT[l.layer] }}</small><em v-if="l.conclusions.length">{{ l.conclusions.length }} 条</em></h4>
          <SanmingConclusion v-for="c in l.conclusions" :key="c.ruleId" :conclusion="c" />
          <p v-if="!l.conclusions.length" class="muted small none">此层暂无匹配条文。</p>
        </div>
        <p v-if="dayHourEmpty" class="muted small none">本日时组合暂无可对照的条文。</p>
      </template>
    </section>

    <!-- 二、纳音五行 -->
    <section v-if="nayin" id="sanming-nayin" class="block">
      <header class="block-head">
        <span class="idx serif">贰</span>
        <h3 class="serif">{{ nayin.title || '纳音五行' }}</h3>
      </header>
      <div class="card nayin-card">
        <div class="pillars" :class="{ three: nayinPillars.length === 3 }">
          <div v-for="p in nayinPillars" :key="p.position" class="pillar" :class="{ year: p.position === 'year' }">
            <span class="pos">{{ POS_TEXT[p.position] ?? p.position }}<small v-if="p.position === 'year'"> · 年命</small></span>
            <span class="gz serif"><b :class="elClass(p.ganZhi[0])">{{ p.ganZhi[0] }}</b><b :class="elClass(p.ganZhi[1])">{{ p.ganZhi[1] }}</b></span>
            <span class="ny serif">{{ p.nayin }}</span>
            <span class="el" :class="elClass(p.element)"><i aria-hidden="true" />{{ elementName(p.element) }}</span>
            <span v-if="p.position !== 'year' && p.relation" class="rel" :class="'rel-' + p.relation">{{ relationText(p.relation) }}</span>
            <span v-else-if="p.position === 'year'" class="rel base">生克参照</span>
          </div>
          <div v-if="nayinPillars.length === 3 && hourMissing" class="pillar missing">
            <span class="pos">时柱</span>
            <span class="muted small">时辰不详</span>
          </div>
        </div>
        <p class="muted small tip">生克标签表示该柱纳音五行相对年命纳音的关系。</p>
      </div>
      <SanmingConclusion v-for="c in nayin.conclusions" :key="c.ruleId" :conclusion="c" />
      <p v-if="!nayin.conclusions.length" class="card muted small none">暂无匹配的纳音条文。</p>
    </section>

    <!-- 三、特殊外格 -->
    <section v-if="special" id="sanming-special" class="block">
      <header class="block-head">
        <span class="idx serif">叁</span>
        <h3 class="serif">{{ special.title || '特殊外格' }}</h3>
      </header>
      <div v-if="specialList.length" class="sp-grid" :class="'n' + specialList.length">
        <SanmingConclusion v-for="c in specialList" :key="c.ruleId" :conclusion="c" badge="外格" />
      </div>
      <div v-else-if="hourMissing" class="card empty-hour">
        <span class="seal">时辰</span>
        <div>
          <b class="serif">需要出生时辰</b>
          <p>特殊外格多依四柱全局判定，当前命盘未提供出生时辰，暂无法完整对照。</p>
        </div>
      </div>
      <div v-else class="card sp-none">
        <span class="seal gold">正格</span>
        <p class="serif">未入特殊外格，归正格论</p>
      </div>
    </section>

    <footer class="foot">
      <p>{{ DISCLAIMER }}<template v-if="result.ruleSetVersion"> · 规则库 {{ result.ruleSetVersion }}</template></p>
    </footer>
  </article>
</template>

<style scoped>
.sanming { display: flex; flex-direction: column; gap: 20px; min-width: 0; }
.head { display: flex; flex-direction: column; gap: 10px; border-top: 3px solid var(--gold); }
.title-row { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.title-row h2 { font-size: 22px; }
.lead { margin: 0; color: var(--muted); font-size: 14px; line-height: 1.8; }
.anchors { display: flex; flex-wrap: wrap; gap: 8px; }
.anchors button { min-height: 34px; padding: 0 14px; border: 1px solid #dcc9a4; border-radius: 999px; background: #fbf6ea; font-family: var(--serif); font-size: 14px; color: #6f5226; }
.anchors button:hover { border-color: var(--gold); }
.block { display: flex; flex-direction: column; gap: 12px; scroll-margin-top: 80px; min-width: 0; }
.block-head { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; }
.block-head h3 { font-size: 19px; color: #5b4a35; }
.block-head::after { content: ""; flex: 1; min-width: 20px; height: 1px; background: var(--line); order: 9; }
.idx { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 50%; border: 1px solid var(--gold); color: #8f6a33; font-size: 13px; }
.key { padding: 2px 10px; border-radius: 4px; background: var(--ink-2); color: var(--gold-l); font-size: 14px; letter-spacing: 0.08em; }
.key b { font-weight: 600; }
.layer { display: flex; flex-direction: column; gap: 10px; }
.layer-title { display: flex; align-items: baseline; flex-wrap: wrap; gap: 8px; margin: 4px 0 0; font-size: 16px; color: #6f5226; }
.layer-title small { font-weight: 400; font-size: 12px; color: var(--muted); }
.layer-title em { font-style: normal; font-size: 12px; color: #8a7352; margin-left: auto; }
.none { margin: 0; padding: 8px 12px; }
.empty-hour { display: flex; gap: 12px; align-items: flex-start; background: #fbf6ea; }
.empty-hour b { font-size: 16px; color: #5b4a35; }
.empty-hour p { margin: 4px 0 0; font-size: 14px; line-height: 1.8; color: var(--muted); }
.nayin-card { display: flex; flex-direction: column; gap: 10px; }
.pillars { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.pillars.three { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.pillar { min-width: 0; display: flex; flex-direction: column; align-items: center; gap: 5px; padding: 12px 6px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; text-align: center; }
.pillar.year { border-color: #dcc9a4; background: linear-gradient(180deg, #fbf6ea, #f7f1e4); }
.pillar.missing { justify-content: center; border-style: dashed; }
.pos { font-size: 12px; color: var(--muted); }
.pos small { font-size: 11px; color: #8f6a33; }
.gz { font-size: 26px; line-height: 1.2; letter-spacing: 0.06em; }
.ny { font-size: 16px; color: #5b3f1f; letter-spacing: 0.08em; }
.el { display: inline-flex; align-items: center; gap: 5px; font-size: 12px; padding: 0 8px; border-radius: 999px; border: 1px solid currentColor; }
.el i { width: 8px; height: 8px; border-radius: 50%; background: currentColor; }
.rel { font-size: 12px; padding: 1px 8px; border-radius: 999px; background: #f1ece2; color: #5b4a35; }
.rel.base { background: transparent; color: #a08a68; }
.rel-GENERATES_YEAR, .rel-SAME { background: var(--jade-bg); color: var(--jade); }
.rel-CONTROLS_YEAR, .rel-CONTROLLED_BY_YEAR { background: var(--gold-bg); color: #8a6528; }
.tip { margin: 0; }
.sp-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; align-items: start; }
.sp-none { display: flex; align-items: center; gap: 12px; }
.sp-none p { margin: 0; font-size: 17px; letter-spacing: 0.06em; color: #5b4a35; }
.foot { text-align: center; padding-top: 4px; border-top: 1px dashed var(--line); }
.foot p { margin: 10px 0 0; font-size: 13px; color: var(--muted); line-height: 1.7; }
@media (max-width: 860px) {
  .sanming { gap: 16px; }
  .pillars { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .anchors button { min-height: 40px; }
  .gz { font-size: 24px; }
  .sp-grid { grid-template-columns: minmax(0, 1fr); }
}
</style>
