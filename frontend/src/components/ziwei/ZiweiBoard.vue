<script setup lang="ts">
import { computed } from 'vue'
import type { ZiweiChart, ZiweiPalace, ZiweiStar } from '@/api/ziwei'

const props = defineProps<{ chart: ZiweiChart; selected: number | null }>()
const emit = defineEmits<{ select: [index: number] }>()

/** 经典命盘：地支在 4×4 外圈的位置。 */
const AREA: Record<string, string> = {
  巳: 'si', 午: 'wu', 未: 'wei', 申: 'shen',
  辰: 'chen', 酉: 'you',
  卯: 'mao', 戌: 'xu',
  寅: 'yin', 丑: 'chou', 子: 'zi', 亥: 'hai',
}
const BRANCHES = ['子', '丑', '寅', '卯', '辰', '巳', '午', '未', '申', '酉', '戌', '亥']

const placed = computed(() => props.chart.palaces.map((p, i) => {
  let bi = p.branchIndex
  if (bi < 0) bi = i % 12
  return { palace: p, branchIndex: bi, area: AREA[BRANCHES[bi]] ?? '' }
}))

const selectedBranch = computed(() => {
  if (props.selected == null) return null
  const hit = placed.value.find((p) => p.palace.index === props.selected)
  return hit ? hit.branchIndex : null
})

function roleOf(branchIndex: number): 'self' | 'opposite' | 'trine' | '' {
  const s = selectedBranch.value
  if (s == null) return ''
  const origin = placed.value.find((p) => p.branchIndex === s)?.palace
  const here = BRANCHES[branchIndex]
  if (origin?.sanFang && (origin.sanFang.opposite || origin.sanFang.trine.length)) {
    if (branchIndex === s) return 'self'
    if (origin.sanFang.opposite === here) return 'opposite'
    if (origin.sanFang.trine.includes(here)) return 'trine'
    return ''
  }
  if (branchIndex === s) return 'self'
  if (branchIndex === (s + 6) % 12) return 'opposite'
  if (branchIndex === (s + 4) % 12 || branchIndex === (s + 8) % 12) return 'trine'
  return ''
}

const selectedPalace = computed(() => props.chart.palaces.find((p) => p.index === props.selected) ?? null)

function starClass(s: ZiweiStar) {
  return ['star', 'k-' + s.kind]
}
function mutagenClass(m: string) {
  return 'hua h-' + m
}
function palaceTitle(p: ZiweiPalace) {
  return p.name + (p.isShen && !/身/.test(p.name) ? ' · 身宫' : '')
}
</script>

<template>
  <section class="card board-card">
    <div class="board-head">
      <h2 class="card-title">紫微命盘</h2>
      <p class="muted small">点击宫位，高亮本宫、对宫与三合宫（三方四正），并定位对应断语。</p>
    </div>

    <div class="board-scroll">
    <div class="board" role="grid" aria-label="紫微斗数十二宫">
      <button
        v-for="cell in placed"
        :key="cell.palace.index"
        type="button"
        class="palace"
        :class="[roleOf(cell.branchIndex), { shen: cell.palace.isShen, ming: cell.palace.isMing }]"
        :style="{ gridArea: cell.area }"
        :aria-pressed="selected === cell.palace.index"
        @click="emit('select', cell.palace.index)"
      >
        <span class="stars">
          <span v-for="s in cell.palace.majorStars" :key="'m' + s.name" :class="starClass(s)">
            <b>{{ s.name }}</b>
            <i v-if="s.brightness" class="bright">{{ s.brightness }}</i>
            <i v-if="s.mutagen" :class="mutagenClass(s.mutagen)">{{ s.mutagen }}</i>
          </span>
          <span v-for="s in cell.palace.minorStars" :key="'n' + s.name" :class="starClass(s)">
            <b>{{ s.name }}</b>
            <i v-if="s.brightness" class="bright">{{ s.brightness }}</i>
            <i v-if="s.mutagen" :class="mutagenClass(s.mutagen)">{{ s.mutagen }}</i>
          </span>
        </span>
        <span class="foot">
          <span class="pname serif">{{ palaceTitle(cell.palace) }}</span>
          <span class="gz serif">{{ cell.palace.stem }}{{ cell.palace.branch }}</span>
        </span>
        <span v-if="cell.palace.decade" class="decade">{{ cell.palace.decade }}</span>
        <span v-if="roleOf(cell.branchIndex)" class="role">{{ roleOf(cell.branchIndex) === 'self' ? '本宫' : roleOf(cell.branchIndex) === 'opposite' ? '对宫' : '三合' }}</span>
      </button>

      <div class="center" style="grid-area: center">
        <p class="brand serif">紫微斗数</p>
        <dl>
          <div v-if="chart.solarText"><dt>公历</dt><dd>{{ chart.solarText }}</dd></div>
          <div v-if="chart.lunarText"><dt>农历</dt><dd>{{ chart.lunarText }}{{ chart.hourName ? ' ' + chart.hourName : '' }}</dd></div>
          <div v-if="chart.genderText"><dt>性别</dt><dd>{{ chart.genderText }}</dd></div>
          <div v-if="chart.bureau"><dt>五行局</dt><dd>{{ chart.bureau }}</dd></div>
          <div v-if="chart.mingZhu"><dt>命主</dt><dd>{{ chart.mingZhu }}</dd></div>
          <div v-if="chart.shenZhu"><dt>身主</dt><dd>{{ chart.shenZhu }}</dd></div>
        </dl>
        <div v-if="chart.pillars.length" class="pillars">
          <span v-for="p in chart.pillars" :key="p.label" class="pillar">
            <small>{{ p.label }}</small>
            <b class="serif">{{ p.value }}</b>
          </span>
        </div>
      </div>
    </div>
    </div>

    <div class="legend muted small">
      <span><i class="sw self" />本宫</span>
      <span><i class="sw opposite" />对宫</span>
      <span><i class="sw trine" />三合</span>
      <span><b class="major-sample">主星</b></span>
      <span>辅星 · 煞星</span>
      <span class="hua h-禄">禄</span><span class="hua h-权">权</span><span class="hua h-科">科</span><span class="hua h-忌">忌</span>
    </div>

    <div v-if="selectedPalace" class="detail">
      <h3 class="serif">{{ palaceTitle(selectedPalace) }} <small class="muted">{{ selectedPalace.stem }}{{ selectedPalace.branch }}</small></h3>
      <div class="detail-stars">
        <p v-if="selectedPalace.majorStars.length"><span class="label">主星</span>
          <span v-for="s in selectedPalace.majorStars" :key="s.name" class="pill major">{{ s.name }}<em v-if="s.brightness">{{ s.brightness }}</em><i v-if="s.mutagen" :class="mutagenClass(s.mutagen)">{{ s.mutagen }}</i></span>
        </p>
        <p v-if="selectedPalace.minorStars.length"><span class="label">辅煞杂曜</span>
          <span v-for="s in selectedPalace.minorStars" :key="s.name" class="pill" :class="'k-' + s.kind">{{ s.name }}<em v-if="s.brightness">{{ s.brightness }}</em><i v-if="s.mutagen" :class="mutagenClass(s.mutagen)">{{ s.mutagen }}</i></span>
        </p>
        <p v-if="!selectedPalace.majorStars.length && !selectedPalace.minorStars.length" class="muted small">此宫未见列出星曜。</p>
      </div>
    </div>
  </section>
</template>

<style scoped>
.board-card { display: flex; flex-direction: column; gap: 12px; }
.board-head .card-title { margin-bottom: 4px; }
.board {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  grid-template-rows: repeat(4, minmax(148px, auto));
  grid-template-areas:
    "si wu wei shen"
    "chen center center you"
    "mao center center xu"
    "yin chou zi hai";
  gap: 6px;
  background: #efe6d4;
  border: 1px solid #d8c7a6;
  border-radius: 8px;
  padding: 6px;
}
.palace {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 6px;
  min-width: 0;
  min-height: 148px;
  padding: 8px 8px 6px;
  border: 1px solid #e0d2b8;
  border-radius: 6px;
  background: #fffdf8;
  text-align: left;
  color: inherit;
}
.palace.self { background: #f8ece6; border-color: var(--cinnabar); box-shadow: inset 0 0 0 1px var(--cinnabar); }
.palace.opposite { background: #f7f1e2; border-color: var(--gold); box-shadow: inset 0 0 0 1px var(--gold); }
.palace.trine { background: #eef5f2; border-color: var(--jade); box-shadow: inset 0 0 0 1px var(--jade); }
.stars { display: flex; flex-wrap: wrap; align-content: flex-start; gap: 4px 6px; }
.star { display: inline-flex; flex-direction: column; align-items: center; line-height: 1.15; }
.star b { font-family: var(--serif); font-weight: 600; font-size: 15px; }
.k-major b { color: var(--cinnabar); font-size: 16px; }
.k-minor b { color: #3d4f6a; font-size: 13px; }
.k-malefic b { color: #6b4a3a; font-size: 13px; }
.k-misc b { color: var(--muted); font-size: 12px; font-weight: 500; }
.bright { font-style: normal; font-size: 10px; color: var(--muted); }
.hua { font-style: normal; display: inline-grid; place-items: center; min-width: 16px; height: 16px; padding: 0 2px; border-radius: 3px; font-size: 11px; line-height: 1; color: #fff8ec; }
.h-禄 { background: var(--jade); }
.h-权 { background: #8f6a33; }
.h-科 { background: #3d5a80; }
.h-忌 { background: var(--cinnabar); }
.foot { display: flex; justify-content: space-between; align-items: baseline; gap: 4px; border-top: 1px dashed var(--line); padding-top: 4px; }
.pname { font-size: 13px; color: #5b4a35; }
.gz { font-size: 13px; color: var(--muted); }
.decade { position: absolute; right: 6px; top: 4px; font-size: 10px; color: var(--faint); }
.role { position: absolute; left: 6px; top: 4px; font-size: 10px; letter-spacing: 0.08em; color: var(--muted); }
.ming .pname { color: var(--cinnabar); font-weight: 600; }
.center {
  display: flex; flex-direction: column; justify-content: center; gap: 8px;
  padding: 14px 16px; border-radius: 6px; background: linear-gradient(180deg, #fffdf8, #f7f0e2);
  border: 1px solid #e0d2b8; min-width: 0;
}
.brand { text-align: center; letter-spacing: 0.28em; color: #8f6a33; font-size: 18px; }
.center dl { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 4px 12px; }
.center dl div { display: flex; gap: 6px; min-width: 0; font-size: 13px; }
.center dt { color: var(--muted); flex: none; }
.center dd { margin: 0; overflow-wrap: anywhere; }
.pillars { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 6px; }
.pillar { display: flex; flex-direction: column; align-items: center; background: var(--paper); border-radius: 4px; padding: 4px 2px; }
.pillar small { font-size: 11px; color: var(--muted); }
.pillar b { font-size: 18px; letter-spacing: 0.08em; }
.legend { display: flex; flex-wrap: wrap; gap: 8px 14px; align-items: center; }
.sw { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: 4px; vertical-align: -1px; border: 1px solid; }
.sw.self { background: #f8ece6; border-color: var(--cinnabar); }
.sw.opposite { background: #f7f1e2; border-color: var(--gold); }
.sw.trine { background: #eef5f2; border-color: var(--jade); }
.major-sample { color: var(--cinnabar); font-family: var(--serif); }
.detail { border-top: 1px solid var(--line); padding-top: 12px; display: flex; flex-direction: column; gap: 8px; }
.detail h3 { font-size: 16px; }
.detail-stars p { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; margin: 0 0 6px; }
.pill { display: inline-flex; align-items: center; gap: 4px; padding: 2px 8px; border-radius: 999px; background: var(--paper-2); font-size: 13px; }
.pill.major { background: var(--cinnabar-bg); color: var(--cinnabar-d); font-family: var(--serif); }
.pill em { font-style: normal; color: var(--muted); font-size: 12px; }
.board-scroll { min-width: 0; }
@media (max-width: 860px) {
  .board-scroll { overflow-x: auto; -webkit-overflow-scrolling: touch; padding-bottom: 4px; }
  .board { min-width: 640px; gap: 4px; padding: 3px; grid-template-rows: repeat(4, minmax(108px, auto)); }
  .palace { min-height: 108px; padding: 14px 3px 4px; }
  .star b, .k-major b { font-size: 14px; }
  .k-minor b, .k-malefic b, .k-misc b { font-size: 12px; }
  .bright { font-size: 9px; }
  .pname, .gz { font-size: 12px; }
  .foot { flex-direction: column; align-items: flex-start; gap: 0; }
  .center { padding: 8px 6px; gap: 4px; }
  .brand { font-size: 13px; letter-spacing: 0.12em; }
  .center dl { grid-template-columns: 1fr; gap: 2px; }
  .center dl div { font-size: 11px; }
  .pillar b { font-size: 13px; }
  .role, .decade { font-size: 9px; }
}
</style>
