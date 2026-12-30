<script setup lang="ts">
import { computed, nextTick, watch } from 'vue'
import type { ZiweiChart, ZiweiPalaceReading, ZiweiReadingItem } from '@/api/ziwei'
import CitationCard from '@/components/report/CitationCard.vue'
import { formatBookTitle, formatSourceText } from '@/utils/bookTitle'

const props = defineProps<{ chart: ZiweiChart; selected: number | null }>()

const POL: Record<string, string> = { POSITIVE: '吉', NEUTRAL: '平', NEGATIVE: '阻', CAUTION: '慎' }

const palaceGroups = computed(() => props.chart.palaceReadings.filter((g) => g.items.length))
const hasAny = computed(() =>
  props.chart.mingCore.length > 0 || palaceGroups.value.length > 0 || props.chart.patterns.length > 0 || props.chart.topics.some((t) => t.items.length),
)

function focused(g: ZiweiPalaceReading) {
  return props.selected != null && g.palaceIndex === props.selected
}

function sourceLabel(item: ZiweiReadingItem) {
  const c = item.citations[0]
  if (!c) return ''
  return formatSourceText(c.source) || formatBookTitle(c.book)
}

watch(() => props.selected, async (idx) => {
  if (idx == null) return
  await nextTick()
  const el = document.getElementById('ziwei-palace-reading-' + idx)
  el?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
})
</script>

<template>
  <section v-if="hasAny" class="readings">
    <section v-if="chart.mingCore.length" class="group">
      <h3 class="sec-title">命宫核心</h3>
      <article v-for="(c, i) in chart.mingCore" :key="'ming' + i" class="card concl" :class="c.polarity ? 'p-' + c.polarity : ''">
        <header class="row ch">
          <span v-if="c.polarity" class="pol serif">{{ POL[c.polarity] }}</span>
          <h4>{{ c.title || '命宫' }}</h4>
          <span class="spacer" />
          <span v-for="t in c.tags" :key="t" class="tag">{{ t }}</span>
        </header>
        <p v-if="c.text" class="text serif">{{ c.text }}</p>
        <div v-if="c.plainText && c.plainText !== c.text" class="plain"><span class="plain-label">白话解读</span><p>{{ c.plainText }}</p></div>
        <details v-if="c.citations.length" class="cites">
          <summary>典籍依据<template v-if="sourceLabel(c)"> · {{ sourceLabel(c) }}</template></summary>
          <div class="list"><CitationCard v-for="(ci, k) in c.citations" :key="k" :citation="ci" /></div>
        </details>
      </article>
    </section>

    <section v-if="palaceGroups.length" class="group">
      <h3 class="sec-title">十二宫星曜断语</h3>
      <article
        v-for="(g, gi) in palaceGroups"
        :id="g.palaceIndex != null ? 'ziwei-palace-reading-' + g.palaceIndex : undefined"
        :key="'pg' + gi"
        class="palace-block"
        :class="{ on: focused(g) }"
      >
        <h4 class="serif palace-name">{{ g.palaceName || '宫位' }}</h4>
        <article v-for="(c, i) in g.items" :key="i" class="card concl" :class="c.polarity ? 'p-' + c.polarity : ''">
          <header class="row ch">
            <span v-if="c.polarity" class="pol serif">{{ POL[c.polarity] }}</span>
            <h4>{{ c.title || g.palaceName }}</h4>
            <span class="spacer" />
            <span v-for="t in c.tags" :key="t" class="tag">{{ t }}</span>
          </header>
          <p v-if="c.text" class="text serif">{{ c.text }}</p>
          <div v-if="c.plainText && c.plainText !== c.text" class="plain"><span class="plain-label">白话解读</span><p>{{ c.plainText }}</p></div>
          <details v-if="c.citations.length" class="cites">
            <summary>典籍依据<template v-if="sourceLabel(c)"> · {{ sourceLabel(c) }}</template></summary>
            <div class="list"><CitationCard v-for="(ci, k) in c.citations" :key="k" :citation="ci" /></div>
          </details>
        </article>
      </article>
    </section>

    <section v-if="chart.patterns.length" class="group">
      <h3 class="sec-title">格局</h3>
      <article v-for="(c, i) in chart.patterns" :key="'pt' + i" class="card concl" :class="c.polarity ? 'p-' + c.polarity : ''">
        <header class="row ch">
          <span v-if="c.polarity" class="pol serif">{{ POL[c.polarity] }}</span>
          <h4>{{ c.title || '格局' }}</h4>
          <span class="spacer" />
          <span v-for="t in c.tags" :key="t" class="tag">{{ t }}</span>
        </header>
        <p v-if="c.text" class="text serif">{{ c.text }}</p>
        <div v-if="c.plainText && c.plainText !== c.text" class="plain"><span class="plain-label">白话解读</span><p>{{ c.plainText }}</p></div>
        <details v-if="c.citations.length" class="cites">
          <summary>典籍依据<template v-if="sourceLabel(c)"> · {{ sourceLabel(c) }}</template></summary>
          <div class="list"><CitationCard v-for="(ci, k) in c.citations" :key="k" :citation="ci" /></div>
        </details>
      </article>
    </section>

    <section v-for="topic in chart.topics.filter((t) => t.items.length)" :key="topic.key" class="group">
      <h3 class="sec-title">{{ topic.title }}</h3>
      <article v-for="(c, i) in topic.items" :key="topic.key + i" class="card concl" :class="c.polarity ? 'p-' + c.polarity : ''">
        <header class="row ch">
          <span v-if="c.polarity" class="pol serif">{{ POL[c.polarity] }}</span>
          <h4>{{ c.title || topic.title }}</h4>
          <span class="spacer" />
          <span v-for="t in c.tags" :key="t" class="tag">{{ t }}</span>
        </header>
        <p v-if="c.text" class="text serif">{{ c.text }}</p>
        <div v-if="c.plainText && c.plainText !== c.text" class="plain"><span class="plain-label">白话解读</span><p>{{ c.plainText }}</p></div>
        <details v-if="c.citations.length" class="cites">
          <summary>典籍依据<template v-if="sourceLabel(c)"> · {{ sourceLabel(c) }}</template></summary>
          <div class="list"><CitationCard v-for="(ci, k) in c.citations" :key="k" :citation="ci" /></div>
        </details>
      </article>
    </section>
  </section>
</template>

<style scoped>
.readings { display: flex; flex-direction: column; gap: 20px; }
.group { display: flex; flex-direction: column; gap: 12px; }
.sec-title { display: flex; align-items: center; gap: 12px; font-size: 17px; color: #5b4a35; font-family: var(--serif); font-weight: 600; }
.sec-title::after { content: ""; flex: 1; height: 1px; background: var(--line); }
.palace-block { display: flex; flex-direction: column; gap: 10px; padding: 4px; border-radius: var(--r); scroll-margin-top: 76px; }
.palace-block.on { background: rgba(166, 52, 41, 0.05); outline: 1px solid rgba(166, 52, 41, 0.28); }
.palace-name { font-size: 15px; color: #5b4a35; padding: 0 4px; }
.concl { border-left: 3px solid var(--line-2); padding: 16px 20px; }
.p-POSITIVE { border-left-color: var(--jade); --pc: var(--jade); }
.p-NEUTRAL { border-left-color: var(--gold); --pc: #8f6a33; }
.p-NEGATIVE { border-left-color: var(--cinnabar); --pc: var(--cinnabar); }
.p-CAUTION { border-left-color: #c0712c; --pc: #b0642a; }
.ch { gap: 8px; }
.pol { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 4px; background: var(--pc, var(--gold)); color: #fff8ec; font-size: 14px; flex: none; }
h4 { font-size: 16px; }
.text { margin: 10px 0 12px; line-height: 1.85; color: #3a2e22; }
.plain { margin: -2px 0 10px; padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain p { line-height: 1.85; }
.cites summary { cursor: pointer; font-size: 13px; color: var(--muted); padding: 2px 0; user-select: none; }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
@media (max-width: 860px) {
  .concl { padding: 12px 14px; }
  .readings { gap: 14px; }
}
</style>
