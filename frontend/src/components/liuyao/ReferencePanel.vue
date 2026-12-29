<script setup lang="ts">
import { computed, shallowRef, useTemplateRef, watch } from 'vue'
import type { LiuyaoReference } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import Pager from '@/components/profile/Pager.vue'
import { isModernSource } from '@/utils/bookTitle'
import { referenceGroups, sourceLine, type RefItem } from './liuyao'

const props = defineProps<{ reference: LiuyaoReference | null; ruleTitles?: Map<string, string> }>()
const groups = computed(() => referenceGroups(props.reference, props.ruleTitles).filter((g) => g.items.length))
const PAGE_SIZE = 10
const page = shallowRef(1)
const category = shallowRef('')
const tools = useTemplateRef<HTMLElement>('tools')
const active = shallowRef('liushen')
const current = computed(() => groups.value.find((g) => g.key === active.value) ?? groups.value[0])
const query = shallowRef('')
const sub = shallowRef('')
watch(active, () => { query.value = ''; sub.value = '' })
watch([active, sub], () => { category.value = '' })
watch([active, sub, category, query], () => { page.value = 1 })

const subGroups = computed(() => {
  const items = current.value?.items ?? []
  const names: string[] = []
  for (const it of items) {
    const g = it.group || '其他'
    if (!names.includes(g)) names.push(g)
  }
  return names
})
const inGroup = computed(() => {
  const items = current.value?.items ?? []
  return current.value?.grouped && sub.value ? items.filter((it) => (it.group || '其他') === sub.value) : items
})
const categories = computed(() => {
  if (!current.value?.categorized) return []
  const n = new Map<string, number>()
  for (const it of inGroup.value) if (it.category) n.set(it.category, (n.get(it.category) ?? 0) + 1)
  return [...n].map(([name, count]) => ({ name, count })).sort((a, b) => b.count - a.count)
})
const visible = computed(() => {
  let items = inGroup.value
  if (category.value) items = items.filter((it) => it.category === category.value)
  const words = query.value.trim().toLowerCase().split(/\s+/).filter(Boolean)
  if (words.length) {
    items = items.filter((it: RefItem) => {
      const hay = [it.title, it.text, it.plainText, it.group ?? '', it.source, ...it.meta].join(' ').toLowerCase()
      return words.every((w) => hay.includes(w))
    })
  }
  return items
})
const shown = computed(() => (current.value?.paged ? visible.value.slice((page.value - 1) * PAGE_SIZE, page.value * PAGE_SIZE) : visible.value))
function goPage(p: number) {
  page.value = p
  tools.value?.scrollIntoView({ block: 'start' })
}
</script>

<template>
  <details class="card ref">
    <summary>
      <Icon name="chevron" :size="15" class="chev" />
      <span class="serif ref-title">六爻类象速查</span>
      <span class="muted small">六神临六亲 · 爻位 · 地支 · 五行行业 · 取数 · 卦身 · 六十四卦 · 方法参考<template v-if="reference?.conflicts?.length"> · 诸家分歧</template></span>
    </summary>
    <div class="ref-body">
      <p v-if="!groups.length" class="muted">类象速查资料暂未能加载。</p>
      <template v-else>
        <div class="seg wrap" role="tablist" aria-label="速查分类">
          <button v-for="g in groups" :key="g.key" type="button" role="tab" :aria-selected="current?.key === g.key" @click="active = g.key">{{ g.label }}<small>{{ g.items.length }}</small></button>
        </div>
        <div v-if="current?.searchable || current?.grouped" ref="tools" class="ref-tools">
          <div v-if="current?.searchable" class="ref-search">
            <input v-model="query" class="input" type="search" :placeholder="'在「' + current.label + '」中检索'" aria-label="检索速查条目" />
            <select v-if="current.categorized" v-model="category" class="select" aria-label="按类别筛选">
              <option value="">全部类别（{{ categories.length }} 类）</option>
              <option v-for="k in categories" :key="k.name" :value="k.name">{{ k.name }}（{{ k.count }}）</option>
            </select>
          </div>
          <div v-if="current?.grouped" class="seg wrap" role="tablist" aria-label="分组">
            <button type="button" role="tab" :aria-selected="sub === ''" @click="sub = ''">全部</button>
            <button v-for="g in subGroups" :key="g" type="button" role="tab" :aria-selected="sub === g" @click="sub = g">{{ g }}</button>
          </div>
        </div>
        <p v-if="current?.paged && visible.length" class="muted small ref-count">共 {{ visible.length }} 条，每页 {{ PAGE_SIZE }} 条</p>
        <p v-if="current?.key === 'conflicts'" class="muted small">各家体系说法不一之处，相关条文列入「另说」，并列以供对照。</p>
        <p v-if="!visible.length" class="muted">没有符合条件的条目。</p>
        <div class="ref-grid">
          <article v-for="(it, i) in shown" :key="it.id ?? i" class="ref-item">
            <header><b class="serif">{{ it.title }}</b></header>
            <p v-if="it.meta.length" class="meta"><span v-for="(m, mi) in it.meta" :key="mi" class="tag">{{ m }}</span></p>
            <p v-if="it.text" class="orig serif"><span class="src">{{ it.label ?? (isModernSource(it.source) ? '要义' : '古文') }}</span>{{ it.text }}</p>
            <p v-if="it.plainText && !(isModernSource(it.source) && it.plainText === it.text)" class="plain"><span class="plain-label">{{ it.links ? '分歧' : '白话' }}</span>{{ it.plainText }}</p>
            <p v-if="it.source" class="muted small">出处：{{ sourceLine(it.source) }}</p>
            <ul v-if="it.links?.length" class="links" aria-label="关联条文"><li v-for="l in it.links" :key="l.key" class="tag">{{ l.title }}</li></ul>
          </article>
        </div>
        <Pager v-if="current?.paged" :model-value="page" :total="visible.length" :size="PAGE_SIZE" @update:model-value="goPage" />
      </template>
    </div>
  </details>
</template>

<style scoped>
.ref { padding: 0; }
.ref > summary { cursor: pointer; list-style: none; display: flex; align-items: center; gap: 10px; min-height: 56px; padding: 0 20px; flex-wrap: wrap; }
.ref > summary::-webkit-details-marker { display: none; }
.chev { transition: transform 0.2s; color: var(--gold); }
.ref[open] .chev { transform: rotate(90deg); }
.ref-title { font-size: 18px; }
.ref-body { padding: 0 20px 20px; display: flex; flex-direction: column; gap: 14px; }
.seg.wrap { flex-wrap: wrap; align-self: flex-start; }
.seg.wrap button { min-height: 40px; flex: none; }
.seg small { margin-left: 4px; color: var(--faint); font-size: 11px; }
.ref-tools { display: flex; flex-direction: column; gap: 8px; }
.ref-tools { scroll-margin-top: 90px; }
.ref-search { display: flex; gap: 8px; flex-wrap: wrap; }
.ref-tools .input { max-width: 360px; flex: 1 1 220px; }
.ref-tools .select { max-width: 240px; flex: 1 1 180px; }
.meta .tag { white-space: normal; }
.links { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 4px 10px; font-size: 12px; color: #7a6446; }
.links .tag { white-space: normal; }
.ref-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.ref-item { border: 1px solid var(--line); border-radius: var(--r-s); padding: 12px 14px; background: #fdfaf3; display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.ref-item b { font-size: 16px; color: #5b3f1f; }
.meta { display: flex; flex-wrap: wrap; gap: 4px; }
.orig { font-size: 14px; line-height: 1.8; color: #3a2e22; overflow-wrap: anywhere; }
.src { display: inline-block; margin-right: 6px; font-size: 11px; color: #8f6a33; border: 1px solid var(--gold-l); border-radius: 3px; padding: 0 5px; font-family: var(--sans); }
.plain { font-size: 14px; line-height: 1.8; color: #3b3630; overflow-wrap: anywhere; }
.plain-label { display: inline-block; margin-right: 6px; font-size: 11px; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 5px; }
@media (max-width: 860px) { .ref-tools { display: flex; flex-direction: column; gap: 8px; }
.ref-tools .input, .ref-tools .select { max-width: none; }
.ref-grid { grid-template-columns: minmax(0, 1fr); } .ref > summary { padding: 10px 16px; } .ref-body { padding: 0 16px 16px; } }
</style>
