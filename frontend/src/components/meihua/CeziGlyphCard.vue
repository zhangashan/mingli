<script setup lang="ts">
import { computed } from 'vue'
import type { CeziGlyph } from '@/api/cezi'
import CeziEntry from './CeziEntry.vue'
import TrigramGlyph from './TrigramGlyph.vue'
import { ELEMENT_CLASS, FALLBACK_TRIGRAMS } from './meihua'

const { g } = defineProps<{ g: CeziGlyph }>()
const peak = computed(() => Math.max(1, ...g.element.shares.map((s) => s.count)))
const binary = (code: string) => FALLBACK_TRIGRAMS.find((t) => t.code === code)?.binary ?? '111'
const guas = computed(() => [
  ...g.trigrams.map((t) => ({ key: 'f' + t.code, how: '字形取卦', t })),
  { key: 'n', how: '笔画取卦', t: g.numberTrigram },
].map((x) => ({ ...x, entries: x.t.basis ? [x.t.basis, ...x.t.references] : x.t.references })))
const readings = computed(() => [...g.glyphReadings, ...g.radicalImages])
</script>

<template>
  <section class="card gcard" :aria-label="g.glyph + '字拆解'">
    <div class="top">
      <div class="box serif">{{ g.glyph }}</div>
      <dl class="facts">
        <div><dt>笔画</dt><dd>{{ g.strokes }} 画</dd></div>
        <div><dt>部首</dt><dd class="serif">{{ g.radical }}</dd></div>
        <div><dt>结构</dt><dd>{{ g.structureName }}</dd></div>
        <div v-if="g.classical"><dt>古籍字形</dt><dd class="serif">{{ g.classical }}</dd></div>
        <div v-if="g.parts.length" class="wide"><dt>{{ g.parts.length > 1 ? '可拆为' : '可见部件' }}</dt><dd class="serif parts"><span v-for="(p, i) in g.parts" :key="i">{{ p }}</span></dd></div>
      </dl>
    </div>

    <div class="cols">
      <div class="block">
        <h3 class="serif">五行
          <b v-if="g.element.element" class="main-el" :class="ELEMENT_CLASS[g.element.element]">{{ g.element.elementName }}</b>
          <span v-else class="muted small">未定</span>
          <span v-if="g.element.stateName" class="tag">当令：{{ g.element.stateName }}</span>
          <span v-if="g.element.changSheng" class="tag">长生在{{ g.element.changSheng }}</span>
        </h3>
        <p class="muted small">{{ g.element.basis }}</p>
        <p class="muted tip">笔画五行估算（画数）</p>
        <ul class="bars" aria-label="各五行笔画估算">
          <li v-for="s in g.element.shares" :key="s.element" :class="ELEMENT_CLASS[s.element]">
            <span class="serif">{{ s.elementName }}</span>
            <span class="track"><i :style="{ width: (s.count / peak) * 100 + '%' }" /></span>
            <span class="n">{{ s.count }}</span>
          </li>
        </ul>
        <details v-if="g.element.evidence">
          <summary>五行取象出处</summary>
          <CeziEntry :entry="g.element.evidence" nested />
        </details>
        <template v-if="g.sixSpirits.length">
          <h3 class="serif sub">六神之形</h3>
          <ul class="spirits">
            <li v-for="s in g.sixSpirits" :key="s.code"><b class="serif">{{ s.name }}</b><span>{{ s.basis }}</span></li>
          </ul>
        </template>
      </div>

      <div class="block">
        <h3 class="serif">卦象</h3>
        <p v-if="!g.trigrams.length" class="muted small">未见可直接配卦的笔形，仅列笔画取卦。</p>
        <details v-for="x in guas" :key="x.key" class="gua">
          <summary>
            <TrigramGlyph :binary="binary(x.t.code)" :size="34" />
            <span class="gname"><b class="serif">{{ x.t.name }}</b><span :class="ELEMENT_CLASS[x.t.elementName]">{{ x.t.elementName }}</span></span>
            <span class="gdesc">{{ x.t.nature }} · 象{{ x.t.image }}</span>
            <span class="spacer" />
            <span class="tag">{{ x.how }}</span>
          </summary>
          <div class="list"><CeziEntry v-for="e in x.entries" :key="e.ruleId" :entry="e" nested /></div>
        </details>
        <p class="muted small tip">点开卦象可看原典与类象。</p>
      </div>
    </div>

    <div v-if="readings.length" class="block list">
      <h3 class="serif">字诀与偏旁取象</h3>
      <CeziEntry v-for="e in readings" :key="e.ruleId" :entry="e" nested />
    </div>
  </section>
</template>

<style scoped>
.gcard, .block, .list { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
.gcard { gap: 20px; }
.top { display: flex; gap: 24px; align-items: center; }
.box { width: 128px; height: 128px; flex: none; display: grid; place-items: center; font-size: 84px; line-height: 1; color: var(--ink);
  border: 1px solid var(--cinnabar); box-shadow: inset 0 0 0 4px #fffdf8, inset 0 0 0 5px var(--cinnabar-bg);
  background: linear-gradient(rgba(178, 58, 46, 0.12), rgba(178, 58, 46, 0.12)) center / 100% 1px no-repeat, linear-gradient(rgba(178, 58, 46, 0.12), rgba(178, 58, 46, 0.12)) center / 1px 100% no-repeat, #fffdf8; }
.facts { flex: 1; min-width: 0; margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(110px, 1fr)); gap: 12px 20px; }
.facts .wide { grid-column: 1 / -1; }
dt { font-size: 12px; color: var(--muted); }
dd { margin: 0; font-size: 18px; color: #3a2e22; }
.parts { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 4px; }
.parts span { min-width: 36px; height: 36px; padding: 0 6px; display: grid; place-items: center; border: 1px solid var(--line-2); border-radius: 4px; }
.cols { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 28px; }
h3 { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; font-size: 16px; }
h3 .tag { font-family: var(--sans); font-weight: 400; }
h3.sub { margin-top: 8px; }
.main-el { font-size: 24px; line-height: 1; }
.bars, .spirits { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 6px; }
.bars li { display: grid; grid-template-columns: 20px 1fr 24px; gap: 10px; align-items: center; }
.track { height: 8px; border-radius: 4px; background: var(--paper-2); overflow: hidden; }
.track i { display: block; height: 100%; background: currentColor; border-radius: 4px; }
.n { text-align: right; color: var(--muted); font-size: 13px; }
.spirits li { display: flex; gap: 10px; font-size: 14px; color: #5b4a35; }
.spirits b { flex: none; color: #3a2e22; }
summary { cursor: pointer; font-size: 13px; color: var(--muted); padding: 6px 0; }
.gua summary { list-style: none; display: flex; align-items: center; gap: 12px; padding: 8px 12px; border: 1px solid var(--line); border-radius: var(--r-s); background: #fbf8f0; font-size: 14px; color: #5b4a35; }
.gua summary::-webkit-details-marker { display: none; }
.gua[open] summary { margin-bottom: 10px; border-color: var(--gold); }
.gname { display: flex; align-items: baseline; gap: 6px; flex: none; }
.gname b { font-size: 20px; color: var(--ink); }
.gua .tag { flex: none; }
.tip { font-size: 12px; }
@media (max-width: 760px) {
  .cols { grid-template-columns: minmax(0, 1fr); gap: 20px; }
  .top { gap: 14px; align-items: flex-start; }
  .box { width: 96px; height: 96px; font-size: 62px; }
  .facts { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 10px; }
  dd { font-size: 16px; }
}
</style>
