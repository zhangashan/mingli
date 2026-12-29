<script setup lang="ts">
import type { SanmingConclusion } from '@/api'
import { LEVEL_TEXT, POLARITY_TEXT } from '@/utils/bazi'
import CitationCard from './CitationCard.vue'

defineProps<{ conclusion: SanmingConclusion; badge?: string }>()

const plainOf = (c: SanmingConclusion) => c.plainText?.trim() || ''
</script>

<template>
  <div class="card concl" :class="'p-' + conclusion.polarity">
    <div class="row ch">
      <span class="pol serif" :title="POLARITY_TEXT[conclusion.polarity]">{{ POLARITY_TEXT[conclusion.polarity] }}</span>
      <h4>{{ conclusion.title }}</h4>
      <span v-if="conclusion.level" class="tag" :class="'lv-' + conclusion.level">{{ LEVEL_TEXT[conclusion.level] }}</span>
      <span v-if="badge" class="seal gold">{{ badge }}</span>
      <span class="spacer" />
      <span v-for="t in conclusion.tags" :key="t" class="tag">{{ t }}</span>
    </div>
    <div class="classical">
      <span class="cl-label">古文断语</span>
      <p class="text serif">{{ conclusion.text }}</p>
    </div>
    <div v-if="plainOf(conclusion)" class="plain">
      <span class="plain-label">白话解读</span>
      <p class="plain-text">{{ plainOf(conclusion) }}</p>
    </div>
    <details v-if="conclusion.citations?.length" open class="cites">
      <summary>典籍依据 · {{ conclusion.citations.length }} 条</summary>
      <div class="list"><CitationCard system="sanming" v-for="(ci, i) in conclusion.citations" :key="i" :citation="ci" /></div>
    </details>
  </div>
</template>

<style scoped>
.concl { border-left: 3px solid var(--line-2); min-width: 0; }
.p-POSITIVE { border-left-color: var(--jade); --pc: var(--jade); }
.p-NEUTRAL { border-left-color: var(--gold); --pc: #8f6a33; }
.p-NEGATIVE { border-left-color: var(--cinnabar); --pc: var(--cinnabar); }
.p-CAUTION { border-left-color: #c0712c; --pc: #b0642a; }
.ch { gap: 8px; }
.pol { width: 26px; height: 26px; flex: none; display: grid; place-items: center; border-radius: 4px; background: var(--pc, var(--muted)); color: #fff8ec; font-size: 14px; }
h4 { font-size: 17px; overflow-wrap: anywhere; }
.classical { margin: 10px 0 12px; }
.cl-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: #6f5226; background: var(--gold-bg); border: 1px solid #e0c99a; border-radius: 3px; padding: 0 7px; margin-bottom: 4px; }
.text { margin: 0; font-size: 16px; line-height: 1.9; letter-spacing: 0.03em; color: #3a2e22; overflow-wrap: anywhere; }
.plain { margin: 0 0 12px; padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 6px 6px 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain-text { margin: 0; font-size: 15px; line-height: 1.85; color: #3b3630; overflow-wrap: anywhere; word-break: break-word; }
.cites summary { cursor: pointer; font-size: 13px; color: var(--muted); padding: 4px 0; user-select: none; }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
@media (max-width: 860px) { .plain { padding: 9px 12px 10px; } .plain-text { font-size: 14.5px; } .cites summary { min-height: 44px; display: flex; align-items: center; } .ch .spacer { display: none; } }
</style>
