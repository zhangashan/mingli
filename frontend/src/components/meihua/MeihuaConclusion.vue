<script setup lang="ts">
import { computed } from 'vue'
import type { MeihuaConclusion } from '@/api'
import CitationCard from '@/components/report/CitationCard.vue'
import { levelGlyph, levelTone, toCitation } from './meihua'

const props = defineProps<{ c: MeihuaConclusion }>()
const cites = computed(() => (props.c.citations ?? []).map(toCitation))
</script>

<template>
  <article class="card concl" :class="'p-' + levelTone(c)">
    <header class="row ch">
      <span class="pol serif">{{ levelGlyph(c) }}</span>
      <h4>{{ c.title }}</h4>
      <span class="spacer" />
      <span v-for="t in c.tags ?? []" :key="t" class="tag">{{ t }}</span>
    </header>
    <p class="text serif"><span class="src">古文原典</span>{{ c.text }}</p>
    <div v-if="c.plainText" class="plain">
      <span class="plain-label">白话解读</span>
      <p class="plain-text">{{ c.plainText }}</p>
    </div>
    <details v-if="cites.length" class="cites">
      <summary>典籍出处 · {{ cites.length }} 处</summary>
      <div class="list"><CitationCard system="meihua" v-for="(ci, i) in cites" :key="i" :citation="ci" /></div>
    </details>
  </article>
</template>

<style scoped>
.concl { border-left: 3px solid var(--line-2); padding: 16px 20px; }
.p-POSITIVE { border-left-color: var(--jade); --pc: var(--jade); }
.p-NEUTRAL { border-left-color: var(--gold); --pc: #8f6a33; }
.p-NEGATIVE { border-left-color: var(--cinnabar); --pc: var(--cinnabar); }
.p-CAUTION { border-left-color: #c0712c; --pc: #b0642a; }
.ch { gap: 8px; }
.pol { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 4px; background: var(--pc); color: #fff8ec; font-size: 14px; flex: none; }
h4 { font-size: 16px; overflow-wrap: anywhere; }
.text { margin: 10px 0 12px; line-height: 1.9; color: #3a2e22; font-size: 16px; overflow-wrap: anywhere; }
.src { display: inline-block; margin-right: 8px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 5px; line-height: 1.6; vertical-align: 2px; font-family: var(--sans); }
.plain { margin: -2px 0 10px; padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain-text { font-size: 15px; line-height: 1.85; color: #3b3630; overflow-wrap: anywhere; }
.cites summary { cursor: pointer; font-size: 13px; color: var(--muted); padding: 2px 0; user-select: none; min-height: 28px; }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
@media (max-width: 520px) { .concl { padding: 14px 14px; } }
</style>
