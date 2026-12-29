<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import type { MeihuaTrigramInfo } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import CitationCard from '@/components/report/CitationCard.vue'
import TrigramGlyph from './TrigramGlyph.vue'
import { CATEGORY_LABELS, ELEMENT_CLASS } from './meihua'

const props = defineProps<{ trigrams: MeihuaTrigramInfo[]; highlight?: string[] }>()
const open = shallowRef(false)
const active = shallowRef(0)
const current = computed(() => props.trigrams[active.value] ?? props.trigrams[0])
const cats = computed(() => Object.entries(current.value?.categories ?? {}).filter(([, v]) => Array.isArray(v) && v.length))
const isHi = (t: MeihuaTrigramInfo) => (props.highlight ?? []).includes(String(t.code)) || (props.highlight ?? []).includes(t.name)
</script>

<template>
  <section class="card quick" aria-labelledby="mh-quick-title">
    <button type="button" class="toggle" :aria-expanded="open" aria-controls="mh-quick-body" @click="open = !open">
      <h2 id="mh-quick-title" class="card-title">八卦万物类象速查</h2>
      <span class="muted small">{{ open ? '收起' : '展开' }}</span>
      <Icon name="down" :size="18" class="chev" :class="{ up: open }" />
    </button>
    <div v-if="open" id="mh-quick-body" class="body">
      <div class="tri-list" role="tablist" aria-label="八卦">
        <button v-for="(t, i) in trigrams" :key="t.code" type="button" role="tab" class="tri" :class="{ hi: isHi(t) }" :aria-selected="active === i" @click="active = i">
          <TrigramGlyph :binary="t.binary" :size="34" />
          <b class="serif">{{ t.name }}</b>
          <small>{{ t.number }} · <span :class="ELEMENT_CLASS[String(t.element)]">{{ t.elementName }}</span></small>
        </button>
      </div>
      <article v-if="current" class="detail">
        <header class="d-head">
          <TrigramGlyph :binary="current.binary" :size="52" />
          <div>
            <h3 class="serif">{{ current.name }}卦 <small v-if="current.symbol">{{ current.symbol }}</small></h3>
            <p class="muted small">{{ current.nature }}<template v-if="current.familyRole"> · {{ current.familyRole }}</template></p>
          </div>
        </header>
        <dl class="facts">
          <div><dt>先天数</dt><dd>{{ current.number }}</dd></div>
          <div><dt>五行</dt><dd :class="ELEMENT_CLASS[String(current.element)]">{{ current.elementName }}</dd></div>
          <div><dt>后天方位</dt><dd>{{ current.houtianDirection || '—' }}</dd></div>
          <div><dt>先天方位</dt><dd>{{ current.xiantianDirection || '—' }}</dd></div>
          <div class="wide"><dt>旺季</dt><dd>{{ current.season || '—' }}</dd></div>
        </dl>
        <dl v-if="cats.length" class="cats">
          <div v-for="[k, v] in cats" :key="k"><dt>{{ CATEGORY_LABELS[k] ?? k }}</dt><dd>{{ v.join('、') }}</dd></div>
        </dl>
        <p v-if="current.text" class="orig serif"><span class="src">类象原文</span>{{ current.text }}</p>
        <div v-if="current.plainText" class="plain"><span class="plain-label">白话解读</span><p>{{ current.plainText }}</p></div>
        <details v-if="current.citations?.length" class="cites">
          <summary>典籍出处 · {{ current.citations.length }} 处</summary>
          <div class="list"><CitationCard system="meihua" v-for="(ci, i) in current.citations" :key="i" :citation="{ book: ci.book || '《梅花易数》', chapter: ci.chapter, lineStart: ci.lineStart, lineEnd: ci.lineEnd, quote: ci.quote, source: ci.source ?? null, note: ci.note ?? null }" /></div>
        </details>
      </article>
    </div>
  </section>
</template>

<style scoped>
.quick { padding: 0; }
.toggle { width: 100%; display: flex; align-items: center; gap: 10px; min-height: 56px; padding: 0 24px; border: 0; background: none; text-align: left; }
.toggle .card-title { margin-bottom: 0; flex: 1; }
.chev { color: var(--gold); transition: transform 0.2s; }
.chev.up { transform: rotate(180deg); }
.body { display: flex; flex-direction: column; gap: 14px; padding: 0 24px 22px; }
.tri-list { display: grid; grid-template-columns: repeat(8, minmax(0, 1fr)); gap: 8px; }
.tri { position: relative; min-height: 84px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; border: 1px solid var(--line-2); border-radius: var(--r-s); background: #fffefb; padding: 8px 2px; }
.tri b { font-size: 18px; }
.tri small { font-size: 12px; color: var(--muted); }
.tri[aria-selected="true"] { border-color: var(--cinnabar); box-shadow: inset 0 0 0 1px var(--cinnabar); background: #fffaf4; }
.tri.hi::after { content: "本课"; position: absolute; top: -8px; right: -4px; font-size: 10px; background: var(--ink-2); color: var(--gold-l); border-radius: 3px; padding: 0 4px; font-family: var(--serif); }
.detail { display: flex; flex-direction: column; gap: 12px; padding: 16px; border: 1px solid #e2d3b4; border-radius: var(--r-s); background: linear-gradient(180deg, #fdf9ef, #f8f2e4); }
.d-head { display: flex; align-items: center; gap: 14px; }
.d-head h3 { font-size: 22px; }
.d-head small { font-size: 20px; color: #6f5226; }
.facts { margin: 0; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
.facts div { background: rgba(255, 253, 247, 0.8); border-radius: var(--r-s); padding: 6px 10px; }
.facts .wide { grid-column: span 2; }
.facts dt, .cats dt { font-size: 12px; color: #8a7352; }
.facts dd { margin: 0; font-weight: 500; }
.cats { margin: 0; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px 14px; }
.cats dd { margin: 0; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; }
.orig { font-size: 15px; line-height: 1.85; color: #3a2e22; }
.src { display: inline-block; margin-right: 8px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 5px; font-family: var(--sans); vertical-align: 1px; }
.plain { padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain p { line-height: 1.85; font-size: 15px; }
.cites summary { cursor: pointer; font-size: 13px; color: var(--muted); }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
@media (max-width: 860px) {
  .toggle { padding: 0 16px; }
  .body { padding: 0 16px 18px; }
  .tri-list { grid-template-columns: repeat(4, minmax(0, 1fr)); }
  .facts { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .cats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
