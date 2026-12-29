<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import LegalText from '@/components/legal/LegalText.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import { LEGAL_DOCS } from '@/legal/docs'
import { LEGAL_LINKS, type LegalKey } from '@/legal/links'

const route = useRoute()
const doc = computed(() => LEGAL_DOCS[route.name as LegalKey] ?? LEGAL_DOCS.terms)
const hasPending = computed(() => JSON.stringify(doc.value).includes('【待确认：'))
</script>

<template>
  <div class="page legal">
    <nav class="legal-nav" aria-label="协议与政策">
      <RouterLink v-for="l in LEGAL_LINKS" :key="l.key" :to="l.to" exact-active-class="on">{{ l.title }}</RouterLink>
    </nav>
    <article class="card scroll">
      <header class="doc-head">
        <span class="seal solid">{{ doc.seal }}</span>
        <h1>知微札记{{ doc.title }}</h1>
        <p class="muted small">生效日期：<LegalText :text="doc.effective" /></p>
        <CloudDivider />
      </header>
      <p v-if="hasPending" class="notice small" role="note">本文为草案，标有「待确认」的内容尚待核实补充。</p>
      <p v-for="(p, i) in doc.intro" :key="'i' + i" class="para"><LegalText :text="p" /></p>
      <section v-for="s in doc.sections" :key="s.title" class="sec">
        <h2>{{ s.title }}</h2>
        <p v-for="(p, i) in s.paras ?? []" :key="'p' + i" class="para"><LegalText :text="p" /></p>
        <ul v-if="s.items" class="items">
          <li v-for="(it, i) in s.items" :key="i"><LegalText :text="it" /></li>
        </ul>
      </section>
    </article>
  </div>
</template>

<style scoped>
.legal { max-width: 860px; }
.legal-nav { display: flex; justify-content: center; gap: 8px; flex-wrap: wrap; }
.legal-nav a { padding: 6px 18px; border-radius: 999px; border: 1px solid var(--line); font-family: var(--serif); color: var(--muted); background: var(--card); }
.legal-nav a.on { color: var(--cinnabar); border-color: rgba(166, 52, 41, 0.4); background: var(--cinnabar-bg); }
.scroll { padding: 40px 52px 48px; display: flex; flex-direction: column; gap: 14px; line-height: 1.95; overflow-wrap: anywhere; border-top: 3px solid var(--cinnabar); }
.doc-head { display: flex; flex-direction: column; align-items: center; gap: 10px; text-align: center; margin-bottom: 8px; }
.doc-head .cloud-divider { align-self: stretch; }
h1 { font-size: 28px; letter-spacing: 0.12em; }
.sec h2 { font-size: 19px; margin: 12px 0 8px; color: var(--cinnabar-d); }
.items { margin: 6px 0 0; padding-left: 1.4em; display: flex; flex-direction: column; gap: 6px; }
.items li::marker { color: var(--gold); }
@media (max-width: 860px) {
  .legal-nav a { display: inline-flex; align-items: center; min-height: 44px; padding: 0 14px; }
  .scroll { padding: 24px 18px 28px; font-size: 15px; }
  h1 { font-size: 22px; letter-spacing: 0.06em; }
}
</style>
