<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import type { MeihuaResult, MeihuaTrigramInfo, MeihuaTrigramInsight } from '@/api'
import CitationCard from '@/components/report/CitationCard.vue'
import MeihuaConclusion from './MeihuaConclusion.vue'
import TrigramGlyph from './TrigramGlyph.vue'
import { CATEGORY_LABELS, ELEMENT_NAME, asTrigram, sectionOf, toCitation } from './meihua'

const props = defineProps<{ result: MeihuaResult; trigrams: MeihuaTrigramInfo[] }>()
type Tab = 'tiyong' | 'topic' | 'yingqi' | 'insight'
const tab = shallowRef<Tab>('tiyong')
const TABS: { id: Tab; label: string }[] = [
  { id: 'tiyong', label: '体用与三卦演变' },
  { id: 'topic', label: '专题断语' },
  { id: 'yingqi', label: '应期与外应参考' },
  { id: 'insight', label: '体用八卦类象速查' },
]

const s = computed(() => props.result.sections ?? ({} as MeihuaResult['sections']))
const tiYong = computed(() => sectionOf(s.value.tiYong, 'tiYong', '体用与三卦演变'))
const topic = computed(() => sectionOf(s.value.topicReadings, 'topicReadings', '专题断语 · ' + (props.result.topicTitle ?? '')))
const yingqi = computed(() => sectionOf(s.value.yingqi, 'yingqi', '应期参考'))
const waiying = computed(() => sectionOf(s.value.waiying, 'waiying', '外应参考'))

const insights = computed(() => {
  // 后端 trigramInsights 为 { ti, yong } 对象
  const raw = props.result.trigramInsights as unknown
  const pair = raw && typeof raw === 'object' && !Array.isArray(raw) ? (raw as { ti?: MeihuaTrigramInsight | null; yong?: MeihuaTrigramInsight | null }) : null
  const c = props.result.chart
  const mk = (role: 'TI' | 'YONG', ins: MeihuaTrigramInsight | null | undefined): MeihuaTrigramInsight => {
    const src = ins?.trigram ?? (ins?.code || ins?.name ? { code: ins.code ?? '', number: ins.number ?? 0, name: ins.name ?? '', element: ins.element ?? '' } : null)
    const tri = asTrigram((src ?? (role === 'TI' ? c.tiTrigram : c.yongTrigram)) as never, props.trigrams)
    const full = props.trigrams.find((x) => x.code === tri.code || x.name === tri.name)
    return {
      ...(ins ?? {}),
      role,
      roleName: ins?.roleName || (role === 'TI' ? '体卦' : '用卦'),
      trigram: { ...tri, elementName: tri.elementName ?? ins?.elementName ?? null },
      categories: ins?.categories ?? full?.categories ?? null,
      text: ins?.text ?? full?.text ?? null,
      plainText: ins?.plainText ?? full?.plainText ?? null,
      citations: ins?.citations ?? full?.citations ?? [],
    }
  }
  return [mk('TI', pair?.ti), mk('YONG', pair?.yong)]
})
const catEntries = (cats: Record<string, string[]> | null | undefined) =>
  Object.entries(cats ?? {}).filter(([, v]) => Array.isArray(v) && v.length).map(([k, v]) => ({ key: k, label: CATEGORY_LABELS[k] ?? k, items: v }))
</script>

<template>
  <section class="card readings" aria-labelledby="mh-read-title">
    <h2 id="mh-read-title" class="card-title">多维研习解读<span class="spacer" /><span class="seal">梅花</span></h2>
    <div class="tabs" role="tablist" aria-label="解读维度">
      <button v-for="t in TABS" :id="'mh-tab-' + t.id" :key="t.id" type="button" role="tab" :aria-selected="tab === t.id" :aria-controls="'mh-panel-' + t.id" @click="tab = t.id">{{ t.label }}</button>
    </div>

    <div v-if="tab === 'tiyong'" id="mh-panel-tiyong" class="panel" role="tabpanel" aria-labelledby="mh-tab-tiyong">
      <p v-for="n in tiYong.notes ?? []" :key="n" class="notice small">{{ n }}</p>
      <MeihuaConclusion v-for="(c, i) in tiYong.conclusions" :key="c.ruleId ?? i" :c="c" />
      <p v-if="!tiYong.conclusions.length" class="muted empty-s">本卦暂无体用演变条文。</p>
    </div>

    <div v-else-if="tab === 'topic'" id="mh-panel-topic" class="panel" role="tabpanel" aria-labelledby="mh-tab-topic">
      <h3 class="sub-title serif">{{ topic.title }}</h3>
      <p v-for="n in topic.notes ?? []" :key="n" class="notice small">{{ n }}</p>
      <MeihuaConclusion v-for="(c, i) in topic.conclusions" :key="c.ruleId ?? i" :c="c" />
      <p v-if="!topic.conclusions.length" class="muted empty-s">本卦在「{{ result.topicTitle }}」专题下暂无命中条文，可参看体用与三卦演变。</p>
    </div>

    <div v-else-if="tab === 'yingqi'" id="mh-panel-yingqi" class="panel" role="tabpanel" aria-labelledby="mh-tab-yingqi">
      <h3 class="sub-title serif">{{ yingqi.title }}</h3>
      <p v-for="n in yingqi.notes ?? []" :key="n" class="notice small">{{ n }}</p>
      <MeihuaConclusion v-for="(c, i) in yingqi.conclusions" :key="c.ruleId ?? i" :c="c" />
      <p v-if="!yingqi.conclusions.length" class="muted empty-s">暂无应期条文。</p>
      <h3 class="sub-title serif">{{ waiying.title }}</h3>
      <p v-for="n in waiying.notes ?? []" :key="n" class="notice small">{{ n }}</p>
      <MeihuaConclusion v-for="(c, i) in waiying.conclusions" :key="c.ruleId ?? i" :c="c" />
      <p v-if="!waiying.conclusions.length" class="muted empty-s">暂无外应条文。</p>
    </div>

    <div v-else id="mh-panel-insight" class="panel insight-grid" role="tabpanel" aria-labelledby="mh-tab-insight">
      <article v-for="ins in insights" :key="ins.role + String(ins.trigram?.code)" class="insight">
        <header class="ins-head">
          <TrigramGlyph :binary="asTrigram(ins.trigram, trigrams).binary" />
          <div>
            <span class="badge" :class="ins.role === 'TI' ? 'ti' : 'yong'">{{ ins.roleName || (ins.role === 'TI' ? '体卦' : '用卦') }}</span>
            <h3 class="serif">{{ asTrigram(ins.trigram, trigrams).name }}<small class="muted"> · 先天{{ asTrigram(ins.trigram, trigrams).number }} · {{ asTrigram(ins.trigram, trigrams).elementName ?? ELEMENT_NAME[String(asTrigram(ins.trigram, trigrams).element)] ?? '' }}</small></h3>
          </div>
        </header>
        <dl v-if="catEntries(ins.categories).length" class="cats">
          <div v-for="c in catEntries(ins.categories)" :key="c.key"><dt>{{ c.label }}</dt><dd>{{ c.items.join('、') }}</dd></div>
        </dl>
        <p v-if="ins.text" class="orig serif"><span class="src">类象原文</span>{{ ins.text }}</p>
        <div v-if="ins.plainText" class="plain"><span class="plain-label">白话解读</span><p>{{ ins.plainText }}</p></div>
        <details v-if="ins.citations?.length" class="cites">
          <summary>典籍出处 · {{ ins.citations.length }} 处</summary>
          <div class="list"><CitationCard system="meihua" v-for="(ci, i) in ins.citations" :key="i" :citation="toCitation(ci)" /></div>
        </details>
      </article>
    </div>
  </section>
</template>

<style scoped>
.readings { display: flex; flex-direction: column; gap: 14px; }
.card-title { margin-bottom: 0; }
.tabs { display: flex; gap: 4px; border-bottom: 1px solid var(--line); overflow-x: auto; scrollbar-width: none; }
.tabs::-webkit-scrollbar { display: none; }
.tabs button { flex: none; min-height: 44px; padding: 0 14px; border: 0; background: none; color: var(--muted); font-family: var(--serif); font-size: 15px; border-bottom: 2px solid transparent; margin-bottom: -1px; white-space: nowrap; }
.tabs button[aria-selected="true"] { color: var(--cinnabar); border-bottom-color: var(--cinnabar); font-weight: 600; }
.panel { display: flex; flex-direction: column; gap: 12px; }
.sub-title { font-size: 16px; color: #5b4a35; display: flex; align-items: center; gap: 10px; margin-top: 4px; }
.sub-title::after { content: ""; flex: 1; height: 1px; background: var(--line); }
.empty-s { padding: 8px 0; }
.insight-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.insight { display: flex; flex-direction: column; gap: 10px; padding: 16px; border: 1px solid #e2d3b4; border-radius: var(--r-s); background: linear-gradient(180deg, #fdf9ef, #f8f2e4); min-width: 0; }
.ins-head { display: flex; align-items: center; gap: 14px; }
.ins-head h3 { font-size: 22px; margin-top: 4px; }
.ins-head small { font-size: 13px; font-family: var(--sans); letter-spacing: 0; }
.badge { display: inline-flex; padding: 0 6px; height: 22px; align-items: center; border-radius: 3px; font-family: var(--serif); font-size: 12px; }
.badge.ti { background: var(--ink-2); color: var(--gold-l); }
.badge.yong { background: var(--cinnabar); color: #fbf1e3; }
.cats { margin: 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px 12px; }
.cats div { min-width: 0; }
.cats dt { font-size: 12px; color: #8a7352; }
.cats dd { margin: 0; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; }
.orig { font-size: 15px; line-height: 1.85; color: #3a2e22; }
.src { display: inline-block; margin-right: 8px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 5px; font-family: var(--sans); vertical-align: 1px; }
.plain { padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain p { line-height: 1.85; font-size: 15px; }
.cites summary { cursor: pointer; font-size: 13px; color: var(--muted); }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
.el-x { color: inherit; }
@media (max-width: 860px) {
  .insight-grid { grid-template-columns: minmax(0, 1fr); }
  .tabs button { padding: 0 10px; font-size: 14px; }
}
</style>
