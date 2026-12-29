<script setup lang="ts">
import SaveFavoriteButton from '@/components/retention/SaveFavoriteButton.vue'
import { computed } from 'vue'
import type { Citation } from '@/api'

import { HIDDEN_QUOTE_TEXT, isModernSource, normalizeBookTitle } from '@/utils/bookTitle'

/** system 由调用处传入；书名匿名后靠它决定角标 */
const SYSTEM_SEAL = { meihua: '梅花', xiaoliuren: '六壬', sanming: '三命' } as const

const props = defineProps<{ citation: Citation; system?: keyof typeof SYSTEM_SEAL }>()
const title = computed(() => normalizeBookTitle(props.citation.book))
const hidden = computed(() => isModernSource(props.citation.book, props.citation.source))
const quote = computed(() => props.citation.quote ?? '')
const volume = computed(() => props.citation.volume?.trim() || '')
const seal = computed(() => {
  const book = title.value.name
  if (book.includes('穷通') || book.includes('栏江')) return '穷通'
  if (book.includes('阐微')) return '阐微'
  if (book.includes('渊海')) return '渊海'
  if (book.includes('滴天髓')) return title.value.note.includes('评注') ? '评注' : '原注'
  if (book.includes('真诠') || title.value.note.includes('评注')) return '评注'
  if (book.includes('小六壬')) return '六壬'
  if (book.includes('三命')) return '三命'
  if (book.includes('梅花')) return '梅花'
  if (props.system) return SYSTEM_SEAL[props.system]
  if (book.includes('六爻') || (props.citation.chapter ?? '').includes('六爻')) return '六爻'
  return '典'
})
const sealTone = computed(() => (seal.value === '原注' || seal.value === '穷通' ? 'jade' : seal.value === '阐微' || seal.value === '三命' || seal.value === '梅花' || seal.value === '六爻' ? 'gold' : seal.value === '渊海' ? 'ink' : ''))
const lines = computed(() => (props.citation.lineStart === props.citation.lineEnd ? `第 ${props.citation.lineStart} 行` : `第 ${props.citation.lineStart}–${props.citation.lineEnd} 行`))
</script>

<template>
  <figure class="cite">
    <span class="binding" aria-hidden="true"><i v-for="n in 4" :key="n" /></span>
    <figcaption>
      <span class="seal" :class="sealTone">{{ seal }}</span>
      <b v-if="hidden" class="serif hidden-quote">{{ HIDDEN_QUOTE_TEXT }}</b>
      <b v-else-if="title.text" class="serif">{{ title.text }}</b>
      <span v-if="volume" class="chapter volume">{{ volume }}</span>
      <span v-if="volume" class="dot" aria-hidden="true">·</span>
      <span class="chapter">{{ citation.chapter }}</span>
      <span v-if="citation.lineStart != null" class="lines">{{ lines }}</span>
      <SaveFavoriteButton v-if="!hidden && quote" kind="CLASSIC" :content="quote" :source-label="[title.text, citation.chapter].filter(Boolean).join(' · ')" />
    </figcaption>
    <blockquote v-if="!hidden && quote" class="serif">{{ quote }}</blockquote>
    <p v-if="citation.note" class="note">注：{{ citation.note }}</p>
  </figure>
</template>

<style scoped>
.cite { position: relative; margin: 0; padding: 12px 16px 12px 34px; background: linear-gradient(90deg, #f1e8d4, #f8f2e4 30%, #f6efdf);
  border: 1px solid #dccdb0; border-radius: 3px 6px 6px 3px; }
.binding { position: absolute; left: 0; top: 0; bottom: 0; width: 20px; border-right: 1px solid #d3c2a1; display: flex; flex-direction: column; justify-content: space-around; }
.binding i { height: 1px; background: #a88c5e; position: relative; }
.binding i::after { content: ""; position: absolute; right: 4px; top: -2px; width: 5px; height: 5px; border-radius: 50%; background: #8c7045; }
figcaption { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 8px; font-size: 13px; }
figcaption b { color: #5b3f1f; font-size: 14px; }
.chapter { color: #7a6446; }
.lines { margin-left: auto; color: #a08a68; font-size: 12px; }
blockquote { margin: 8px 0 0; font-size: 16px; line-height: 1.9; color: #3a2e22; letter-spacing: 0.04em; }
blockquote::before { content: "「"; color: var(--cinnabar); }
blockquote::after { content: "」"; color: var(--cinnabar); }
.dot { color: #a08a68; margin: 0 -4px; }
.note { margin-top: 6px; font-size: 12px; color: #8a7352; }
.seal.ink { border-color: var(--ink-3); color: var(--ink-3); box-shadow: inset 0 0 0 1.5px var(--card), inset 0 0 0 2.2px rgba(42, 39, 35, 0.3); }
</style>


