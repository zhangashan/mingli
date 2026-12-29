<script setup lang="ts">
import { computed, nextTick, onMounted, shallowRef, useTemplateRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, meihuaApi, type MeihuaRequest, type MeihuaResult, type MeihuaTrigramInfo } from '@/api'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Loader from '@/components/ui/Loader.vue'
import Taiji from '@/components/ui/Taiji.vue'
import CastingBench from '@/components/meihua/CastingBench.vue'
import CeziPanel from '@/components/meihua/CeziPanel.vue'
import ReadingTabs from '@/components/meihua/ReadingTabs.vue'
import TripleBoard from '@/components/meihua/TripleBoard.vue'
import TrigramQuickRef from '@/components/meihua/TrigramQuickRef.vue'
import { FALLBACK_TOPICS, FALLBACK_TRIGRAMS, METHOD_NAME, normalizeTopics, normalizeTrigrams, type TopicOption } from '@/components/meihua/meihua'

const route = useRoute()
const router = useRouter()
const tab = computed(() => (route.query.tab === 'cezi' ? 'cezi' : 'cast'))
const ceziOpened = shallowRef(tab.value === 'cezi')
watch(tab, (t) => { if (t === 'cezi') ceziOpened.value = true })
const setTab = (t: 'cast' | 'cezi') => router.replace({ query: t === 'cezi' ? { tab: 'cezi' } : {} })

const topics = shallowRef<TopicOption[]>(FALLBACK_TOPICS)
const trigrams = shallowRef<MeihuaTrigramInfo[]>(FALLBACK_TRIGRAMS)
const version = shallowRef('')
const ready = shallowRef(false)
const metaNote = shallowRef('')
const result = shallowRef<MeihuaResult | null>(null)
const busy = shallowRef(false)
const error = shallowRef('')
const anchor = useTemplateRef<HTMLElement>('anchor')

const msg = (e: unknown) => (e instanceof ApiError ? e.message : '网络异常，请稍后重试')

async function load() {
  const [t, g, v] = await Promise.allSettled([meihuaApi.topics(), meihuaApi.trigrams(), meihuaApi.version()])
  topics.value = t.status === 'fulfilled' ? normalizeTopics(t.value) : FALLBACK_TOPICS
  trigrams.value = g.status === 'fulfilled' ? normalizeTrigrams(g.value) : FALLBACK_TRIGRAMS
  if (v.status === 'fulfilled' && v.value) version.value = v.value.ruleSetVersion ?? v.value.version ?? ''
  metaNote.value = t.status === 'rejected' || g.status === 'rejected' ? '专题或八卦类象暂未能从服务端加载，已使用本地整理的基础列表。' : ''
  ready.value = true
}
onMounted(load)

async function cast(req: MeihuaRequest) {
  busy.value = true
  error.value = ''
  try {
    result.value = await meihuaApi.divine(req)
    if (!version.value && result.value.ruleSetVersion) version.value = result.value.ruleSetVersion
    await nextTick()
    anchor.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } catch (e) {
    error.value = msg(e)
  } finally {
    busy.value = false
  }
}

const highlight = computed(() => {
  const c = result.value?.chart
  if (!c) return []
  return [c.tiTrigram, c.yongTrigram].map((t) => (typeof t === 'string' ? t : String(t?.code ?? t?.name ?? '')))
})
const methodLabel = computed(() => {
  const r = result.value
  if (!r) return ''
  return r.methodName || METHOD_NAME[String(r.method)] || String(r.method)
})
</script>

<template>
  <div class="page meihua">
    <section class="hero">
      <Taiji class="hero-bg" :size="300" bagua />
      <div class="hero-text">
        <div class="row"><span class="seal solid">梅花</span><span class="seal gold book">《梅花易数》 · 宋·邵雍</span></div>
        <h1>梅花易数</h1>
        <p v-if="tab === 'cezi'">默书一字，拆其笔画、部首与结构，配五行、取卦象。依《梅花易数》卷四、卷五所载测字古法逐条对照，古文原典与白话解读并呈，逐条标注出处。</p>
        <p v-else>以先天八卦数起卦，观本卦、互卦、变卦之演变，分体用、辨生克、察卦气旺衰。收录 401 条古籍规则与八卦、六十四卦辞典，古文原典与白话解读并呈，逐条标注出处。</p>
      </div>
      <div class="hero-side serif" aria-hidden="true"><span>观</span><span>物</span><span>取</span><span>象</span></div>
    </section>

    <div class="seg modes" role="tablist" aria-label="梅花易数功能">
      <button type="button" role="tab" :aria-selected="tab === 'cast'" @click="setTab('cast')">起卦</button>
      <button type="button" role="tab" :aria-selected="tab === 'cezi'" @click="setTab('cezi')">测字</button>
    </div>

    <CeziPanel v-if="ceziOpened" v-show="tab === 'cezi'" />
    <div v-show="tab === 'cast'" class="cast-pane">
    <Loader v-if="!ready" />
    <template v-else>
      <p v-if="metaNote" class="notice small">{{ metaNote }}</p>
      <CastingBench :topics="topics" :trigrams="trigrams" :busy="busy" @submit="cast" />
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>

      <div v-if="result" ref="anchor" class="result" :class="{ busy }">
        <section class="card cast-meta">
          <div class="row">
            <span class="seal">{{ methodLabel }}</span>
            <span class="seal gold">{{ result.topicTitle }}</span>
            <span class="spacer" />
            <span class="muted small">规则库 v{{ result.ruleSetVersion }}</span>
          </div>
          <p v-if="result.question" class="question serif">备忘：{{ result.question }}</p>
          <p v-for="n in result.castingNotes ?? []" :key="n" class="muted small">{{ n }}</p>
        </section>

        <TripleBoard :result="result" :trigrams="trigrams" />
        <ReadingTabs :result="result" :trigrams="trigrams" />
      </div>

      <TrigramQuickRef :trigrams="trigrams" :highlight="highlight" />
      <CloudDivider />
      <ResultDisclaimer v-if="result" />
      <p v-else class="muted small disclaim">{{ '以上为《梅花易数》古法文献参考，仅供传统历法与古籍研习，不构成对现实事项的预测或建议。' }}</p>
      <p class="muted small disclaim">知微札记 · 依据《梅花易数》整理<template v-if="version"> · 规则库 v{{ version }}</template> · 传统历法与古籍研习笔记</p>
    </template>
    </div>
  </div>
</template>

<style scoped>
.meihua { padding-bottom: 120px; }
.modes { align-self: flex-start; }
.modes button { min-width: 120px; font-family: var(--serif); font-size: 16px; letter-spacing: 0.2em; }
.cast-pane { display: flex; flex-direction: column; gap: inherit; }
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
@media (max-width: 860px) {
  .modes { align-self: stretch; } .modes button { min-width: 0; }
  .hero { padding: 22px 20px; } .hero h1 { font-size: 23px; letter-spacing: 0.1em; } .hero p { font-size: 13px; }
  .hero-side { font-size: 14px; margin-left: 12px; } .result { gap: 14px; }
}
</style>
