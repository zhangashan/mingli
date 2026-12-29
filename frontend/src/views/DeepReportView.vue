<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ApiError, profileApi } from '@/api'
import { quotaExhaustedOwner } from '@/api/http'
import { deepReportApi, type DeepReport, type DeepReportQuote, type DeepReportRequest } from '@/api/deepReport'
import ChartBoard from '@/components/chart/ChartBoard.vue'
import FeatureSummary from '@/components/chart/FeatureSummary.vue'
import LuckTimeline from '@/components/chart/LuckTimeline.vue'
import ReportBody from '@/components/report/ReportBody.vue'
import Icon from '@/components/ui/Icon.vue'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import Loader from '@/components/ui/Loader.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useQuotaStore } from '@/stores/quota'
import { useReadingStore } from '@/stores/reading'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { currentYear, formatDateTime } from '@/utils/bazi'
import { isMockMode } from '@/utils/storage'

const route = useRoute()
const auth = useAuthStore()
const quota = useQuotaStore()
const store = useReadingStore()
const extras = useSiteExtrasStore()

const validYear = (y: unknown): y is number => Number.isInteger(y) && (y as number) >= 1900 && (y as number) <= 2100
const qy = Number(route.query.year)
const qd = Number(route.query.decade)

const report = shallowRef<DeepReport | null>(null)
const price = shallowRef<DeepReportQuote | null>(null)
const loading = ref(true)
const exporting = ref(false)
const error = ref('')
const needChart = ref(false)
/** 没有续看凭证时，先让用户确认再预览，避免打开页面就扣次 */
const confirmPreview = ref(false)

const name = ref('')
const hideName = ref(false)
const year = ref(validYear(qy) ? qy : currentYear())
const yearInput = ref<number | string>(year.value)
const decade = ref<number | null>(Number.isInteger(qd) && qd >= 1 ? qd : null)
const includeSanming = ref(true)
let seq = 0
let quoteSeq = 0
let timer: number | undefined

function payload(): DeepReportRequest {
  const ctx = store.context!
  return {
    profileId: ctx.profileId,
    birth: ctx.birth,
    options: ctx.options,
    name: hideName.value ? null : name.value.trim() || null,
    hideName: hideName.value,
    targetYear: year.value,
    decadeIndex: decade.value,
    includeSanming: includeSanming.value && extras.isOn('SANMING'),
  }
}

/** 档案已被删除时去掉档案编号重试 */
async function withProfileFallback<T>(fn: (body: DeepReportRequest) => Promise<T>): Promise<T> {
  const body = payload()
  try {
    return await fn(body)
  } catch (e) {
    if (!(body.profileId && e instanceof ApiError && e.code === 40401)) throw e
    if (store.context) store.context.profileId = null
    return fn({ ...body, profileId: null })
  }
}

async function loadQuote() {
  const id = ++quoteSeq
  try {
    const q = await withProfileFallback(deepReportApi.quote)
    if (id === quoteSeq) price.value = q
  } catch {
    if (id === quoteSeq) price.value = null
  }
}

async function load(confirmed = false) {
  const id = ++seq
  loading.value = true
  error.value = ''
  confirmPreview.value = false
  try {
    const pass = await store.passOptions()
    if (!confirmed && !pass.readingPass) {
      if (!quota.status) await quota.refresh()
      if (quota.status?.enabled !== false) {
        confirmPreview.value = true
        return
      }
    }
    const r = await withProfileFallback((body) => deepReportApi.preview(body, pass))
    if (id !== seq) return
    report.value = r
    decade.value = r.decadeIndex
    void loadQuote()
  } catch (e) {
    if (id !== seq) return
    const msg = e instanceof Error ? e.message : '加载失败'
    if (report.value) {
      // 切换失败时回到当前预览对应的选项，保证导出内容与预览一致
      year.value = yearInput.value = report.value.targetYear
      decade.value = report.value.decadeIndex
      includeSanming.value = report.value.includeSanming
    } else error.value = msg
  } finally {
    if (id === seq) loading.value = false
  }
}

onMounted(async () => {
  if (isMockMode()) {
    error.value = '该功能暂不可用'
    loading.value = false
    return
  }
  try {
    if (auth.isLoggedIn && !auth.user) await auth.fetchMe().catch(() => null)
    if (!(await store.ensureContext(auth.user?.defaultProfile?.id))) {
      needChart.value = true
      loading.value = false
      return
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
    loading.value = false
    return
  }
  const ctx = store.context!
  includeSanming.value = ctx.includeSanming ?? true
  name.value = ctx.profileName ?? ''
  if (!ctx.profileName && ctx.profileId) {
    name.value = await profileApi.get(ctx.profileId).then((p) => p.name).catch(() => '')
  }
  await load()
})
onBeforeUnmount(() => window.clearTimeout(timer))

watch([name, hideName], () => {
  if (!report.value) return
  quoteSeq++
  price.value = null
  window.clearTimeout(timer)
  timer = window.setTimeout(loadQuote, 400)
})

function applyYear(y: unknown = yearInput.value) {
  if (!validYear(y)) return toast('年份需在 1900–2100 之间', 'error')
  yearInput.value = y
  if (y === year.value) return
  year.value = y
  decade.value = null
  void load(true)
}
function pickDecade(i: number) {
  decade.value = i
  void load(true)
}
function toggleSanming(v: boolean) {
  includeSanming.value = v
  void load(true)
}

const shownName = computed(() => (hideName.value ? '' : name.value.trim()))
const priceText = computed(() => {
  const q = price.value
  if (!q) return ''
  if (!q.enabled || q.cost === 0) return '导出 PDF 不消耗次数'
  if (q.freeUntil) return `这份报告已导出过，${formatDateTime(q.freeUntil)} 前再次下载不扣次数`
  return `导出将消耗 ${q.cost} 次（剩余 ${q.remaining} 次），同一份报告 ${q.freeHours} 小时内重复下载不再扣次`
})

async function exportPdf() {
  if (exporting.value || loading.value) return
  exporting.value = true
  try {
    const pass = await store.passOptions()
    const file = await withProfileFallback((body) => deepReportApi.pdf(body, pass))
    const url = URL.createObjectURL(file.blob)
    const a = document.createElement('a')
    a.href = url
    a.download = file.filename
    document.body.appendChild(a)
    a.click()
    a.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
    toast(file.charged ? `PDF 已导出，消耗 ${file.charged} 次` : 'PDF 已导出', 'success')
  } catch (e) {
    // 每份可能消耗多次，余额不一定为 0
    if (e instanceof ApiError && quotaExhaustedOwner(e.code)) void quota.refresh()
  } finally {
    exporting.value = false
    void loadQuote()
  }
}

const NUM = '一二三四五六七八九十'
function jump(id: string) {
  document.getElementById('dr-' + id)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
</script>

<template>
  <div class="page">
    <Loader v-if="loading && !report" />
    <section v-else-if="needChart" class="card empty">
      <h2>八字深度报告</h2>
      <p>请先排一个命盘，再生成深度报告。</p>
      <RouterLink to="/bazi" class="btn btn-primary">去排盘</RouterLink>
    </section>
    <section v-else-if="confirmPreview" class="card empty">
      <h2>八字深度报告</h2>
      <p>汇总总览、格局、{{ extras.isOn('QIONGTONG') ? '穷通调候、' : '' }}大运流年、婚姻、子女、事业、财运与迁移。预览将按一次新测算消耗 1 次。</p>
      <div class="row"><button type="button" class="btn btn-primary" @click="load(true)">生成预览</button><RouterLink to="/bazi" class="btn">返回排盘</RouterLink></div>
    </section>
    <section v-else-if="error" class="card empty">
      <h2>无法打开深度报告</h2>
      <p>{{ error }}</p>
      <div class="row"><button v-if="store.context && !isMockMode()" type="button" class="btn" @click="load(true)">重试</button><RouterLink to="/bazi" class="btn btn-primary">返回排盘</RouterLink></div>
    </section>

    <template v-else-if="report">
      <div class="page-head">
        <div>
          <h1>{{ shownName ? shownName + ' · ' : '' }}{{ report.title }}</h1>
          <p class="small">{{ priceText || '预览内容与导出的 PDF 一致' }}</p>
        </div>
        <div class="bottom-bar">
          <RouterLink to="/reading/overall" class="btn grow">返回专题</RouterLink>
          <button type="button" class="btn btn-primary grow" :disabled="exporting || loading" :aria-busy="exporting" @click="exportPdf">
            <Icon :name="exporting ? 'refresh' : 'save'" :size="17" :class="{ spin: exporting }" />{{ exporting ? '正在生成…' : '导出 PDF' }}
          </button>
        </div>
      </div>

      <section class="card opts" aria-label="报告选项">
        <div class="field">
          <label for="dr-name">报告姓名（选填）</label>
          <input id="dr-name" v-model="name" class="input" maxlength="32" :disabled="hideName || exporting" placeholder="不填则不显示" />
        </div>
        <div class="field">
          <label for="dr-year">流年年份</label>
          <div class="row nowrap">
            <input id="dr-year" v-model.number="yearInput" class="input yr" type="number" min="1900" max="2100" @keydown.enter="applyYear()" />
            <button type="button" class="btn btn-ink" :disabled="loading || exporting" @click="applyYear()">查看</button>
          </div>
        </div>
        <div v-if="report.chart.luck.decades.length" class="field">
          <label for="dr-decade">十年大运</label>
          <select id="dr-decade" class="select" :value="decade" :disabled="loading || exporting" @change="pickDecade(Number(($event.target as HTMLSelectElement).value))">
            <option v-for="d in report.chart.luck.decades" :key="d.index" :value="d.index">第{{ d.index }}步 {{ d.ganZhi }}{{ d.startYear != null ? `（${d.startYear}–${d.endYear}）` : '' }}</option>
          </select>
        </div>
        <div class="switches">
          <label class="sw"><JellySwitch v-model="hideName" label="隐藏姓名" :disabled="exporting" /><span>隐藏姓名</span></label>
          <label v-if="extras.isOn('SANMING')" class="sw"><JellySwitch :model-value="includeSanming" label="附加《三命通会》专题增强" :disabled="loading || exporting" @update:model-value="toggleSanming" /><span>附加《三命通会》</span></label>
        </div>
      </section>

      <nav class="toc" aria-label="报告目录">
        <button type="button" @click="jump('chart')">命盘</button>
        <button v-for="c in report.chapters" :key="c.key" type="button" @click="jump(c.key)">{{ c.title }}</button>
      </nav>

      <div class="content" :class="{ busy: loading }" :aria-busy="loading">
        <section id="dr-chart" class="chapter">
          <h2 class="ch-title">一、命盘</h2>
          <ChartBoard :chart="report.chart" />
          <FeatureSummary :chart="report.chart" />
          <LuckTimeline :chart="report.chart" />
        </section>
        <section v-for="(c, i) in report.chapters" :id="'dr-' + c.key" :key="c.key" class="chapter">
          <h2 class="ch-title">{{ NUM[i + 1] }}、{{ c.title }}</h2>
          <ReportBody v-for="p in c.parts" :key="p.title" :report="p.report" :embedded-title="p.title" :decade-busy="loading || exporting" @decade="pickDecade" />
        </section>
        <p class="muted small foot">规则库 v{{ report.ruleSetVersion }} · {{ report.disclaimer }}</p>
      </div>
    </template>
  </div>
</template>

<style scoped>
.opts { display: grid; grid-template-columns: minmax(160px, 1.2fr) auto minmax(180px, 1fr); gap: 16px 20px; align-items: end; }
.nowrap { flex-wrap: nowrap; }
.yr { width: 100px; text-align: center; }
.switches { grid-column: 1 / -1; display: flex; flex-wrap: wrap; gap: 12px 28px; }
.sw { display: inline-flex; align-items: center; gap: 10px; font-family: var(--serif); }
.toc { display: flex; gap: 6px; overflow-x: auto; padding-bottom: 4px; scrollbar-width: none; }
.toc button { flex: none; min-height: 36px; padding: 0 14px; border: 1px solid var(--line); border-radius: 999px; background: var(--card); font-family: var(--serif); font-size: 14px; color: var(--muted); cursor: pointer; }
.toc button:hover { border-color: var(--cinnabar); color: var(--cinnabar); }
.content { display: flex; flex-direction: column; gap: 36px; transition: opacity 0.2s; }
.content.busy { opacity: 0.5; pointer-events: none; }
.chapter { display: flex; flex-direction: column; gap: 18px; scroll-margin-top: 80px; }
.ch-title { font-size: 24px; color: var(--cinnabar); padding-bottom: 8px; border-bottom: 1px solid var(--gold); }
.foot { text-align: center; }
@media (max-width: 860px) {
  .opts { grid-template-columns: minmax(0, 1fr); }
  .toc { margin: 0 -14px; padding: 0 14px 4px; }
  .toc button { min-height: 44px; }
  .content { gap: 26px; }
}
</style>
