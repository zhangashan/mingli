<script setup lang="ts">
import { computed } from 'vue'
import type { LiuyaoConclusion } from '@/api'
import CitationCard from '@/components/report/CitationCard.vue'
import LiuyaoSourceCard from './LiuyaoSourceCard.vue'
import { RELATIONS, boardSideOf, citationsOf, hasPagedSource, levelGlyph, levelTone, lineName, pagedSourceText, sideText, textLabel } from './liuyao'
import { useReadingFocus } from './readingFocus'

const props = defineProps<{ c: LiuyaoConclusion }>()
const ctx = useReadingFocus()
const paged = computed(() => hasPagedSource(props.c))
const cites = computed(() => (paged.value ? [] : citationsOf(props.c)))

const relation = computed(() => (props.c.relation ? RELATIONS[props.c.relation] : undefined))
const related = computed(() => (relation.value ? (props.c.relatedTo ?? []).map((id) => ({ id, title: ctx?.ruleTitles.value.get(id) ?? '' })) : []))
const knownRelated = computed(() => related.value.filter((r) => r.title))
const conflicts = computed(() => (props.c.conflicts ?? []).map((point) => ({ point, note: ctx?.conflicts.value.get(point)?.note ?? '' })))
const hasNotes = computed(() => Boolean(props.c.note || conflicts.value.length || related.value.length))
const notesTitle = computed(() => (relation.value || conflicts.value.length ? relation.value ? relation.value.badge + '说明' : '分歧说明' : '备注'))

const side = computed(() => boardSideOf(props.c))
const positions = computed(() => props.c.positions ?? [])
const canLocate = computed(() => Boolean(ctx) && positions.value.length > 0 && (side.value === 'MAIN' || ctx!.hasChanged.value))
const located = computed(() => ctx?.focus.value?.ruleId === props.c.ruleId)
function locate(e: MouseEvent) {
  if (located.value) ctx?.clear()
  else ctx?.locate(props.c, e.currentTarget as HTMLElement)
}
</script>

<template>
  <article class="card concl" :class="'p-' + levelTone(c)" :data-rule="c.ruleId">
    <header class="row ch">
      <span class="pol serif">{{ levelGlyph(c) }}</span>
      <h4>{{ c.title || '条文' }}</h4>
      <span class="spacer" />
      <span v-if="relation" class="tag rel" :class="'rel-' + c.relation" :title="relation.desc">{{ relation.badge }}</span>
      <span v-if="c.schoolLabel" class="tag">{{ c.schoolLabel }}</span>
    </header>
    <p v-if="c.sourceLevel && c.sourceLevel !== c.level" class="muted small src-level">原分级：{{ c.sourceLevel }}</p>
    <p v-if="c.condition" class="muted small">{{ c.condition }}</p>
    <p v-if="c.text" class="text serif"><span class="src">{{ textLabel(c) }}</span>{{ c.text }}</p>
    <div v-if="c.plainText" class="plain">
      <span class="plain-label">白话解读</span>
      <p class="plain-text">{{ c.plainText }}</p>
    </div>
    <button v-if="canLocate" type="button" class="locate" :class="{ changed: side === 'CHANGED' }" :data-side="side" :data-positions="positions.join(',')" :aria-pressed="located" @click="locate">
      <span v-if="side === 'CHANGED' && ctx" class="mini-gua" aria-hidden="true">
        <i v-for="(v, i) in ctx.changedLines.value" :key="i" :class="{ yin: v === 0, on: positions.includes(6 - i) }" />
      </span>
      <span>所涉爻位：{{ sideText(side) }}{{ positions.map(lineName).join('、') }}</span>
      <em>{{ located ? '取消标注' : '在排盘中标注' }}</em>
    </button>
    <details v-if="hasNotes" class="cites rel-notes">
      <summary>{{ notesTitle }}<template v-if="conflicts.length"> · 分歧 {{ conflicts.length }} 处</template></summary>
      <div class="notes">
        <p v-if="relation" class="muted small">{{ relation.desc }}。</p>
        <p v-if="c.note" class="note">{{ c.note }}</p>
        <div v-for="x in conflicts" :key="x.point" class="conflict">
          <b>诸家分歧 · {{ x.point }}</b>
          <p v-if="x.note">{{ x.note }}</p>
        </div>
        <p v-if="related.length" class="related muted small">参照条文：<span v-for="r in knownRelated" :key="r.id" class="tag">{{ r.title }}</span><span v-if="related.length > knownRelated.length">{{ knownRelated.length ? '另有 ' : '' }}{{ related.length - knownRelated.length }} 条（本次未命中，编号 {{ related.filter((r) => !r.title).map((r) => r.id).join('、') }}）</span></p>
      </div>
    </details>
    <details v-if="paged" class="cites src-details">
      <summary>典籍出处 · {{ pagedSourceText(c) }}</summary>
      <div class="list"><LiuyaoSourceCard :c="c" /></div>
    </details>
    <details v-else-if="cites.length" class="cites src-details">
      <summary>典籍出处 · {{ cites.length }} 处</summary>
      <div class="list"><CitationCard v-for="(ci, i) in cites" :key="i" :citation="ci" /></div>
    </details>
  </article>
</template>

<style scoped>
.concl { min-width: 0; border-left: 3px solid var(--line-2); padding: 16px 20px; }
.p-POSITIVE { border-left-color: var(--jade); --pc: var(--jade); }
.p-NEUTRAL { border-left-color: var(--gold); --pc: #8f6a33; }
.p-NEGATIVE { border-left-color: var(--cinnabar); --pc: var(--cinnabar); }
.p-CAUTION { border-left-color: #c0712c; --pc: #b0642a; }
.ch { gap: 8px; }
.src-level { margin-top: 6px; }
.pol { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 4px; background: var(--pc); color: #fff8ec; font-size: 14px; flex: none; }
h4 { font-size: 16px; overflow-wrap: anywhere; }
.text { margin: 10px 0 12px; line-height: 1.9; color: #3a2e22; font-size: 16px; overflow-wrap: anywhere; }
.src { display: inline-block; margin-right: 8px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 5px; line-height: 1.6; vertical-align: 2px; font-family: var(--sans); }
.plain { margin: -2px 0 10px; padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain-text { font-size: 15px; line-height: 1.85; color: #3b3630; overflow-wrap: anywhere; }
.rel { border: 1px solid; font-weight: 600; }
.rel-variant { color: var(--jade); background: var(--jade-bg); border-color: #b5cfc6; }
.rel-alternative { color: var(--cinnabar-d); background: var(--cinnabar-bg); border-color: #e3b8b0; }
.locate { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 10px; max-width: 100%; min-height: 36px; margin: 0 0 6px; padding: 4px 10px; text-align: left;
  border: 1px solid var(--line-2); border-radius: var(--r-s); background: #fbf8f0; color: #5b4a35; font-size: 13px; }
.locate em { font-style: normal; color: #8f6a33; text-decoration: underline; text-underline-offset: 3px; }
.locate.changed { border-color: #b5cfc6; background: #f3f7f4; color: var(--jade); }
.locate.changed em { color: var(--jade); }
.locate[aria-pressed="true"] { background: var(--jade-bg); border-color: var(--jade); }
.mini-gua { display: inline-flex; flex-direction: column; gap: 2px; width: 22px; flex: none; }
.mini-gua i { height: 3px; background: #cdbfa5; }
.mini-gua i.on { background: var(--jade); }
.mini-gua i.yin { -webkit-mask: linear-gradient(90deg, #000 42%, transparent 42% 58%, #000 58%); mask: linear-gradient(90deg, #000 42%, transparent 42% 58%, #000 58%); }
.notes { display: flex; flex-direction: column; gap: 8px; margin: 4px 0 10px; padding: 10px 12px; border: 1px dashed var(--line-2); border-radius: var(--r-s); font-size: 14px; line-height: 1.75; overflow-wrap: anywhere; }
.conflict b { font-weight: 600; color: #8f6a33; }
.related { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.related .tag { white-space: normal; }
.cites summary { overflow-wrap: anywhere; cursor: pointer; font-size: 13px; color: var(--muted); padding: 2px 0; user-select: none; min-height: 28px; }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
.list :deep(.lines) { display: none; }
@media (max-width: 520px) { .concl { padding: 14px 14px; } }
</style>
