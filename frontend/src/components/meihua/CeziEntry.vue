<script setup lang="ts">
import { computed } from 'vue'
import type { CeziEntry } from '@/api/cezi'
import { LEVEL_TEXT } from './meihua'

const { entry, nested = false } = defineProps<{ entry: CeziEntry; nested?: boolean }>()
const tone = computed(() => (entry.level === 'GOOD' ? 'pos' : entry.level === 'CAUTION' ? 'cau' : 'neu'))
const cites = computed(() => entry.citations.map((c) => {
  const chapter = c.chapter && !c.chapter.split('·').includes(c.volume ?? '') ? c.chapter : ''
  return { ...c, from: [c.book, c.volume, chapter && '「' + chapter + '」'].filter(Boolean).join(' ') }
}))
</script>

<template>
  <article class="entry" :class="[tone, nested ? 'nested' : 'card']">
    <header class="row head">
      <span class="lv serif">{{ LEVEL_TEXT[entry.level] ?? '参' }}</span>
      <span v-if="entry.glyph" class="seal">{{ entry.glyph }}</span>
      <h4>{{ entry.title }}</h4>
      <span class="spacer" />
      <span v-if="entry.category" class="tag">{{ entry.category }}</span>
    </header>
    <p v-if="entry.basis" class="basis">取法：{{ entry.basis }}</p>
    <template v-for="(c, i) in cites" :key="i">
      <p v-if="c.quote" class="quote serif"><span class="src">古文原典</span>{{ c.quote }}</p>
    </template>
    <div class="plain">
      <span class="plain-label">白话解读</span>
      <p>{{ entry.plainText }}</p>
    </div>
    <p v-for="(c, i) in cites" :key="'f' + i" class="from">出处：{{ c.from }}<template v-if="c.note">（{{ c.note }}）</template></p>
  </article>
</template>

<style scoped>
.entry { --pc: #8f6a33; border-left: 3px solid var(--gold); padding: 16px 20px; }
.nested { border: 1px solid var(--line); border-left: 3px solid var(--gold); border-radius: var(--r-s); background: #fffdf8; padding: 12px 14px; }
.entry.pos { border-left-color: var(--jade); --pc: var(--jade); }
.entry.cau { border-left-color: #c0712c; --pc: #b0642a; }
.head { gap: 8px; }
.lv { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 4px; background: var(--pc); color: #fff8ec; font-size: 14px; flex: none; }
h4 { font-size: 16px; overflow-wrap: anywhere; }
.basis { margin-top: 6px; font-size: 13px; color: var(--muted); }
.quote { margin: 10px 0 4px; line-height: 1.9; color: #3a2e22; font-size: 16px; overflow-wrap: anywhere; }
.src { display: inline-block; margin-right: 8px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 5px; line-height: 1.6; vertical-align: 2px; font-family: var(--sans); }
.plain { margin: 10px 0 8px; padding: 9px 14px 10px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 4px; }
.plain p { font-size: 15px; line-height: 1.85; color: #3b3630; overflow-wrap: anywhere; }
.from { font-size: 12px; color: var(--muted); overflow-wrap: anywhere; }
@media (max-width: 520px) { .entry { padding: 12px; } .nested { padding: 10px; } .plain { padding: 8px 10px; } }
</style>
