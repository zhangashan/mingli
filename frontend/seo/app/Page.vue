<script setup lang="ts">
import Glyph from './Glyph.vue'
import type { SeoPage } from './types'
defineProps<{ page: SeoPage }>()
</script>

<template>
  <nav class="crumbs" aria-label="面包屑">
    <ol>
      <li v-for="(c, i) in page.crumbs" :key="c.href">
        <a v-if="i < page.crumbs.length - 1" :href="c.href">{{ c.text }}</a>
        <span v-else aria-current="page">{{ c.text }}</span>
      </li>
    </ol>
  </nav>
  <article>
    <header class="hero">
      <Glyph v-if="page.glyph" :bits="page.glyph" />
      <div>
        <h1>{{ page.h1 }}</h1>
        <p class="lead">{{ page.lead }}</p>
      </div>
    </header>
    <dl v-if="page.facts.length" class="facts">
      <div v-for="f in page.facts" :key="f[0]"><dt>{{ f[0] }}</dt><dd>{{ f[1] }}</dd></div>
    </dl>
    <section v-for="s in page.sections" :key="s.h" class="card" :data-excerpt-section="s.excerpt ? '' : undefined">
      <h2>{{ s.h }}</h2>
      <blockquote v-if="s.quote">{{ s.quote }}</blockquote>
      <p v-for="(t, i) in s.paras" :key="i">{{ t }}</p>
      <ul v-if="s.list"><li v-for="t in s.list" :key="t">{{ t }}</li></ul>
      <dl v-if="s.dl" class="toc">
        <template v-for="(d, k) in s.dl" :key="k"><template v-if="s.excerpt && d[2] && d[2].length"><dt data-excerpt-slot="" :data-excerpt-id="d[3]"></dt><dd data-excerpt-slot="" :data-excerpt-id="d[3]"></dd></template><template v-else><dt>{{ d[0] }}</dt><dd>{{ d[1] }}</dd></template></template>
      </dl>
      <div v-if="s.table" class="scroll">
        <table>
          <thead><tr><th v-for="(h, i) in s.table.head" :key="i" scope="col">{{ h }}</th></tr></thead>
          <tbody><tr v-for="(r, i) in s.table.rows" :key="i"><td v-for="(c, k) in r" :key="k">{{ c }}</td></tr></tbody>
        </table>
      </div>
      <ul v-if="s.grid" class="grid">
        <li v-for="g in s.grid" :key="g.href">
          <a :href="g.href"><Glyph v-if="g.glyph" :bits="g.glyph" /><span>{{ g.text }}<small v-if="g.note">{{ g.note }}</small></span></a>
        </li>
      </ul>
      <ul v-if="s.cards" class="cards">
        <li v-for="g in s.cards" :key="g.href"><a :href="g.href"><strong>{{ g.text }}</strong><span>{{ g.note }}</span></a></li>
      </ul>
      <p v-if="s.src" class="src">{{ s.quote ? '出处：' : '' }}{{ s.src }}</p>
    </section>
  </article>
  <nav v-if="page.prev && page.next" class="pager" aria-label="上下篇">
    <a :href="page.prev.href" rel="prev">← {{ page.prev.text }}</a>
    <a :href="page.next.href" rel="next">{{ page.next.text }} →</a>
  </nav>
  <aside class="card related">
    <h2>相关阅读</h2>
    <ul class="tags">
      <li v-for="r in page.related" :key="r.href + (r.note ?? '')"><a :href="r.href"><small v-if="r.note">{{ r.note }}</small>{{ r.text }}</a></li>
    </ul>
  </aside>
  <div class="cta">
    <p>{{ page.cta.hint }}</p>
    <a :href="page.cta.href">{{ page.cta.label }}</a>
  </div>
</template>
