<script setup lang="ts">
import { onMounted, ref } from 'vue'
import FooterLinks from '@/components/layout/FooterLinks.vue'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useRoute } from 'vue-router'
import { readingApi, type SharedReport } from '@/api'
import ChartBoard from '@/components/chart/ChartBoard.vue'
import FeatureSummary from '@/components/chart/FeatureSummary.vue'
import LuckTimeline from '@/components/chart/LuckTimeline.vue'
import ReportBody from '@/components/report/ReportBody.vue'
import Loader from '@/components/ui/Loader.vue'
import Taiji from '@/components/ui/Taiji.vue'

const route = useRoute()
const data = ref<SharedReport | null>(null)
const error = ref('')
const extras = useSiteExtrasStore()
onMounted(async () => {
  try {
    data.value = await readingApi.shared(String(route.params.shareCode))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '分享内容无法打开'
  }
})
</script>

<template>
  <div class="share">
    <header class="top">
      <RouterLink to="/" class="brand"><span class="mark"><Taiji :size="20" style="--taiji-bg: var(--cinnabar)" /></span><b class="serif">知微札记</b></RouterLink>
      <span class="muted-l">分享的排盘报告</span>
      <span class="spacer" />
      <RouterLink v-if="extras.isOn('BAZI')" to="/bazi" class="btn btn-primary desktop-only">我也去排盘</RouterLink>
    </header>
    <main class="page">
      <section v-if="error" class="card empty"><h2>分享不可用</h2><p>{{ error }}</p><RouterLink v-if="extras.isOn('BAZI')" to="/bazi" class="btn btn-primary">我也去排盘</RouterLink></section>
      <Loader v-else-if="!data" />
      <template v-else>
        <div class="page-head"><div><h1>{{ data.report.topicName }}</h1><p>{{ data.birthVisible ? '分享者公开了出生日期' : '本报告已脱敏，出生日期已隐藏' }}</p></div></div>
        <ChartBoard :chart="data.chart" :hide-birth="!data.birthVisible" />
        <FeatureSummary v-if="data.report.topic === 'OVERALL'" :chart="data.chart" />
        <LuckTimeline v-if="data.report.topic === 'OVERALL' || data.report.yearInfo" :chart="data.chart" :trend="data.report.yearInfo?.trend" :active-year="data.report.yearInfo?.year" :hide-dates="!data.birthVisible" />
        <ReportBody :report="data.report" readonly />
        <ResultDisclaimer />
        <section v-if="extras.isOn('BAZI')" class="cta">
          <Taiji :size="40" style="--taiji-bg: var(--ink)" />
          <div class="spacer"><h2>想对照自己的干支历法排盘？</h2><p>支持公历、农历或四柱直输，对照典籍原文做研习笔记。</p></div>
          <div class="bottom-bar"><RouterLink to="/bazi" class="btn btn-primary grow">前往干支历法排盘</RouterLink></div>
        </section>
      </template>
      <footer class="share-foot muted small">知微札记 · zhiweizj.site · 传统历法与古籍研习笔记<FooterLinks /></footer>
    </main>
  </div>
</template>

<style scoped>
.share { min-height: 100dvh; }
.top { position: sticky; top: 0; z-index: 10; display: flex; align-items: center; gap: 14px; padding: calc(10px + env(safe-area-inset-top)) 24px 10px; background: var(--ink); color: #efe3c8; }
.brand { display: flex; align-items: center; gap: 10px; font-size: 17px; letter-spacing: 0.12em; }
.mark { width: 32px; height: 32px; display: grid; place-items: center; background: var(--cinnabar); border-radius: 5px; color: #f6e9d2; }
.muted-l { color: #a39884; font-size: 13px; }
.page { max-width: 960px; }
.cta { display: flex; align-items: center; gap: 16px; padding: 24px; border-radius: 12px; background: var(--ink); color: var(--gold-l); }
.cta h2 { color: #f4e6c6; font-size: 19px; }
.cta p { color: #a39884; font-size: 14px; }
.share-foot { margin: 8px 0 24px; text-align: center; letter-spacing: 0.06em; }
@media (max-width: 860px) { .top { padding-left: 14px; padding-right: 14px; } }
</style>
