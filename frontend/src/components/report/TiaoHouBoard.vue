<script setup lang="ts">
import { computed } from 'vue'
import type { TiaoHouEffect, TiaoHouGrade, TiaoHouLuck, TiaoHouRole, TiaoHouStatus, TiaoHouStem, TiaoHouInfo } from '@/api'
import { elClass } from '@/utils/bazi'

const props = defineProps<{ info: TiaoHouInfo }>()

const ROLE_TEXT: Record<TiaoHouRole, string> = { PRIMARY: '首选调候', SECONDARY: '辅助用神', TABOO: '忌神天干' }
const STATUS_TEXT: Record<TiaoHouStatus, string> = { REVEALED: '透干', HIDDEN: '藏支', ABSENT: '缺失' }
const GRADE_TEXT: Record<TiaoHouGrade, string> = { 吉: '调候得宜', 平: '调候尚可', 慎: '调候有偏', 凶: '调候欠佳' }
const POS_TEXT: Record<string, string> = { year: '年柱', month: '月柱', day: '日柱', hour: '时柱' }
const HALF_TEXT = { EARLY: '月令前半', LATE: '月令后半' } as const
const EFFECT_TEXT: Record<TiaoHouEffect['type'], string> = { SUPPLEMENT: '补足', BREAK: '破局', ASSIST: '辅助', DISTURB: '干扰' }

const groups = computed(() => (['PRIMARY', 'SECONDARY', 'TABOO'] as TiaoHouRole[]).map((role) => ({
  role,
  title: ROLE_TEXT[role],
  items: [...props.info.stems].filter((s) => s.role === role).sort((a, b) => a.order - b.order),
})))

const half = computed(() => (props.info.monthHalf ? HALF_TEXT[props.info.monthHalf] : ''))

function gradeClass(g: TiaoHouGrade | string | null | undefined) {
  if (g === '吉') return 'g-ji'
  if (g === '平') return 'g-ping'
  if (g === '慎') return 'g-shen'
  if (g === '凶') return 'g-xiong'
  return ''
}

function posText(s: TiaoHouStem) {
  if (!s.positions?.length) return ''
  return s.positions.map((p) => POS_TEXT[p] ?? p).join('、')
}

function rangeOf(a?: number | null, b?: number | null, suffix = '') {
  if (a != null && b != null) return `${a}–${b}${suffix}`
  if (a != null) return `${a}${suffix}起`
  if (b != null) return `至${b}${suffix}`
  return ''
}
function luckRange(item: TiaoHouLuck) {
  const years = rangeOf(item.startYear, item.endYear)
  const ages = rangeOf(item.startAge, item.endAge, '岁')
  return years || ages
}
function luckSub(item: TiaoHouLuck) {
  const years = rangeOf(item.startYear, item.endYear)
  const ages = rangeOf(item.startAge, item.endAge, '岁')
  return years ? ages : ''
}

function effectSentence(effect: TiaoHouEffect, scope: '运' | '年') {
  const stem = effect.stem ? `${effect.stem}` : ''
  const who = `此${scope}${stem}`
  if (effect.type === 'SUPPLEMENT') return `${who}可补足原局所缺的调候用神`
  if (effect.type === 'BREAK') return `${who}可能牵制原局调候，有破局之虞`
  if (effect.type === 'ASSIST') return `${who}可为调候辅助`
  if (effect.type === 'DISTURB') return `${who}对调候略有干扰`
  return `${who}${EFFECT_TEXT[effect.type] ?? effect.type}`
}

const decades = computed(() => props.info.decades ?? [])
const yearLuck = computed(() => props.info.year ?? null)

</script>

<template>
  <section class="card board" aria-label="穷通调候盘面">
    <header class="head">
      <div class="title-row">
        <span class="seal jade">穷通</span>
        <h3 class="serif">调候盘面</h3>
        <span class="seal gold">独立体系</span>
      </div>
      <p class="lead">以日干与月令直接取调候用神，独立于子平格局与扶抑，二者互补，不互相覆盖。</p>
    </header>

    <div class="hero">
      <div class="pair">
        <div class="cell">
          <span class="k">日干</span>
          <b class="serif glyph" :class="elClass(info.dayStem)">{{ info.dayStem }}</b>
        </div>
        <span class="times" aria-hidden="true">×</span>
        <div class="cell">
          <span class="k">月令</span>
          <b class="serif glyph" :class="elClass(info.monthBranch)">{{ info.monthBranch }}</b>
          <small>{{ info.monthName }}</small>
        </div>
      </div>
      <div class="climate">
        <span class="k">月令气候</span>
        <p>{{ info.climate }}</p>
        <span v-if="half" class="tag">{{ half }}</span>
      </div>
      <div class="score" :class="gradeClass(info.grade)">
        <span class="k">调候评分</span>
        <b class="serif">{{ info.score }}</b>
        <span class="grade">{{ info.grade }} · {{ GRADE_TEXT[info.grade] ?? info.grade }}</span>
      </div>
    </div>

    <div v-if="info.corePrinciple" class="principle">
      <p v-if="info.corePrinciple.classical" class="classical serif">{{ info.corePrinciple.classical }}</p>
      <div v-if="info.corePrinciple.plain" class="plain">
        <span class="plain-label">白话解读</span>
        <p>{{ info.corePrinciple.plain }}</p>
      </div>
    </div>

    <div class="roles">
      <div v-for="g in groups" :key="g.role" class="role" :class="'role-' + g.role">
        <h4>{{ g.title }}</h4>
        <p v-if="!g.items.length" class="muted small">本组未列天干</p>
        <ul v-else>
          <li v-for="s in g.items" :key="g.role + s.stem + s.order">
            <span class="ord">{{ s.order }}</span>
            <b class="serif stem" :class="elClass(s.stem)">{{ s.stem }}</b>
            <span class="badge" :class="'st-' + s.status">{{ STATUS_TEXT[s.status] ?? s.status }}</span>
            <span v-if="s.rooted" class="badge root">通根</span>
            <span v-if="posText(s)" class="pos">{{ posText(s) }}</span>
          </li>
        </ul>
      </div>
    </div>

    <div v-if="decades.length" class="luck">
      <h4 class="serif">大运调候配合</h4>
      <div class="dlist" role="list">
        <div v-for="d in decades" :key="d.index ?? d.ganZhi" class="ditem" role="listitem">
          <span class="dstep">第{{ d.index ?? '' }}步</span>
          <span class="serif gz"><b :class="elClass(d.ganZhi[0])">{{ d.ganZhi[0] }}</b><b :class="elClass(d.ganZhi[1])">{{ d.ganZhi[1] }}</b></span>
          <span v-if="luckRange(d)" class="dmain">{{ luckRange(d) }}</span>
          <span v-if="luckSub(d)" class="dsub">{{ luckSub(d) }}</span>
          <span class="badge" :class="gradeClass(d.grade)">{{ d.grade }} · {{ GRADE_TEXT[d.grade] ?? d.grade }}</span>
          <span class="dscore">{{ d.score }}</span>
          <ul v-if="d.effects?.length" class="fx">
            <li v-for="(e, i) in d.effects" :key="i" :class="'fx-' + e.type">
              {{ effectSentence(e, '运') }}
            </li>
          </ul>
        </div>
      </div>
    </div>

    <div v-if="yearLuck" class="yearluck">
      <h4 class="serif">流年调候配合</h4>
      <div class="ycard">
        <span v-if="yearLuck.year != null" class="serif"><b>{{ yearLuck.year }}</b> 年</span>
        <span class="serif gz"><b :class="elClass(yearLuck.ganZhi[0])">{{ yearLuck.ganZhi[0] }}</b><b :class="elClass(yearLuck.ganZhi[1])">{{ yearLuck.ganZhi[1] }}</b></span>
        <span class="badge" :class="gradeClass(yearLuck.grade)">{{ yearLuck.grade }} · {{ GRADE_TEXT[yearLuck.grade] ?? yearLuck.grade }}</span>
        <span class="dscore">评分 {{ yearLuck.score }}</span>
      </div>
      <ul v-if="yearLuck.effects?.length" class="fx">
        <li v-for="(e, i) in yearLuck.effects" :key="i" :class="'fx-' + e.type">
          {{ effectSentence(e, '年') }}
        </li>
      </ul>
      <p v-else class="muted small">此年未见明显的调候补足或破局效应。</p>
    </div>
  </section>
</template>

<style scoped>
.board { display: flex; flex-direction: column; gap: 16px; border-top: 3px solid var(--jade); overflow: hidden; }
.head { display: flex; flex-direction: column; gap: 6px; }
.title-row { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.title-row h3 { font-size: 20px; }
.lead { margin: 0; color: var(--muted); font-size: 13px; line-height: 1.7; }
.hero { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(0, 1.4fr) minmax(120px, 0.7fr); gap: 12px; }
.pair, .climate, .score { min-width: 0; padding: 12px; border: 1px solid #e2d3b4; border-radius: 8px; background: linear-gradient(180deg, #fbf6ea, #f7f1e4); }
.pair { display: flex; align-items: center; justify-content: center; gap: 10px; }
.cell { display: flex; flex-direction: column; align-items: center; gap: 2px; }
.k { font-size: 12px; color: #8a7352; letter-spacing: 0.08em; }
.glyph { font-size: 32px; line-height: 1.1; }
.cell small { color: var(--muted); font-size: 12px; }
.times { font-family: var(--serif); color: var(--gold); font-size: 20px; }
.climate { display: flex; flex-direction: column; gap: 4px; }
.climate p { margin: 0; line-height: 1.7; }
.score { display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; gap: 2px; }
.score b { font-size: 32px; line-height: 1; }
.grade { font-size: 13px; }
.principle { display: flex; flex-direction: column; gap: 8px; }
.classical { margin: 0; font-size: 16px; line-height: 1.9; letter-spacing: 0.03em; }
.plain { padding: 10px 14px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 6px 6px 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain p { margin: 0; font-size: 15px; line-height: 1.85; }
.roles { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.role { min-width: 0; padding: 10px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; }
.role h4 { margin: 0 0 8px; font-size: 14px; color: #5b4a35; }
.role ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.role li { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; min-width: 0; }
.ord { width: 18px; height: 18px; display: grid; place-items: center; border-radius: 50%; border: 1px solid var(--gold); color: #8f6a33; font-size: 11px; }
.stem { font-size: 22px; line-height: 1; }
.badge { display: inline-flex; align-items: center; padding: 1px 7px; border-radius: 999px; font-size: 12px; border: 1px solid transparent; }
.st-REVEALED { color: #fbf1e3; background: var(--cinnabar); }
.st-HIDDEN { color: #6f5226; background: var(--gold-bg); border-color: #e0c99a; }
.st-ABSENT { color: #6d675e; background: #efeae2; border-color: #ddd4c6; }
.root { color: var(--jade); background: var(--jade-bg); border-color: #c9dcd5; }
.pos { font-size: 12px; color: var(--muted); }
.role-TABOO .stem { opacity: 0.92; }
.compare { display: flex; gap: 8px; align-items: flex-start; padding: 10px 12px; border-radius: 8px; background: #f7f3ea; border: 1px dashed #d8c7a6; }
.compare p { margin: 0; font-size: 13px; line-height: 1.7; }
.luck h4, .yearluck h4 { margin: 0 0 8px; font-size: 16px; color: #5b4a35; }
.dlist { display: grid; grid-template-columns: repeat(auto-fill, minmax(148px, 1fr)); gap: 8px; }
.ditem { min-width: 0; display: flex; flex-direction: column; align-items: center; gap: 3px; padding: 8px 6px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; text-align: center; }
.dstep, .dsub { font-size: 11px; color: var(--muted); }
.dmain { font-size: 12px; color: #4a433a; }
.gz { font-size: 20px; letter-spacing: 0.04em; }
.dscore { font-size: 12px; color: #8a7352; }
.fx { list-style: none; margin: 6px 0 0; padding: 0; width: 100%; display: flex; flex-direction: column; gap: 4px; text-align: left; }
.fx li { font-size: 12px; line-height: 1.55; padding: 4px 6px; border-radius: 4px; background: #f7f3ea; overflow-wrap: anywhere; }
.fx b { margin-right: 4px; }
.fx-SUPPLEMENT { color: var(--jade); background: var(--jade-bg); }
.fx-ASSIST { color: #4f6b4a; background: #ebf0e4; }
.fx-BREAK { color: var(--cinnabar-d, var(--cinnabar)); background: var(--cinnabar-bg); }
.fx-DISTURB { color: #8a6528; background: var(--gold-bg); }
.ycard { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 12px; }
.g-ji { color: var(--jade); }
.g-ping { color: #4f6b4a; }
.g-shen { color: #8a6528; }
.g-xiong { color: var(--cinnabar); }
.badge.g-ji { background: var(--jade-bg); }
.badge.g-ping { background: #ebf0e4; }
.badge.g-shen { background: var(--gold-bg); }
.badge.g-xiong { background: var(--cinnabar-bg); }
.score.g-ji b, .score.g-ping b { color: var(--jade); }
.score.g-shen b { color: #8a6528; }
.score.g-xiong b { color: var(--cinnabar); }
@media (max-width: 860px) {
  .hero { grid-template-columns: minmax(0, 1fr); }
  .roles { grid-template-columns: minmax(0, 1fr); }
  .dlist { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .glyph { font-size: 28px; }
}
</style>
