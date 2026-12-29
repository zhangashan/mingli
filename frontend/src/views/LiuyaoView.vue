<script setup lang="ts">
import { computed, nextTick, onMounted, shallowRef, useTemplateRef } from 'vue'
import { ApiError, liuyaoApi, type LiuyaoReference, type LiuyaoRequest, type LiuyaoResult } from '@/api'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Loader from '@/components/ui/Loader.vue'
import Taiji from '@/components/ui/Taiji.vue'
import CastingBench from '@/components/liuyao/CastingBench.vue'
import NajiaBoard from '@/components/liuyao/NajiaBoard.vue'
import ReadingTabs from '@/components/liuyao/ReadingTabs.vue'
import ReferencePanel from '@/components/liuyao/ReferencePanel.vue'
import { provideReadingFocus } from '@/components/liuyao/readingFocus'
import { FALLBACK_TOPICS, normalizeTopics, schoolText, type TopicOption } from '@/components/liuyao/liuyao'

const topics = shallowRef<TopicOption[]>(FALLBACK_TOPICS)
const reference = shallowRef<LiuyaoReference | null>(null)
const version = shallowRef('')
const ruleCount = shallowRef<number | null>(null)
const ready = shallowRef(false)
const metaNote = shallowRef('')
const result = shallowRef<LiuyaoResult | null>(null)
const { ruleTitles } = provideReadingFocus(result, reference)
const busy = shallowRef(false)
const error = shallowRef('')
const anchor = useTemplateRef<HTMLElement>('anchor')

const msg = (e: unknown) => (e instanceof ApiError ? e.message : '网络异常，请稍后重试')

async function load() {
  const [t, r, v] = await Promise.allSettled([liuyaoApi.topics(), liuyaoApi.reference(), liuyaoApi.version()])
  topics.value = t.status === 'fulfilled' ? normalizeTopics(t.value) : FALLBACK_TOPICS
  reference.value = r.status === 'fulfilled' ? r.value : null
  if (v.status === 'fulfilled' && v.value) {
    version.value = v.value.ruleSetVersion
    ruleCount.value = v.value.ruleCount
  }
  metaNote.value = t.status === 'rejected' ? '专题列表暂未能从服务端加载，已使用本地整理的 12 类专题。' : ''
  ready.value = true
}
onMounted(load)

async function cast(req: LiuyaoRequest) {
  busy.value = true
  error.value = ''
  try {
    result.value = await liuyaoApi.divine(req)
    if (!version.value && result.value.ruleSetVersion) version.value = result.value.ruleSetVersion
    await nextTick()
    anchor.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } catch (e) {
    error.value = msg(e)
  } finally {
    busy.value = false
  }
}

const methodLabel = computed(() => result.value?.methodName ?? '')
const schoolLabel = computed(() => result.value ? schoolText(result.value.school, result.value.schoolName) : '')
</script>

<template>
  <div class="page liuyao">
    <section class="hero">
      <Taiji class="hero-bg" :size="300" bagua />
      <div class="hero-text">
        <div class="row"><span class="seal solid">六爻</span><span class="seal gold book">京房纳甲 · 八宫世应</span></div>
        <h1>六爻纳甲</h1>
        <p>以三钱摇卦、时间、数字或手动排卦成卦，按京房八宫装纳甲、世应、六亲、六神与伏神，参看月建、日辰、旬空与动变。古文原典与白话解读并呈，逐条标注文献出处。<template v-if="ruleCount">规则库现收录 {{ ruleCount.toLocaleString('en-US') }} 条规则。</template></p>
      </div>
      <div class="hero-side serif" aria-hidden="true"><span>纳</span><span>甲</span><span>装</span><span>卦</span></div>
    </section>

    <Loader v-if="!ready" />
    <template v-else>
      <p v-if="metaNote" class="notice small">{{ metaNote }}</p>
      <CastingBench :topics="topics" :busy="busy" @submit="cast" />
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>

      <div v-if="result" ref="anchor" class="result" :class="{ busy }">
        <section class="card cast-meta">
          <div class="row">
            <span class="seal">{{ methodLabel }}</span>
            <span class="seal gold">{{ result.topicTitle || result.topic }}</span>
            <span class="seal jade">{{ schoolLabel }}</span>
            <span class="spacer" />
            <span v-if="result.ruleSetVersion" class="muted small">规则库 v{{ result.ruleSetVersion }}</span>
          </div>
          <p v-if="result.question" class="question serif">备忘：{{ result.question }}</p>
          <p v-for="(n, i) in result.castingNotes" :key="i" class="muted small cast-note">{{ n }}</p>
        </section>

        <NajiaBoard :result="result" />
        <ReadingTabs :result="result" />
      </div>

      <ReferencePanel :reference="reference" :rule-titles="ruleTitles" />
      <CloudDivider />
      <ResultDisclaimer v-if="result" />
      <p v-else class="muted small disclaim">{{ '以上为六爻纳甲古法文献参考，仅供传统历法与古籍研习，不构成对现实事项的预测或建议。' }}</p>
      <p class="muted small disclaim">知微札记 · 六爻纳甲古籍研习笔记<template v-if="version"> · 规则库 v{{ version }}</template> · 传统历法与古籍研习笔记</p>
    </template>
  </div>
</template>

<style scoped>
.liuyao { padding-bottom: 120px; }
.hero { position: relative; overflow: hidden; display: flex; justify-content: space-between; align-items: center; padding: 30px 40px; border-radius: 12px;
  background: radial-gradient(circle at 80% 50%, #2c2720, var(--ink) 70%); color: #efe3c8; border: 1px solid #3a332a; }
.hero-bg { position: absolute; right: -50px; top: 50%; margin-top: -150px; color: var(--gold); opacity: 0.13; animation: spin 120s linear infinite; }
.hero-text { position: relative; }
.book { color: var(--gold-l); box-shadow: none; }
.hero h1 { font-size: 30px; margin: 12px 0 8px; letter-spacing: 0.16em; color: #f4e6c6; }
.hero p { color: #b9ad98; max-width: 48em; }
.hero-side { position: relative; display: flex; flex-direction: column; font-size: 18px; line-height: 1.5; color: var(--gold-l); padding: 8px 10px; border: 1px solid rgba(184, 139, 74, 0.4); }
.result { display: flex; flex-direction: column; gap: 20px; scroll-margin-top: 76px; transition: opacity 0.2s; }
.result.busy { opacity: 0.55; }
.cast-meta { display: flex; flex-direction: column; gap: 8px; padding: 16px 22px; }
.question { color: #5b4a35; }
.disclaim { text-align: center; }
.disclaim + .disclaim { margin-top: -12px; }
@media (prefers-reduced-motion: reduce) { .hero-bg { animation: none; } }
@media (max-width: 860px) {
  .hero { padding: 22px 20px; } .hero h1 { font-size: 23px; letter-spacing: 0.1em; } .hero p { font-size: 13px; }
  .hero-side { font-size: 14px; margin-left: 12px; } .result { gap: 14px; }
}
</style>
