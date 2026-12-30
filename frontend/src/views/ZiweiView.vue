<script setup lang="ts">
import { nextTick, onMounted, shallowRef, useTemplateRef } from 'vue'
import { ApiError } from '@/api'
import { ziweiApi, type ZiweiChart, type ZiweiRequest } from '@/api/ziwei'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Taiji from '@/components/ui/Taiji.vue'
import ZiweiBoard from '@/components/ziwei/ZiweiBoard.vue'
import ZiweiForm from '@/components/ziwei/ZiweiForm.vue'
import ZiweiReading from '@/components/ziwei/ZiweiReading.vue'

const result = shallowRef<ZiweiChart | null>(null)
const version = shallowRef('')
const ruleCount = shallowRef<number | null>(null)
const busy = shallowRef(false)
const error = shallowRef('')
const selected = shallowRef<number | null>(null)
const anchor = useTemplateRef<HTMLElement>('anchor')

const msg = (e: unknown) => (e instanceof ApiError ? e.message : '网络异常，请稍后重试')

onMounted(async () => {
  try {
    const meta = await ziweiApi.meta()
    version.value = meta.ruleSetVersion
    ruleCount.value = meta.ruleCount
  } catch { /* 元数据失败不影响排盘 */ }
})

async function cast(req: ZiweiRequest) {
  busy.value = true
  error.value = ''
  try {
    const chart = await ziweiApi.reading(req)
    result.value = chart
    const ming = chart.palaces.find((p) => p.isMing)
    selected.value = ming ? ming.index : (chart.palaces[0]?.index ?? null)
    await nextTick()
    anchor.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } catch (e) {
    error.value = msg(e)
  } finally {
    busy.value = false
  }
}

function selectPalace(index: number) {
  selected.value = index
}
</script>

<template>
  <div class="page ziwei">
    <section class="hero">
      <Taiji class="hero-bg" :size="300" bagua />
      <div class="hero-text">
        <div class="row"><span class="seal solid">紫微</span><span class="seal gold book">十二宫 · 星曜</span></div>
        <h1>紫微斗数</h1>
        <p>按出生年月日時排出十二宫命盘，标注主星、辅煞星、庙旺平陷与生年四化，并对照古籍条文作规则解读。内容仅供传统文化学习与休闲娱乐参考。<template v-if="ruleCount">规则库现收录 {{ ruleCount.toLocaleString('en-US') }} 条规则。</template></p>
      </div>
      <div class="hero-side serif" aria-hidden="true"><span>十</span><span>二</span><span>宫</span><span>垣</span></div>
    </section>

    <ZiweiForm :busy="busy" @submit="cast" />
    <p v-if="error" class="notice error" role="alert">{{ error }}</p>

    <div v-if="result" ref="anchor" class="result" :class="{ busy }">
      <p v-if="result.summary" class="card summary serif">{{ result.summary }}</p>
      <p v-for="n in result.notes" :key="n" class="notice small">{{ n }}</p>
      <ZiweiBoard :chart="result" :selected="selected" @select="selectPalace" />
      <ZiweiReading :chart="result" :selected="selected" />
    </div>

    <CloudDivider />
    <ResultDisclaimer v-if="result" />
    <p class="muted small disclaim">知微札记 · 紫微斗数古籍研习笔记<template v-if="result?.ruleVersion || version"> · 规则库 v{{ result?.ruleVersion || version }}</template> · 传统文化学习与休闲娱乐参考</p>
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
.summary { padding: 14px 18px; color: #3a2e22; line-height: 1.8; }
.disclaim { text-align: center; }
@media (prefers-reduced-motion: reduce) { .hero-bg { animation: none; } }
@media (max-width: 860px) {
  .hero { padding: 22px 20px; } .hero h1 { font-size: 23px; letter-spacing: 0.1em; } .hero p { font-size: 13px; }
  .hero-side { font-size: 14px; margin-left: 12px; } .result { gap: 14px; }
}
</style>
