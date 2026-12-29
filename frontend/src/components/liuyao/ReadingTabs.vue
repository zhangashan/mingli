<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import type { LiuyaoResult } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import { ZHU_SCHOOL_LABEL } from './liuyao'
import LiuyaoConclusion from './LiuyaoConclusion.vue'
import type { LiuyaoConclusion as Conclusion } from '@/api'

const props = defineProps<{ result: LiuyaoResult }>()
type Tab = 'wangshuai' | 'dongbian' | 'topic' | 'yingqi' | 'advanced' | 'xiang'
const tab = shallowRef<Tab>('wangshuai')
const TABS: { id: Tab; label: string }[] = [
  { id: 'wangshuai', label: '用神与旺衰' },
  { id: 'dongbian', label: '动变分析' },
  { id: 'topic', label: '专题断语' },
  { id: 'yingqi', label: '应期参考' },
  { id: 'advanced', label: '高层要诀' },
  { id: 'xiang', label: '类象取象' },
]

const s = computed(() => props.result.sections)
const currentTitle = computed(() => {
  switch (tab.value) {
    case 'dongbian': return '动变分析'
    case 'topic': return '专题断语 · ' + props.result.topicTitle
    case 'yingqi': return '应期参考'
    case 'advanced': return '高层要诀'
    case 'xiang': return '类象取象'
    default: return '用神与旺衰'
  }
})
const current = computed<Conclusion[]>(() => {
  switch (tab.value) {
    case 'dongbian': return s.value.dongbian
    case 'topic': return s.value.topicReadings
    case 'yingqi': return s.value.yingqi
    case 'advanced': return s.value.advanced
    case 'xiang': return s.value.xiangInsights
    default: return s.value.wangshuai
  }
})
const alternatives = computed(() => s.value.alternatives)
const altTitle = computed(() => props.result.school === 'ZHU_CHENBIN' ? '另说（通行口径）' : '另说（' + ZHU_SCHOOL_LABEL + '等口径差异）')
</script>

<template>
  <section class="card readings" aria-labelledby="ly-read-title">
    <h2 id="ly-read-title" class="card-title">研习解读<span class="spacer" /><span class="seal">六爻</span></h2>
    <div class="tabs" role="tablist" aria-label="解读维度">
      <button v-for="t in TABS" :id="'ly-tab-' + t.id" :key="t.id" type="button" role="tab" :aria-selected="tab === t.id" :aria-controls="'ly-panel-' + t.id" @click="tab = t.id">{{ t.label }}</button>
    </div>

    <div :id="'ly-panel-' + tab" class="panel" role="tabpanel" :aria-labelledby="'ly-tab-' + tab">
      <h3 class="sub-title serif">{{ currentTitle }}</h3>
      <LiuyaoConclusion v-for="c in current" :key="c.ruleId" :c="c" />
      <p v-if="!current.length" class="muted empty-s">本卦在此维度暂无命中条文。</p>
    </div>

    <details class="alts">
      <summary>
        <Icon name="chevron" :size="15" class="chev" />
        <span>{{ altTitle }}</span>
        <span class="tag">{{ alternatives.length }} 条</span>
      </summary>
      <div class="alt-body">
        <LiuyaoConclusion v-for="c in alternatives" :key="c.ruleId" :c="c" />
        <p v-if="!alternatives.length" class="muted empty-s">本卦暂无另说条文。</p>
      </div>
    </details>
  </section>
</template>

<style scoped>
.readings { display: flex; flex-direction: column; gap: 14px; }
.tabs { display: flex; gap: 4px; overflow-x: auto; border-bottom: 1px solid var(--line); padding-bottom: 0; scrollbar-width: thin; }
.tabs button { flex: none; min-height: 44px; padding: 0 14px; border: 0; background: none; font-family: var(--serif); font-size: 15px; color: var(--muted); border-bottom: 2px solid transparent; white-space: nowrap; }
.tabs button[aria-selected="true"] { color: var(--cinnabar); border-bottom-color: var(--cinnabar); font-weight: 600; }
.panel { display: flex; flex-direction: column; gap: 12px; }
.sub-title { font-size: 17px; color: #5b4a35; }
.empty-s { padding: 10px 0; }
.alts { border: 1px dashed var(--line-2); border-radius: var(--r-s); background: #fbf8f0; }
.alts summary { cursor: pointer; list-style: none; display: flex; align-items: center; gap: 8px; min-height: 44px; padding: 0 14px; font-family: var(--serif); color: #5b4a35; }
.alts summary::-webkit-details-marker { display: none; }
.alts .chev { transition: transform 0.2s; color: var(--gold); }
.alts[open] .chev { transform: rotate(90deg); }
.alt-body { display: flex; flex-direction: column; gap: 12px; padding: 4px 14px 14px; }
@media (max-width: 860px) { .tabs button { padding: 0 10px; font-size: 14px; } }
</style>
