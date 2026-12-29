<script setup lang="ts">
import { computed, nextTick, onMounted, shallowRef, useTemplateRef } from 'vue'
import { ApiError, xiaoliurenApi, type XlrMeta, type XlrRequest, type XlrResult } from '@/api'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Loader from '@/components/ui/Loader.vue'
import Taiji from '@/components/ui/Taiji.vue'
import CastingForm from '@/components/xiaoliuren/CastingForm.vue'
import ChartBoard from '@/components/xiaoliuren/ChartBoard.vue'
import ConclusionCard from '@/components/xiaoliuren/ConclusionCard.vue'
import PalaceReference from '@/components/xiaoliuren/PalaceReference.vue'
import PalmChart from '@/components/xiaoliuren/PalmChart.vue'
import { POL_TEXT } from '@/components/xiaoliuren/xlr'

const meta = shallowRef<XlrMeta | null>(null)
const result = shallowRef<XlrResult | null>(null)
const busy = shallowRef(false)
const error = shallowRef('')
const loadError = shallowRef('')
const selected = shallowRef(0)
const anchor = useTemplateRef<HTMLElement>('anchor')

const msg = (e: unknown) => (e instanceof ApiError ? e.message : '网络异常，请稍后重试')

async function load() {
  loadError.value = ''
  try { meta.value = await xiaoliurenApi.meta() } catch (e) { loadError.value = msg(e) }
}
onMounted(load)

async function cast(req: XlrRequest) {
  busy.value = true
  error.value = ''
  try {
    const r = await xiaoliurenApi.divine(req)
    result.value = r
    selected.value = r.yongShenPalace ?? r.selfPalace
    await nextTick()
    anchor.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } catch (e) {
    error.value = msg(e)
  } finally {
    busy.value = false
  }
}

const when = computed(() => {
  const r = result.value
  if (!r) return ''
  const parts: string[] = []
  if (r.birth) parts.push('生日 ' + r.birth.lunarText + (r.mode === 'FATE' ? ' ' + r.birth.hourName : ''))
  if (r.moment) parts.push((r.moment.solarDate ? r.moment.solarDate + ' · ' : '') + r.moment.lunarText + (r.mode === 'DRAW' ? '' : ' ' + r.moment.hourName))
  return parts.join('　')
})
const sections = computed(() => result.value?.sections.filter((s) => s.key !== 'waigua' && s.key !== 'others') ?? [])
const folded = computed(() => result.value?.sections.filter((s) => s.key === 'waigua' || s.key === 'others') ?? [])
</script>

<template>
  <div class="page">
    <section class="hero">
      <Taiji class="hero-bg" :size="300" bagua />
      <div class="hero-text">
        <div class="row"><span class="seal solid">六壬</span><span class="seal gold book">《不知名著作》</span></div>
        <h1>小六壬</h1>
        <p>掐指起课，六宫流转。排地支、定六亲、装六神、起五星，以用神断吉凶，每条断语皆附出处。</p>
      </div>
      <div class="hero-side serif" aria-hidden="true"><span>掌</span><span>上</span><span>乾</span><span>坤</span></div>
    </section>

    <div v-if="loadError" class="card empty">
      <p>小六壬规则加载失败：{{ loadError }}</p>
      <button type="button" class="btn" @click="load">重新加载</button>
    </div>
    <Loader v-else-if="!meta" />
    <template v-else>
      <CastingForm :meta="meta" :busy="busy" @submit="cast" />
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>

      <div v-if="result" ref="anchor" class="result" :class="{ busy }">
        <section class="card summary" :class="'p-' + result.summary.polarity">
          <div class="row meta-line">
            <span class="seal">{{ result.modeName }}</span>
            <span class="seal gold">{{ result.topicName }}</span>
            <span class="muted small">{{ when }}</span>
          </div>
          <p v-if="result.question" class="question serif">问：{{ result.question }}</p>
          <div class="verdict">
            <span class="big serif">{{ POL_TEXT[result.summary.polarity] }}</span>
            <div>
              <h2>{{ result.summary.title }}</h2>
              <p class="vd serif">{{ result.summary.verdict }}</p>
            </div>
          </div>
          <p class="orig serif">{{ result.summary.text }}</p>
          <div v-if="result.summary.plainText !== result.summary.text" class="plain"><span class="plain-label">白话解读</span><p>{{ result.summary.plainText }}</p></div>
          <dl class="facts">
            <div v-for="f in result.summary.facts" :key="f.label"><dt>{{ f.label }}</dt><dd>{{ f.value }}</dd></div>
          </dl>
          <p v-for="n in result.notes" :key="n" class="notice small">{{ n }}</p>
        </section>

        <PalmChart :palaces="meta.palaces" :result="result" @select="selected = $event" />
        <ChartBoard v-if="result.cells.length" v-model:selected="selected" :result="result" />

        <section v-for="s in sections" :key="s.key" class="sec">
          <h3 class="sec-title">{{ s.title }}</h3>
          <ConclusionCard v-for="(c, i) in s.conclusions" :key="s.key + i" :c="c" />
        </section>
        <details v-for="s in folded" :key="s.key" class="fold">
          <summary class="sec-title">{{ s.title }}</summary>
          <div class="sec"><ConclusionCard v-for="(c, i) in s.conclusions" :key="i" :c="c" /></div>
        </details>
      </div>

      <PalaceReference v-model:selected="selected" :meta="meta" :citations="result?.methodCitations" />
      <CloudDivider />
      <ResultDisclaimer v-if="result" />
      <p class="muted small disclaim">知微札记 · 依据《不知名著作》整理 · 规则库 v{{ meta.version }} · 传统术数文献研习参考</p>
    </template>
  </div>
</template>

<style scoped>
.hero { position: relative; overflow: hidden; display: flex; justify-content: space-between; align-items: center; padding: 30px 40px; border-radius: 12px;
  background: radial-gradient(circle at 80% 50%, #2c2720, var(--ink) 70%); color: #efe3c8; border: 1px solid #3a332a; }
.hero-bg { position: absolute; right: -50px; top: 50%; margin-top: -150px; color: var(--gold); opacity: 0.13; animation: spin 120s linear infinite; }
.hero-text { position: relative; }
.book { color: var(--gold-l); box-shadow: none; }
.hero h1 { font-size: 30px; margin: 12px 0 8px; letter-spacing: 0.16em; color: #f4e6c6; }
.hero p { color: #b9ad98; max-width: 46em; }
.hero-side { position: relative; display: flex; flex-direction: column; font-size: 18px; line-height: 1.5; color: var(--gold-l); padding: 8px 10px; border: 1px solid rgba(184, 139, 74, 0.4); }
.result { display: flex; flex-direction: column; gap: 20px; scroll-margin-top: 76px; transition: opacity 0.2s; }
.result.busy { opacity: 0.55; }
.summary { display: flex; flex-direction: column; gap: 12px; border-top: 3px solid var(--pc); }
.p-POSITIVE { --pc: var(--jade); } .p-NEUTRAL { --pc: #8f6a33; } .p-NEGATIVE { --pc: var(--cinnabar); } .p-CAUTION { --pc: #b0642a; }
.question { color: #5b4a35; }
.verdict { display: flex; align-items: center; gap: 16px; }
.big { width: 58px; height: 58px; flex: none; display: grid; place-items: center; border-radius: 8px; background: var(--pc); color: #fff8ec; font-size: 30px; box-shadow: inset 0 0 0 3px var(--pc), inset 0 0 0 4px rgba(255, 248, 236, 0.5); }
.verdict h2 { font-size: 22px; }
.vd { color: var(--pc); font-size: 16px; letter-spacing: 0.1em; }
.orig { font-size: 16px; line-height: 1.9; color: #3a2e22; }
.plain { padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s) var(--r-s) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain p { line-height: 1.85; }
.facts { margin: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 8px; }
.facts div { background: var(--paper); border-radius: var(--r-s); padding: 8px 12px; }
.facts dt { font-size: 12px; color: var(--muted); }
.facts dd { margin: 0; font-size: 14px; font-weight: 500; }
.sec { display: flex; flex-direction: column; gap: 12px; }
.sec-title { display: flex; align-items: center; gap: 12px; font-size: 17px; color: #5b4a35; font-family: var(--serif); font-weight: 600; }
.sec-title::after { content: ""; flex: 1; height: 1px; background: var(--line); }
.fold summary { cursor: pointer; margin-bottom: 12px; }
.disclaim { text-align: center; }
@media (max-width: 860px) {
  .hero { padding: 22px 20px; } .hero h1 { font-size: 23px; letter-spacing: 0.1em; } .hero p { font-size: 13px; }
  .hero-side { font-size: 14px; margin-left: 12px; } .result { gap: 14px; }
  .facts { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
