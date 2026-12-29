<script setup lang="ts">
import { computed, nextTick, onMounted, useTemplateRef } from 'vue'
import type { CeziRequest } from '@/api/cezi'
import { useCezi } from '@/composables/useCezi'
import Loader from '@/components/ui/Loader.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import CeziEntry from './CeziEntry.vue'
import CeziForm from './CeziForm.vue'
import CeziGlyphCard from './CeziGlyphCard.vue'

const { meta, metaError, result, busy, error, loadMeta, submit, switchTopic } = useCezi()
const anchor = useTemplateRef<HTMLElement>('anchor')
onMounted(loadMeta)

async function onSubmit(req: CeziRequest) {
  if (!(await submit(req))) return
  await nextTick()
  anchor.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

const sections = computed(() => {
  const r = result.value
  if (!r) return []
  const health = r.topic === 'HEALTH'
  const list = [
    { key: 'topic', title: r.topicTitle + '专题', items: r.topicReadings, show: r.topic !== 'GENERAL',
      empty: health ? '古籍中没有与这个字直接对应的健康条目。' : '古籍中没有与这个字、这个专题直接对应的条目。在上方「书写情况与外应」里补充书写风格或笔画疏密，有机会匹配到更多；也可参看下方的拆字通论和方法说明。' },
    { key: 'general', title: r.topic === 'GENERAL' ? '综合参看' : '拆字通论', items: r.generalReadings, show: !health,
      empty: '古籍中没有与这个字直接对应的通论条目。在上方补充书写情况，可多匹配几条。' },
    { key: 'omen', title: '书写时外应', items: r.waiying, show: r.waiying.length > 0, empty: '' },
  ]
  return list.filter((s) => s.show)
})
const folds = computed(() => {
  const r = result.value
  if (!r) return []
  return [
    { key: 'ref', title: '时令与卦位参考', items: r.references, open: false },
    { key: 'method', title: '方法说明', items: r.methodNotes, open: r.topic !== 'GENERAL' && !r.topicReadings.length },
  ].filter((s) => s.items.length)
})
</script>

<template>
  <div class="panel">
    <div v-if="metaError" class="notice error" role="alert">
      <span>测字选项加载失败：{{ metaError }}</span><span class="spacer" /><button type="button" class="btn" @click="loadMeta">重试</button>
    </div>
    <Loader v-else-if="!meta" />
    <template v-else>
      <CeziForm :meta="meta" :busy="busy" @submit="onSubmit" />
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>

      <div v-if="result" ref="anchor" class="result" :class="{ busy }" :aria-busy="busy">
        <section class="card info">
          <div class="row">
            <span class="seal">测字 · {{ result.input }}</span>
            <span class="seal gold">{{ result.topicTitle }}</span>
            <span class="spacer" />
            <span class="muted small">{{ result.castTime.slice(0, 16).replace('T', ' ') }}</span>
          </div>
          <p class="serif when">{{ [result.lunarInfo.lunarText, result.lunarInfo.yearGanZhi + '年', result.lunarInfo.monthGanZhi + '月', result.lunarInfo.dayGanZhi + '日', result.lunarInfo.hourGanZhi + '时'].filter(Boolean).join(' · ') }}</p>
          <div class="row chips">
            <span class="tag">{{ result.context.seasonName }}季 · {{ result.context.timeOfDay === 'DAY' ? '昼' : '夜' }}</span>
            <span class="tag">日干属{{ result.context.dayStemElement }}</span>
            <span class="tag">{{ result.context.hourName }}属{{ result.context.hourElement }}</span>
            <span v-if="result.topic !== 'HEALTH'" class="tag">六神起{{ result.context.daySpirit }}</span>
            <span v-for="c in result.context.choices" :key="c" class="tag">{{ c }}</span>
          </div>
        </section>

        <p v-if="result.notice" class="notice">{{ result.notice }}</p>

        <h2 class="card-title">拆字分析</h2>
        <CeziGlyphCard v-for="g in result.glyphs" :key="g.glyph" :g="g" />

        <div class="switcher">
          <span class="label">换个专题看这组字</span>
          <div class="tabs" role="group" aria-label="切换测字专题">
            <button v-for="t in meta.topics" :key="t.code" type="button" :aria-pressed="t.code === result.topic" :disabled="busy" @click="switchTopic(t.code)">{{ t.label }}</button>
          </div>
        </div>

        <section v-for="s in sections" :key="s.key" class="stack">
          <h2 class="card-title">{{ s.title }}<span class="muted small count">{{ s.items.length }} 条</span></h2>
          <p v-if="!s.items.length" class="card muted empty">{{ s.empty }}</p>
          <CeziEntry v-for="e in s.items" :key="e.ruleId + (e.glyph ?? '')" :entry="e" />
        </section>

        <details v-for="s in folds" :key="s.key" class="card fold" :open="s.open">
          <summary class="serif">{{ s.title }}<span class="muted small count">{{ s.items.length }} 条</span></summary>
          <div class="stack"><CeziEntry v-for="(e, i) in s.items" :key="i" :entry="e" nested /></div>
        </details>

        <details class="card fold">
          <summary class="serif">推算口径</summary>
          <ul class="notes muted small"><li v-for="n in result.notes" :key="n">{{ n }}</li></ul>
        </details>
      </div>

      <CloudDivider />
      <p class="muted small foot">{{ result?.disclaimer || meta.disclaimer }}</p>
      <p class="muted small foot">知微札记 · 依据{{ meta.source }}卷四、卷五整理 · 可用条目 {{ meta.counts.active }} 条 · 规则库 {{ meta.ruleSetVersion }}</p>
    </template>
  </div>
</template>

<style scoped>
.panel, .result { display: flex; flex-direction: column; gap: 16px; }
.result { scroll-margin-top: 76px; transition: opacity 0.2s; }
.result.busy { opacity: 0.55; }
.card-title { margin: 6px 0 0; }
.count { margin-left: 8px; font-family: var(--sans); font-weight: 400; }
.info { display: flex; flex-direction: column; gap: 10px; padding: 16px 22px; }
.when { color: #3a2e22; font-size: 16px; }
.chips { gap: 6px; }
.switcher { display: flex; flex-direction: column; gap: 8px; margin-top: 10px; }
.tabs { display: flex; flex-wrap: wrap; gap: 8px; }
.tabs button { min-height: 36px; padding: 0 13px; border: 1px solid var(--line-2); border-radius: 18px; background: var(--card); color: #5b4a35; font-size: 14px; }
.tabs button[aria-pressed="true"] { background: var(--cinnabar); border-color: var(--cinnabar); color: #fff8ec; }
.stack { display: flex; flex-direction: column; gap: 12px; }
.empty { font-size: 14px; }
.fold { padding: 0 20px; }
.fold[open] { padding-bottom: 18px; }
.fold summary { cursor: pointer; padding: 14px 0; font-size: 16px; }
.notes { margin: 0; padding-left: 1.2em; line-height: 1.9; }
.foot { text-align: center; }
.foot + .foot { margin-top: -10px; }
@media (max-width: 860px) { .panel, .result { gap: 14px; } .info { padding: 14px; } .fold { padding: 0 14px; } .fold[open] { padding-bottom: 14px; } }
</style>
