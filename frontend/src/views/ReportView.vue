<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, type ChildrenSchool, type ReadingDetail, type Topic, type YearInfo } from '@/api'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { MODULE_DISABLED_TEXT, modulesOfPath } from '@/utils/modules'
import ChartBoard from '@/components/chart/ChartBoard.vue'
import FeatureSummary from '@/components/chart/FeatureSummary.vue'
import LuckTimeline from '@/components/chart/LuckTimeline.vue'
import ReportBody from '@/components/report/ReportBody.vue'
import ShareDialog from '@/components/report/ShareDialog.vue'
import SanmingPanel from '@/components/report/SanmingPanel.vue'
import FavoriteButton from '@/components/ui/FavoriteButton.vue'
import Icon from '@/components/ui/Icon.vue'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import Loader from '@/components/ui/Loader.vue'
import Modal from '@/components/ui/Modal.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useReadingStore } from '@/stores/reading'
import { useUiStore } from '@/stores/ui'
import { SCHOOL_FULL, currentYear, formatDateTime, parseTopic } from '@/utils/bazi'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()
const store = useReadingStore()
const ui = useUiStore()
const extras = useSiteExtrasStore()
const topics = computed(() => extras.filterTopics(meta.topics))

const detail = ref<ReadingDetail | null>(null)
const loading = ref(true)
const error = ref('')
const needChart = ref(false)
const shareOpen = ref(false)
const moreOpen = ref(false)
const overviewTrend = ref<YearInfo['trend']>([])
/** 报告页内查看独立「三命通会」参考板块 */
const sanmingView = ref(false)
const includeSanming = computed(() => store.context?.includeSanming ?? true)
let seq = 0

const report = computed(() => detail.value?.report)
const topic = computed<Topic>(() => report.value?.topic ?? parseTopic(route.params.topic) ?? 'OVERALL')
const topicMeta = computed(() => meta.topicOf(topic.value))
/** 契约：历史记录仍可查看，但所属板块关闭后不能再生成新结果 */
const frozen = computed(() => !!report.value && !extras.topicOn(report.value.topic))
const year = computed(() => report.value?.targetYear ?? currentYear())
const yearInput = ref(currentYear())

async function load() {
  sanmingView.value = false
  const id = ++seq
  error.value = ''
  needChart.value = false
  loading.value = true
  try {
    let d: ReadingDetail
    if (route.params.recordId) {
      const rid = Number(route.params.recordId)
      if (!Number.isFinite(rid)) throw new ApiError(40401, '记录不存在')
      d = store.current?.recordId === rid ? store.current : await store.open(rid)
    } else {
      const t = parseTopic(route.params.topic)
      if (!t) throw new ApiError(42201, '该专项暂不支持')
      if (auth.isLoggedIn && !auth.user) await auth.fetchMe().catch(() => null)
      if (!(await store.ensureContext(auth.user?.defaultProfile?.id))) {
        needChart.value = true
        detail.value = null
        return
      }
      const qy = Number(route.query.year)
      const qs = route.query.school as ChildrenSchool | undefined
      const qd = Number(route.query.decade)
      d = await store.show(t, {
        year: qy >= 1900 && qy <= 2100 ? qy : undefined,
        school: qs === 'ZHENQUAN_GUANSHA' || qs === 'DITIAN_SHISHANG' ? qs : undefined,
        decadeIndex: t === 'DECADE' && Number.isInteger(qd) && qd >= 1 ? qd : undefined,
      })
    }
    if (id !== seq) return
    detail.value = d
    yearInput.value = d.report.targetYear ?? currentYear()
    if (d.report.topic === 'OVERALL' && !overviewTrend.value.length && extras.isOn('BAZI')) {
      store.previewYear(currentYear()).then((r) => (overviewTrend.value = r?.yearInfo?.trend ?? [])).catch(() => undefined)
    }
  } catch (e) {
    if (id === seq) {
      detail.value = null
      error.value = e instanceof Error ? e.message : '加载失败'
    }
  } finally {
    if (id === seq) loading.value = false
  }
}
watch(() => route.fullPath, () => {
  if ((route.name === 'report' || route.name === 'reading') && !extras.closedFor(route.fullPath, modulesOfPath(route.path))) load()
}, { immediate: true })
watch(() => store.context?.birth, () => (overviewTrend.value = []))
watch(() => auth.isLoggedIn, (v) => v && store.refreshFavorites().catch(() => undefined), { immediate: true })

function goTopic(t: Topic, query: Record<string, string> = {}) {
  if (!extras.topicOn(t)) return toast(MODULE_DISABLED_TEXT)
  if (sanmingView.value && route.params.recordId) sanmingView.value = false
  router.push({ path: `/reading/${t.toLowerCase()}`, query })
}
/** 切换「附加《三命通会》专题增强」后按当前专题重新推算 */
async function toggleSanming(value: boolean) {
  if (loading.value) return
  store.setIncludeSanming(value)
  const id = ++seq
  loading.value = true
  try {
    const t = topic.value
    const d = await store.show(t, {
      year: t === 'YEAR' || t === 'TIAO_HOU' ? report.value?.targetYear ?? undefined : undefined,
      school: report.value?.childrenSchool,
      decadeIndex: t === 'DECADE' ? report.value?.decadeInfo?.index : undefined,
    })
    if (id !== seq) return
    detail.value = d
    if (d.recordId && route.params.recordId && String(d.recordId) !== String(route.params.recordId)) {
      router.replace(`/report/${d.recordId}`)
    }
  } catch (e) {
    if (id === seq) toast(e instanceof Error ? e.message : '切换失败', 'error')
  } finally {
    if (id === seq) loading.value = false
  }
}
/** 切换某一步十年大运：优先走 store.switchDecade，结果直接替换当前报告 */
async function goDecade(index: number) {
  if (frozen.value) return
  if (!Number.isInteger(index) || index < 1 || loading.value) return
  if (route.params.recordId) {
    const id = ++seq
    loading.value = true
    try {
      const d = await store.switchDecade(index)
      if (id === seq) detail.value = d
    } catch (e) {
      if (id === seq) toast(e instanceof Error ? e.message : '切换大运失败', 'error')
    } finally {
      if (id === seq) loading.value = false
    }
    return
  }
  goTopic('DECADE', { decade: String(index) })
}
function goYear(y: number) {
  if (frozen.value) return toast(MODULE_DISABLED_TEXT)
  if (!Number.isInteger(y) || y < 1900 || y > 2100) return toast('年份需在 1900–2100 之间', 'error')
  if (topic.value === 'TIAO_HOU') {
    goTopic('TIAO_HOU', { year: String(y) })
    return
  }
  goTopic('YEAR', { year: String(y) })
}
const shishang = computed({
  get: () => report.value?.childrenSchool === 'DITIAN_SHISHANG',
  set: (v) => goTopic(topic.value, { school: v ? 'DITIAN_SHISHANG' : 'ZHENQUAN_GUANSHA' }),
})

function requireLogin(what: string): boolean {
  if (auth.isLoggedIn) return true
  toast(`登录后即可${what}`)
  const rid = detail.value?.recordId
  router.push({ path: '/auth', query: { redirect: rid ? `/report/${rid}` : route.fullPath } })
  return false
}
async function favorite() {
  const d = detail.value
  if (!d?.recordId || !requireLogin('收藏')) return
  const next = !d.favorite
  d.favorite = next
  try {
    await store.toggleFavorite(d.recordId, next)
  } catch {
    d.favorite = !next
  }
}
function share() {
  if (detail.value?.recordId && requireLogin('分享')) shareOpen.value = true
}
function saveProfile() {
  moreOpen.value = false
  const c = store.context
  if (c) ui.openProfileEditor({ birth: c.birth, options: c.options })
}
function openDeepReport() {
  const query: Record<string, string> = {}
  if (report.value?.targetYear) query.year = String(report.value.targetYear)
  if (report.value?.decadeInfo) query.decade = String(report.value.decadeInfo.index)
  router.push({ path: '/deep-report', query })
}
function recalc() {
  moreOpen.value = false
  const pid = store.context?.profileId
  const query: Record<string, string> = pid ? { profileId: String(pid) } : {}
  if (!extras.isOn('BAZI')) query.topic = frozen.value ? '' : topic.value
  if (query.topic) return router.push({ path: '/bazi', query })
  delete query.topic
  router.push(extras.chartEntry(query) ?? '/')
}
</script>

<template>
  <div class="page">
    <Loader v-if="loading && !detail" />
    <section v-else-if="needChart" class="card empty">
      <h2>{{ topicMeta.name }}</h2>
      <p>请先排一个命盘，再查看专项推算。</p>
      <RouterLink :to="{ path: '/bazi', query: { topic: topic.toLowerCase() } }" class="btn btn-primary">去排盘</RouterLink>
    </section>
    <section v-else-if="error" class="card empty">
      <h2>无法打开报告</h2>
      <p>{{ error }}</p>
      <div class="row"><button type="button" class="btn" @click="load">重试</button><RouterLink v-if="extras.chartEntry()" :to="extras.chartEntry()!" class="btn btn-primary">返回排盘</RouterLink></div>
    </section>

    <template v-else-if="detail && report">
      <div class="page-head">
        <div>
          <h1>{{ store.context?.profileName ? store.context.profileName + ' · ' : '' }}{{ report.topicName }}</h1>
          <p class="small">推算于 {{ formatDateTime(detail.createdAt) }}</p>
        </div>
        <div class="bottom-bar">
          <FavoriteButton class="grow" :active="detail.favorite" :count="store.favoriteCount" :disabled="!detail.recordId" @toggle="favorite" />
          <button type="button" class="btn btn-primary grow" :disabled="!detail.recordId" @click="share"><Icon name="share" :size="17" />分享</button>
          <button type="button" class="btn desktop-only" @click="saveProfile"><Icon name="save" :size="17" />存为档案</button>
          <button v-if="extras.chartEntry()" type="button" class="btn desktop-only" @click="recalc"><Icon name="refresh" :size="17" />重新排盘</button>
          <button type="button" class="btn more-btn" aria-label="更多操作" @click="moreOpen = true"><Icon name="more" /></button>
        </div>
      </div>

      <nav v-if="topics.length || extras.isOn('SANMING') || extras.isOn('BAZI')" class="tabs" aria-label="专项切换">
        <button v-if="extras.isOn('BAZI')" type="button" class="deep" @click="openDeepReport"><Icon name="book" :size="15" />深度报告 · 导出 PDF</button>
        <button v-for="t in topics" :key="t.topic" type="button" :class="{ on: !sanmingView && t.topic === topic, tiaohou: t.topic === 'TIAO_HOU' }" :aria-current="!sanmingView && t.topic === topic ? 'page' : undefined" @click="goTopic(t.topic)">{{ t.name }}<small v-if="t.topic === 'TIAO_HOU'"> · 独立</small></button>
        <button v-if="extras.isOn('SANMING')" type="button" class="sanming" :class="{ on: sanmingView }" :aria-current="sanmingView ? 'page' : undefined" @click="sanmingView = true">《三命通会》<small> · 独立</small></button>
      </nav>

      <div v-if="sanmingView && extras.isOn('SANMING')" class="content">
        <ChartBoard :chart="detail.chart" />
        <SanmingPanel in-reading :record-id="detail.recordId" :profile-id="store.context?.profileId ?? null" :birth="store.context?.birth ?? detail.birth ?? null" :options="store.context?.options ?? detail.options ?? null" :chart="detail.chart" />
      </div>
      <div v-else class="content" :class="{ busy: loading }" :aria-busy="loading">
        <p v-if="frozen" class="notice" role="status">{{ MODULE_DISABLED_TEXT }}，已保存的记录仍可查看，暂不能重新推算或切换。</p>
        <section v-if="!frozen && topic !== 'TIAO_HOU' && extras.isOn('SANMING')" class="card ctrl">
          <div><div class="serif">附加《三命通会》专题增强</div><div class="muted small">在报告末尾附上《三命通会》与本专题相关的古法条文</div></div>
          <JellySwitch :model-value="includeSanming" label="附加《三命通会》专题增强" :disabled="loading" @update:model-value="toggleSanming" />
        </section>
        <section v-if="!frozen && (topicMeta.requiresYear || topic === 'TIAO_HOU')" class="card ctrl">
          <span class="serif">{{ topic === 'TIAO_HOU' ? '调候流年（可选）' : '流年年份' }}</span>
          <div class="row">
            <button type="button" class="btn" aria-label="上一年" @click="goYear(year - 1)">−</button>
            <input v-model.number="yearInput" class="input yr" type="number" min="1900" max="2100" aria-label="流年年份" @keydown.enter="goYear(yearInput)" />
            <button type="button" class="btn" aria-label="下一年" @click="goYear(year + 1)">+</button>
            <button type="button" class="btn btn-ink" @click="goYear(yearInput)">查看</button>
          </div>
        </section>
        <section v-if="!frozen && topicMeta.supportsSchool" class="card ctrl">
          <div><div class="serif">子女星流派</div><div class="muted small">{{ SCHOOL_FULL[report.childrenSchool] }}</div></div>
          <JellySwitch v-model="shishang" label="子女星流派：开启为食伤派，关闭为官煞派" on-text="食伤派" off-text="官煞派" />
        </section>

        <template v-if="topic === 'OVERALL'">
          <ChartBoard :chart="detail.chart" />
          <FeatureSummary :chart="detail.chart" />
          <LuckTimeline :chart="detail.chart" :trend="overviewTrend" :active-year="currentYear()" @year="goYear" />
          <ReportBody :report="report" />
        </template>
        <template v-else>
          <LuckTimeline v-if="report.yearInfo" :chart="detail.chart" :trend="report.yearInfo.trend" :active-year="report.yearInfo.year" @year="goYear" />
          <ReportBody :report="report" :readonly="frozen" :decade-busy="loading" @decade="goDecade" />
          <details class="chart-fold">
            <summary>查看四柱命盘</summary>
            <ChartBoard :chart="detail.chart" />
          </details>
        </template>
      </div>

      <ResultDisclaimer />
      <ShareDialog v-if="detail.recordId" :open="shareOpen" :record-id="detail.recordId" :share-token="detail.shareToken" @close="shareOpen = false" @change="detail.shareToken = $event" />
      <Modal :open="moreOpen" title="更多操作" variant="sheet" @close="moreOpen = false">
        <div class="stack">
          <button type="button" class="btn" @click="saveProfile"><Icon name="save" :size="18" />存为命盘档案</button>
          <button v-if="extras.chartEntry()" type="button" class="btn" @click="recalc"><Icon name="refresh" :size="18" />重新排盘</button>
          <RouterLink :to="{ path: '/profile', query: { tab: 'history' } }" class="btn"><Icon name="history" :size="18" />测算记录</RouterLink>
        </div>
      </Modal>
    </template>
  </div>
</template>

<style scoped>
.tabs { display: flex; gap: 6px; overflow-x: auto; padding-bottom: 4px; scrollbar-width: none; }
.tabs button { flex: none; min-height: 38px; padding: 0 14px; border: 1px solid var(--line); border-radius: 999px; background: var(--card); font-family: var(--serif); font-size: 14px; color: var(--muted); transition: all 0.2s; }
.tabs button.on { background: var(--ink-2); border-color: var(--ink-2); color: var(--gold-l); }
.tabs button.tiaohou { border-color: var(--jade); color: var(--jade); }
.tabs button.tiaohou.on { background: var(--jade); border-color: var(--jade); color: #f4fbf8; }
.tabs button.deep { display: inline-flex; align-items: center; gap: 6px; border-color: var(--cinnabar); color: var(--cinnabar); background: var(--cinnabar-bg); }
.tabs button small { font-size: 11px; }
.tabs button.sanming { border-color: var(--gold); color: #8f6a33; }
.tabs button.sanming.on { background: #8f6a33; border-color: #8f6a33; color: #fbf1e3; }
.content { display: flex; flex-direction: column; gap: 20px; transition: opacity 0.2s; }
.content.busy { opacity: 0.5; pointer-events: none; }
.ctrl { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; padding: 14px 20px; }
.yr { width: 100px; text-align: center; }
.chart-fold summary { cursor: pointer; color: var(--muted); padding: 10px 0; font-family: var(--serif); }
.more-btn { display: none; }
@media (max-width: 860px) {
  .tabs { margin: 0 -14px; padding: 0 14px 4px; }
  .tabs button { min-height: 44px; }
  .content { gap: 14px; }
  .more-btn { display: inline-flex; padding: 0 12px; }
  .ctrl { padding: 12px 14px; }
  .yr { width: 84px; }
  .chart-fold summary { min-height: 44px; }
}
</style>
