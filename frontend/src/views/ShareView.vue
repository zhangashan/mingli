<script setup lang="ts">
import { onMounted, ref } from 'vue'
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
      <RouterLink to="/" class="brand"><span class="mark"><Taiji :size="20" style="--taiji-bg: var(--cinnabar)" /></span><b class="serif">观象</b></RouterLink>
      <span class="muted-l">分享的命盘报告</span>
      <span class="spacer" />
      <RouterLink to="/" class="btn btn-primary desktop-only">我也要排盘</RouterLink>
    </header>
    <main class="page">
      <section v-if="error" class="card empty"><h2>分享不可用</h2><p>{{ error }}</p><RouterLink to="/" class="btn btn-primary">我也要排盘</RouterLink></section>
      <Loader v-else-if="!data" />
      <template v-else>
        <div class="page-head"><div><h1>{{ data.report.topicName }}</h1><p>{{ data.birthVisible ? '分享者公开了出生日期' : '本报告已脱敏，出生日期已隐藏' }}</p></div></div>
        <ChartBoard :chart="data.chart" :hide-birth="!data.birthVisible" />
        <FeatureSummary v-if="data.report.topic === 'OVERALL'" :chart="data.chart" />
        <LuckTimeline v-if="data.report.topic === 'OVERALL' || data.report.yearInfo" :chart="data.chart" :trend="data.report.yearInfo?.trend" :active-year="data.report.yearInfo?.year" :hide-dates="!data.birthVisible" />
        <ReportBody :report="data.report" readonly />
        <section class="cta">
          <Taiji :size="40" style="--taiji-bg: var(--ink)" />
          <div class="spacer"><h2>想看看自己的命盘？</h2><p>公历、农历或直接输入八字，一键排盘。</p></div>
          <div class="bottom-bar"><RouterLink to="/" class="btn btn-primary grow">我也要排盘</RouterLink></div>
        </section>
      </template>
    </main>
  </div>
</template>

<style scoped>
.share { min-height: 100dvh; }
.top { position: sticky; top: 0; z-index: 10; display: flex; align-items: center; gap: 14px; padding: calc(10px + env(safe-area-inset-top)) 24px 10px; background: var(--ink); color: #efe3c8; }
.brand { display: flex; align-items: center; gap: 10px; font-size: 18px; letter-spacing: 0.2em; }
.mark { width: 32px; height: 32px; display: grid; place-items: center; background: var(--cinnabar); border-radius: 5px; color: #f6e9d2; }
.muted-l { color: #a39884; font-size: 13px; }
.page { max-width: 960px; }
.cta { display: flex; align-items: center; gap: 16px; padding: 24px; border-radius: 12px; background: var(--ink); color: var(--gold-l); }
.cta h2 { color: #f4e6c6; font-size: 19px; }
.cta p { color: #a39884; font-size: 14px; }
@media (max-width: 860px) { .top { padding-left: 14px; padding-right: 14px; } }
</style>
