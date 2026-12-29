<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import type { XlrCite, XlrMeta } from '@/api'
import CitationCard from '@/components/report/CitationCard.vue'
import ConclusionCard from './ConclusionCard.vue'
import { EL_CLASS } from './xlr'

const props = defineProps<{ meta: XlrMeta; citations?: XlrCite[] }>()
const selected = defineModel<number>('selected', { required: true })
const tab = shallowRef<'palace' | 'cite' | 'rule'>('palace')
const p = computed(() => props.meta.palaces[selected.value] ?? props.meta.palaces[0])
const rows = computed(() => [
  ['掌上定位', p.value.palm], ['五行', p.value.elementLabel], ['阴阳', p.value.yinYang], ['方位', p.value.direction],
  ['四季', p.value.season], ['定数', p.value.numbers.join('、')], ['财数', String(p.value.wealthNumber)], ['颜色', p.value.color],
  ['年龄', p.value.age], ['相貌', p.value.appearance], ['病位', p.value.body], ['五行脏腑', p.value.organs],
])
// 原文不展示后，同一章节只保留一条出处
const cites = computed(() => [...new Map([...(props.citations ?? []), ...props.meta.palaceCitations].map((c) => [c.chapter, c])).values()])
</script>

<template>
  <section class="card">
    <div class="row head">
      <h2 class="card-title">六宫详参</h2>
      <span class="spacer" />
      <div class="seg" role="tablist">
        <button type="button" role="tab" :aria-selected="tab === 'palace'" @click="tab = 'palace'">宫位</button>
        <button type="button" role="tab" :aria-selected="tab === 'cite'" @click="tab = 'cite'">典籍依据</button>
        <button type="button" role="tab" :aria-selected="tab === 'rule'" @click="tab = 'rule'">排盘要领</button>
      </div>
    </div>
    <div v-if="tab === 'palace'">
      <div class="tabs">
        <button v-for="x in meta.palaces" :key="x.index" type="button" class="pt serif" :aria-pressed="x.index === p.index" @click="selected = x.index">
          {{ x.name }}<small :class="EL_CLASS[x.element]">{{ x.element }}</small>
        </button>
      </div>
      <dl class="attrs">
        <div v-for="[k, v] in rows" :key="k"><dt>{{ k }}</dt><dd>{{ v }}</dd></div>
      </dl>
      <div class="two">
        <ConclusionCard :c="p.meaning" compact />
        <ConclusionCard :c="p.character" compact />
      </div>
    </div>
    <div v-else-if="tab === 'cite'" class="stack">
      <CitationCard system="xiaoliuren" v-for="(c, i) in cites" :key="i" :citation="c" />
    </div>
    <div v-else class="stack">
      <ConclusionCard v-for="c in meta.principles" :key="c.title" :c="c" compact />
      <details class="notes"><summary>整理说明</summary><ul><li v-for="n in meta.notes" :key="n">{{ n }}</li></ul></details>
    </div>
  </section>
</template>

<style scoped>
.head { margin-bottom: 14px; }
.head .card-title { margin: 0; }
.tabs { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 8px; margin-bottom: 14px; }
.pt { border: 1px solid var(--line-2); background: #fffdf8; border-radius: 8px; padding: 8px 4px; font-size: 16px; display: flex; flex-direction: column; align-items: center; }
.pt small { font-size: 11px; font-family: var(--sans); }
.pt[aria-pressed="true"] { border-color: var(--cinnabar); background: #fbf1ea; color: var(--cinnabar); }
.attrs { margin: 0 0 14px; display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); border-top: 1px solid var(--line); border-left: 1px solid var(--line); }
.attrs div { display: flex; gap: 10px; padding: 8px 12px; border-right: 1px solid var(--line); border-bottom: 1px solid var(--line); font-size: 14px; }
dt { color: var(--muted); flex: none; width: 4.5em; }
dd { margin: 0; }
.two { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; align-items: start; }
.notes { font-size: 13px; color: var(--muted); }
.notes summary { cursor: pointer; }
@media (max-width: 860px) { .tabs { grid-template-columns: repeat(3, minmax(0, 1fr)); } .attrs, .two { grid-template-columns: minmax(0, 1fr); } }
</style>
