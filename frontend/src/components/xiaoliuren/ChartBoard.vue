<script setup lang="ts">
import { computed } from 'vue'
import type { XlrResult } from '@/api'
import ConclusionCard from './ConclusionCard.vue'
import { EL_CLASS, REL_LABEL, REL_TONE } from './xlr'

const props = defineProps<{ result: XlrResult }>()
const selected = defineModel<number>('selected', { required: true })

// 按掌上位置排列：上排 留连 速喜 赤口，下排 大安 空亡 小吉
const ORDER = [1, 2, 3, 0, 5, 4]
const cells = computed(() => ORDER.map((i) => props.result.cells[i]))
const fate = computed(() => props.result.mode === 'FATE')
const current = computed(() => props.result.cells[selected.value] ?? props.result.cells[props.result.selfPalace])
</script>

<template>
  <section class="card">
    <h2 class="card-title">{{ fate ? '天地人三盘' : '六亲 · 六神 · 五星盘面' }}<span class="spacer" /><span class="muted small tip">点击宫位查看详解</span></h2>
    <div class="board">
      <button v-for="c in cells" :key="c.palaceIndex" type="button" class="cell"
        :class="{ sel: c.palaceIndex === current.palaceIndex, yong: c.yongShen, self: c.self }" :aria-pressed="c.palaceIndex === current.palaceIndex"
        @click="selected = c.palaceIndex">
        <span class="marks">
          <i v-if="c.dayPalace" class="mk">{{ fate ? '起星' : '日' }}</i>
          <i v-if="c.hourPalace" class="mk">{{ fate ? '起支' : '时' }}</i>
          <i v-if="c.self" class="mk me">身</i>
          <i v-if="c.yongShen && !fate" class="mk yg">用</i>
          <span class="spacer" />
          <span class="dir">{{ c.fineDirection }}</span>
        </span>
        <span class="line"><em>五星</em><b :class="c.starElement ? EL_CLASS[c.starElement] : 'muted'">{{ c.star }}</b><small v-if="fate && c.starRole">{{ c.starRole }}</small></span>
        <span class="line"><em>六神</em><b>{{ c.god }}</b></span>
        <span class="line"><em>地支</em><b class="br serif" :class="EL_CLASS[c.branchElement]">{{ c.branch }}</b><small>{{ fate ? c.branchRole : c.relative }}</small></span>
        <span class="foot">
          <b class="serif pn">{{ c.palace }}</b>
          <span class="small" :class="EL_CLASS[c.element]">{{ c.elementLabel }}</span>
          <small v-if="fate && c.palaceRole" class="role">{{ c.palaceRole }}</small>
        </span>
        <span class="tag rel" :class="REL_TONE[c.starRelation]">{{ REL_LABEL[c.starRelation] }}</span>
      </button>
    </div>
    <div v-if="result.relations.length" class="rels">
      <span v-for="r in result.relations" :key="r.text" class="relitem"><b>{{ r.from }}</b><i>→</i><b>{{ r.to }}</b><span class="tag" :class="REL_TONE[r.relation]">{{ r.text }}</span></span>
    </div>
    <div class="detail">
      <h3 class="serif">{{ current.palace }}宫 · {{ current.branch }}{{ current.branchElement }} · {{ current.relative }} · {{ current.god }} · {{ current.star }}</h3>
      <p class="muted small">{{ current.starRelationText }} · 以自身为北居{{ current.direction }}方（{{ current.fineDirection }}） · 属{{ current.zodiac }}</p>
      <div class="reads"><ConclusionCard v-for="r in current.readings" :key="r.title" :c="r" compact /></div>
    </div>
  </section>
</template>

<style scoped>
.tip { font-family: var(--sans); font-weight: 400; letter-spacing: 0; }
.board { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.cell { position: relative; display: flex; flex-direction: column; gap: 4px; text-align: left; padding: 10px 14px 12px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; transition: border-color 0.2s, box-shadow 0.2s; min-width: 0; }
.cell:hover { border-color: var(--gold); }
.cell.self { background: #fbf6ea; }
.cell.yong { border-color: var(--jade); }
.cell.sel { box-shadow: 0 0 0 2px var(--cinnabar); border-color: var(--cinnabar); }
.marks { display: flex; gap: 4px; align-items: center; min-height: 20px; }
.mk { font-style: normal; font-size: 11px; line-height: 18px; padding: 0 5px; border-radius: 3px; background: var(--paper-2); color: var(--muted); }
.mk.me { background: var(--ink-2); color: var(--gold-l); }
.mk.yg { background: var(--jade); color: #fff; }
.dir { font-size: 11px; color: var(--faint); }
.line { display: flex; align-items: baseline; gap: 8px; font-size: 14px; }
.line em { font-style: normal; font-size: 11px; color: var(--faint); width: 24px; flex: none; }
.line b { font-weight: 600; }
.line small, .role { font-size: 13px; color: var(--cinnabar); font-family: var(--serif); }
.br { font-size: 20px; line-height: 1.2; }
.foot { display: flex; align-items: baseline; gap: 6px; border-top: 1px dashed var(--line); padding-top: 6px; margin-top: 2px; }
.pn { font-size: 17px; }
.rel { position: absolute; right: 10px; bottom: 12px; font-size: 11px; }
.rels { display: flex; flex-wrap: wrap; gap: 8px 18px; margin-top: 14px; font-size: 13px; }
.relitem { display: inline-flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.relitem i { font-style: normal; color: var(--gold); }
.detail { margin-top: 18px; padding-top: 16px; border-top: 1px solid var(--line); display: flex; flex-direction: column; gap: 6px; }
.detail h3 { font-size: 16px; }
.reads { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-top: 6px; align-items: start; }
@media (max-width: 860px) {
  .board { gap: 6px; }
  .cell { padding: 8px 7px; }
  .line { gap: 4px; font-size: 12.5px; flex-wrap: wrap; }
  .line em, .dir, .tip { display: none; }
  .rel { position: static; align-self: flex-start; }
  .reads { grid-template-columns: minmax(0, 1fr); }
}
</style>
