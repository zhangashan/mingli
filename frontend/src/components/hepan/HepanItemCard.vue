<script setup lang="ts">
import type { HepanItem } from '@/api/hepan'
import CitationCard from '@/components/report/CitationCard.vue'

defineProps<{ item: HepanItem; active: number | null }>()
const emit = defineEmits<{ pick: [index: number] }>()
</script>

<template>
  <article class="item">
    <header>
      <h3>{{ item.title }}</h3>
      <span v-if="!item.sourced" class="tag">仅列事实</span>
    </header>
    <ul class="facts">
      <li v-for="(f, i) in item.facts" :key="i">
        <button v-if="item.links[i]" type="button" class="fact-btn" :aria-pressed="active === i" title="在命盘中标出" @click="emit('pick', i)">{{ f }}</button>
        <template v-else>{{ f }}</template>
      </li>
    </ul>
    <template v-if="item.sourced">
      <p class="concl">{{ item.conclusion }}</p>
      <CitationCard v-for="(c, i) in item.citations" :key="i" :citation="c" />
      <p class="plain"><b>白话</b>{{ item.plainText }}</p>
      <p class="rid">规则编号：{{ item.ruleIds.join('、') }}</p>
    </template>
    <p v-else class="muted small">{{ item.note }}</p>
  </article>
</template>

<style scoped>
.item { display: flex; flex-direction: column; gap: 10px; padding: 16px 0; border-top: 1px solid var(--line); overflow-wrap: anywhere; }
.item:last-child { padding-bottom: 0; }
header { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
h3 { font-size: 16px; }
.facts { margin: 0; padding-left: 18px; color: var(--jade); }
.facts li { margin: 2px 0; }
.fact-btn { border: 0; background: none; padding: 1px 4px; margin-left: -4px; text-align: left; border-radius: 4px; border-bottom: 1px dashed currentColor; }
.fact-btn[aria-pressed='true'] { background: var(--cinnabar-bg); color: var(--cinnabar-d); border-bottom-color: transparent; }
.concl { font-weight: 500; }
.plain { color: #4d463e; }
.plain b { color: var(--gold); margin-right: 8px; font-size: 13px; }
.rid { font-size: 12px; color: var(--faint); }
</style>
