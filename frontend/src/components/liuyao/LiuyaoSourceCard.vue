<script setup lang="ts">
import { computed } from 'vue'
import type { LiuyaoConclusion } from '@/api'
import { HIDDEN_QUOTE_TEXT } from '@/utils/bookTitle'
import { DEFAULT_OCR_NOTICE, bookTitle, formatPage, hasPagedSource, isModernRule, sealOf } from './liuyao'

const { c } = defineProps<{ c: LiuyaoConclusion }>()
const book = computed(() => bookTitle(c))
const seal = computed(() => sealOf(c))
const page = computed(() => formatPage(c.page, c.pageType))
const hidden = computed(() => isModernRule(c))
const quote = computed(() => (hidden.value ? '' : (c.quote ?? '').trim() || (hasPagedSource(c) ? '' : c.text)))
</script>

<template>
  <figure class="ly-cite" :class="{ anonymous: seal.tone === 'anon' }">
    <span class="binding" aria-hidden="true"><i v-for="n in 4" :key="n" /></span>
    <figcaption>
      <span class="seal" :class="seal.tone">{{ seal.text }}</span>
      <b class="serif">{{ hidden ? HIDDEN_QUOTE_TEXT : book }}</b>
      <span v-if="c.lineage" class="lineage">{{ c.lineage }}</span>
      <span v-if="c.chapter" class="chapter">{{ c.chapter }}</span>
      <span v-if="page" class="page-no">{{ page }}</span>
    </figcaption>
    <template v-if="quote">
      <span class="q-label">{{ c.ocr ? 'OCR 原文' : '原文摘录' }}</span>
      <blockquote class="serif">{{ quote }}</blockquote>
    </template>
    <p v-if="c.ocr && !hidden" class="ocr">{{ c.ocrNotice || DEFAULT_OCR_NOTICE }}</p>
  </figure>
</template>

<style scoped>
.ly-cite { position: relative; margin: 0; padding: 12px 16px 12px 34px; min-width: 0; background: linear-gradient(90deg, #f1e8d4, #f8f2e4 30%, #f6efdf);
  border: 1px solid #dccdb0; border-radius: 3px 6px 6px 3px; overflow-wrap: anywhere; }
.binding { position: absolute; left: 0; top: 0; bottom: 0; width: 20px; border-right: 1px solid #d3c2a1; display: flex; flex-direction: column; justify-content: space-around; }
.binding i { height: 1px; background: #a88c5e; position: relative; }
.binding i::after { content: ""; position: absolute; right: 4px; top: -2px; width: 5px; height: 5px; border-radius: 50%; background: #8c7045; }
figcaption { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 8px; font-size: 13px; }
figcaption b { color: #5b3f1f; font-size: 14px; }
.lineage, .chapter { color: #7a6446; }
.page-no { margin-left: auto; color: #8a7352; font-size: 12px; white-space: nowrap; }
.q-label { display: block; margin-top: 8px; font-size: 11px; letter-spacing: 0.08em; color: #8a7352; }
blockquote { margin: 2px 0 0; font-size: 15px; line-height: 1.9; color: #3a2e22; letter-spacing: 0.04em; }
blockquote::before { content: "「"; color: var(--cinnabar); }
blockquote::after { content: "」"; color: var(--cinnabar); }
.ocr { margin-top: 6px; font-size: 12px; color: #8a7352; border-top: 1px dashed #d3c2a1; padding-top: 6px; }
.ly-cite.anonymous { background: linear-gradient(90deg, #ecebe4, #f6f5ef 30%, #f4f2eb); border-color: #d4d0c3; }
.seal.anon { border-color: #8a8172; color: #6f675a; box-shadow: inset 0 0 0 1.5px var(--card), inset 0 0 0 2.2px rgba(122, 112, 100, 0.3); }
.seal.ink { border-color: var(--ink-3); color: var(--ink-3); box-shadow: inset 0 0 0 1.5px var(--card), inset 0 0 0 2.2px rgba(42, 39, 35, 0.3); }
</style>
