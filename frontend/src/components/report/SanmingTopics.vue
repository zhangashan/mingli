<script setup lang="ts">
import { computed } from 'vue'
import type { Report, SanmingConclusion as SC, SanmingTopicsSection } from '@/api'
import SanmingConclusion from './SanmingConclusion.vue'

const props = defineProps<{ report: Report }>()

function listOf(v: SanmingTopicsSection | SC[] | null | undefined): SC[] {
  if (!v) return []
  if (Array.isArray(v)) return v
  return Array.isArray(v.conclusions) ? v.conclusions : []
}

/** 兼容 sanming_topics / sanmingTopics，以及后端把分区放进 sections（key 为 sanming_topics）的情况 */
const conclusions = computed<SC[]>(() => {
  const direct = listOf(props.report.sanming_topics ?? props.report.sanmingTopics)
  if (direct.length) return direct
  const sec = props.report.sections?.find((s) => s.key === 'sanming_topics' || s.key === 'sanmingTopics')
  return (sec?.conclusions as SC[] | undefined) ?? []
})
const main = computed(() => conclusions.value.filter((c) => c.alternative !== true))
const alternatives = computed(() => conclusions.value.filter((c) => c.alternative === true))
/** 另说对应的子平结论标题（若仍在本报告中） */
function baseTitle(c: SC): string {
  if (!c.alternativeOf) return ''
  for (const s of props.report.sections ?? []) {
    const hit = s.conclusions.find((x) => x.ruleId === c.alternativeOf)
    if (hit) return hit.title
  }
  return ''
}
const title = computed(() => {
  const sec = props.report.sections?.find((s) => s.key === 'sanming_topics' || s.key === 'sanmingTopics')
  const v = props.report.sanming_topics ?? props.report.sanmingTopics
  return (v && !Array.isArray(v) && v.title) || sec?.title || '《三命通会》专题增强'
})
const notices = computed(() => {
  const v = props.report.sanming_topics ?? props.report.sanmingTopics
  return v && !Array.isArray(v) ? v.notices ?? [] : []
})
</script>

<template>
  <section v-if="conclusions.length" class="sm-topics" aria-label="三命通会专题增强">
    <h3 class="sec-title"><span class="seal gold">三命</span><span>{{ title }}</span><small>{{ conclusions.length }} 条</small></h3>
    <SanmingConclusion v-for="c in main" :key="c.ruleId" :conclusion="c" />
    <details v-if="alternatives.length" class="alt">
      <summary>
        <span class="seal gold">另说</span>
        <span class="serif">古法另说（与子平正格口径有异）</span>
        <small>{{ alternatives.length }} 条</small>
      </summary>
      <div class="alt-list">
        <div v-for="c in alternatives" :key="c.ruleId" class="alt-item">
          <p v-if="baseTitle(c)" class="muted small alt-of">对应子平结论：{{ baseTitle(c) }}</p>
          <SanmingConclusion :conclusion="c" />
        </div>
      </div>
    </details>
    <p v-for="n in notices" :key="n" class="notice">{{ n }}</p>
    <p class="muted small foot">以上为《三命通会》古法文献参考，与子平正格结论可能存在口径差异</p>
  </section>
</template>

<style scoped>
.sm-topics { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
.sec-title { display: flex; align-items: center; gap: 10px; font-size: 17px; color: #5b4a35; }
.sec-title::after { content: ""; flex: 1; height: 1px; background: var(--line); }
.sec-title small { font-size: 12px; color: #8a7352; font-weight: 400; order: 3; }
.alt { border: 1px dashed #d8c7a6; border-radius: 8px; background: #fbf8f0; padding: 4px 12px; }
.alt summary { cursor: pointer; display: flex; align-items: center; gap: 8px; min-height: 40px; color: #6f5226; user-select: none; }
.alt summary small { margin-left: auto; font-size: 12px; color: #8a7352; }
.alt-list { display: flex; flex-direction: column; gap: 12px; padding: 6px 0 10px; }
.alt-item { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.alt-of { margin: 0; }
.foot { margin: 0; text-align: center; line-height: 1.7; }
</style>
