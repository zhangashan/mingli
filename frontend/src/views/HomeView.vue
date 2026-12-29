<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, profileApi, type BirthInput, type ChartOptions, type Profile, type Topic } from '@/api'
import ResultDisclaimer from '@/components/legal/ResultDisclaimer.vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import BirthForm from '@/components/form/BirthForm.vue'
import OptionsFields from '@/components/form/OptionsFields.vue'
import PillarPreview from '@/components/form/PillarPreview.vue'
import { quotaExhaustedOwner } from '@/api/http'
import SanmingPanel from '@/components/report/SanmingPanel.vue'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Icon from '@/components/ui/Icon.vue'
import MorphButton from '@/components/ui/MorphButton.vue'
import Taiji from '@/components/ui/Taiji.vue'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useReadingStore } from '@/stores/reading'
import { useUiStore } from '@/stores/ui'
import { GENDER_TEXT, RELATION_TEXT, TOPIC_GLYPH, defaultBirth, profilePillarsText, defaultOptions, normalizeBirth, normalizeOptions, parseTopic, validateBirth, validateOptions } from '@/utils/bazi'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()
const reading = useReadingStore()
const ui = useUiStore()
const extras = useSiteExtrasStore()
const topics = computed(() => extras.filterTopics(meta.topics))

const birth = ref<BirthInput>(defaultBirth())
const options = ref<ChartOptions>({ ...defaultOptions(), ...(auth.user?.preferences ?? {}) })
const profiles = ref<Profile[]>([])
const selected = ref<Profile | null>(null)
const isSanmingQuery = (q: unknown) => String(q ?? '').toUpperCase() === 'SANMING'
const topic = ref<Topic>(parseTopic(route.query.topic) ?? 'OVERALL')
/** 独立「三命通会」参考模式（/bazi?topic=SANMING） */
const sanmingMode = ref(isSanmingQuery(route.query.topic))
/** 附加《三命通会》专题增强，默认开启 */
const includeSanming = ref(true)
interface SanmingSource { recordId: number | null; profileId: number | null; birth: BirthInput; options: ChartOptions }
const sanmingSource = ref<SanmingSource | null>(null)
const error = ref('')
const submitBtn = ref<InstanceType<typeof MorphButton>>()

watch(() => auth.user?.preferences, (p, old) => {
  if (p && !old && !selected.value) options.value = { ...defaultOptions(), ...p }
})

async function loadProfiles() {
  try {
    profiles.value = (await profileApi.list({ size: 50 })).list
    const wanted = Number(route.query.profileId)
    if (wanted && !selected.value) {
      const p = profiles.value.find((x) => x.id === wanted)
      if (p) choose(p)
    }
  } catch {
    profiles.value = []
  }
}
onMounted(loadProfiles)
watch(() => ui.dataVersion, loadProfiles)
watch(() => route.query.topic, (q) => {
  sanmingMode.value = isSanmingQuery(q)
  if (!sanmingMode.value) topic.value = parseTopic(q) ?? 'OVERALL'
})

function pickTopic(t: Topic) {
  topic.value = t
  // 地址所属板块与所选专题不同（八字 / 穷通）时同步地址，保持与开关判断一致
  const crossesModule = (parseTopic(route.query.topic) === 'TIAO_HOU') !== (t === 'TIAO_HOU') && !(extras.isOn('BAZI') && extras.isOn('QIONGTONG'))
  if (sanmingMode.value || crossesModule) {
    sanmingMode.value = false
    router.replace({ path: '/bazi', query: { ...route.query, topic: t } })
  }
}
function pickSanming() {
  sanmingMode.value = true
  if (!isSanmingQuery(route.query.topic)) router.replace({ path: '/bazi', query: { ...route.query, topic: 'SANMING' } })
}
watch(() => route.query.profileId, (q) => {
  const wanted = Number(q)
  if (!wanted) return
  const p = profiles.value.find((x) => x.id === wanted)
  if (p) choose(p)
})

function choose(p: Profile | null) {
  selected.value = p
  error.value = ''
  if (p) {
    birth.value = { ...defaultBirth(), ...p.birth }
    options.value = { ...defaultOptions(), ...p.options }
  } else {
    birth.value = defaultBirth()
    options.value = { ...defaultOptions(), ...(auth.user?.preferences ?? {}) }
  }
}

const label = computed(() => (sanmingMode.value ? '查阅《三命通会》参考' : selected.value ? '一键重算' : '开始推算'))

async function submit() {
  const b = normalizeBirth(birth.value)
  const o = normalizeOptions(options.value)
  error.value = validateBirth(b) ?? validateOptions(o) ?? ''
  if (error.value) return false
  if (sanmingMode.value) {
    const pid = selected.value?.id ?? null
    // 先通过 POST /readings 生成已保存的推算记录，再用其 recordId 作为 readings/sanming 的 chartId
    let recordId: number | null = null
    // 八字板块关闭时直接调用三命接口，两个板块互不依赖
    if (extras.isOn('BAZI')) try {
      const res = await reading.start({ profileId: pid, profileName: selected.value?.name, birth: b, options: o, includeSanming: false }, 'OVERALL')
      recordId = res.recordId
    } catch (e) {
      // 记录未能保存时退回 profileId / birth 方式（后端允许 chartId 缺省时二选一）
      if (!pid || (e instanceof ApiError && quotaExhaustedOwner(e.code))) {
        error.value = e instanceof Error ? e.message : '排盘失败'
        return false
      }
    }
    sanmingSource.value = { recordId, profileId: pid, birth: b, options: o }
    window.setTimeout(() => document.getElementById('sanming-result')?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 400)
    return true
  }
  const res = await reading.start({ profileId: selected.value?.id, profileName: selected.value?.name, birth: b, options: o, includeSanming: includeSanming.value && extras.isOn('SANMING') }, topic.value)
  window.setTimeout(() => router.push(res.recordId ? `/report/${res.recordId}` : `/reading/${topic.value.toLowerCase()}`), 550)
  return true
}
</script>

<template>
  <div class="page home">
    <section class="hero">
      <Taiji class="hero-bg" :size="340" bagua />
      <div class="hero-text">
        <span class="seal solid">{{ sanmingMode ? '三命' : '子平' }}</span>
        <h1>干支历法排盘 · 溯源典籍</h1>
        <p>以《子平真诠》（某知名大师评注）、《原注滴天髓》《滴天髓阐微》《渊海子平》为子平格局之据，并另立《穷通宝鉴》穷通调候独立取用，兼收《三命通会》古法文献参考，每一条结论皆附原文出处。</p>
        <RouterLink v-if="extras.isOn('BAZI')" to="/hepan" class="btn" style="margin-top: 12px">八字合盘 · 两盘对照</RouterLink>
      </div>
      <div class="hero-side serif" aria-hidden="true"><span>道</span><span>法</span><span>自</span><span>然</span></div>
    </section>

    <div class="layout">
      <form class="card form" @submit.prevent="submitBtn?.run()">
        <h2 class="card-title">{{ selected ? '重算：' + selected.name : '快速排盘' }}<span class="spacer" />
          <button v-if="selected" type="button" class="btn btn-ghost" @click="choose(null)">改为新建</button>
        </h2>
        <div class="stack">
          <BirthForm v-model="birth" />
          <CloudDivider />
          <OptionsFields v-model="options" />
          <PillarPreview v-if="extras.isOn('BAZI')" :birth="birth" :options="options" />
          <div v-if="!sanmingMode" class="field">
            <label for="home-topic">推算专项</label>
            <select id="home-topic" v-model="topic" class="select">
              <option v-for="t in topics" :key="t.topic" :value="t.topic">{{ t.topic === 'TIAO_HOU' ? t.name + ' · 独立体系' : t.name }}</option>
            </select>
          </div>
          <div v-if="!sanmingMode && topic !== 'TIAO_HOU' && extras.isOn('SANMING')" class="sm-switch">
            <div class="sm-switch-text">
              <div class="serif">附加《三命通会》专题增强</div>
              <div class="muted small">开启后在报告末尾附上《三命通会》与本专题相关的古法条文，默认开启</div>
            </div>
            <JellySwitch v-model="includeSanming" label="附加《三命通会》专题增强" />
          </div>
          <div v-else-if="sanmingMode" class="sm-switch on">
            <span class="seal gold">三命</span>
            <div class="sm-switch-text">
              <div class="serif">《三命通会》古法参考 · 独立板块</div>
              <div class="muted small">对照六十甲子日时断、纳音五行与特殊外格三类条文。<button v-if="extras.isOn('BAZI')" type="button" class="linklike" @click="pickTopic('OVERALL')">返回八字专项推算</button></div>
            </div>
          </div>
          <p v-if="error" class="notice error" role="alert">{{ error }}</p>
        </div>
        <div class="bottom-bar actions">
          <MorphButton ref="submitBtn" class="grow" :label="label" :action="submit" block magnetic />
          <button type="button" class="btn" aria-label="存为命盘档案" @click="ui.openProfileEditor(selected ? { profile: selected } : { birth, options })">
            <Icon name="save" :size="18" /><span class="desktop-only">{{ selected ? '编辑档案' : '存为档案' }}</span>
          </button>
        </div>
      </form>

      <aside class="side">
        <section class="card">
          <h2 class="card-title">已有命盘<span class="spacer" />
            <button type="button" class="icon-btn" aria-label="新建命盘" @click="ui.openProfileEditor()"><Icon name="plus" /></button>
          </h2>
          <p v-if="!profiles.length" class="muted small">暂无命盘档案。保存常用命盘后，可在此一键重算。</p>
          <ul v-else class="plist">
            <li v-for="p in profiles.slice(0, 6)" :key="p.id">
              <button type="button" :class="{ on: selected?.id === p.id }" :aria-pressed="selected?.id === p.id" @click="choose(selected?.id === p.id ? null : p)">
                <span class="pn">{{ p.name }} <small>{{ RELATION_TEXT[p.relation] }} · {{ GENDER_TEXT[p.gender] }}</small></span>
                <span class="serif pp">{{ profilePillarsText(p) || '八字暂未返回' }}</span>
              </button>
            </li>
          </ul>
          <RouterLink v-if="profiles.length > 6" :to="{ path: '/profile', query: { tab: 'profiles' } }" class="more">查看全部档案</RouterLink>
        </section>
        <section class="card">
          <h2 class="card-title">专项推算</h2>
          <div class="topics">
            <button v-for="t in topics" :key="t.topic" type="button" :class="{ on: !sanmingMode && topic === t.topic }" :aria-pressed="!sanmingMode && topic === t.topic" @click="pickTopic(t.topic)">
              <span class="serif g">{{ TOPIC_GLYPH[t.topic] }}</span>{{ t.name }}<small v-if="t.topic === 'TIAO_HOU'" class="indep">独立体系</small>
            </button>
            <button v-if="extras.isOn('SANMING')" type="button" class="sanming-pick" :class="{ on: sanmingMode }" :aria-pressed="sanmingMode" @click="pickSanming">
              <span class="serif g">三命</span>《三命通会》<small class="indep">独立板块</small>
            </button>
          </div>
        </section>
        <section v-if="!auth.isLoggedIn" class="notice">
          <span>当前为游客身份，测算记录会临时保存。<RouterLink to="/auth" class="u">登录或注册</RouterLink>后将自动归档到您的账号。</span>
        </section>
      </aside>
    </div>

    <section v-if="sanmingMode && sanmingSource" id="sanming-result" class="sanming-result">
      <SanmingPanel :record-id="sanmingSource.recordId" :profile-id="sanmingSource.profileId" :birth="sanmingSource.birth" :options="sanmingSource.options" />
      <ResultDisclaimer class="disclaimer-gap" />
    </section>
  </div>
</template>

<style scoped>
.disclaimer-gap { margin-top: 16px; }
.hero { position: relative; overflow: hidden; display: flex; justify-content: space-between; align-items: center; padding: 34px 40px; border-radius: 12px;
  background: radial-gradient(circle at 80% 50%, #2c2720, var(--ink) 70%); color: #efe3c8; border: 1px solid #3a332a; }
.hero-bg { position: absolute; right: -60px; top: 50%; margin-top: -170px; color: var(--gold); opacity: 0.13; animation: spin 120s linear infinite; }
.hero-text { position: relative; }
.hero h1 { font-size: 32px; margin: 12px 0 8px; letter-spacing: 0.16em; color: #f4e6c6; }
.hero p { color: #b9ad98; }
.hero-side { position: relative; display: flex; flex-direction: column; font-size: 18px; line-height: 1.5; color: var(--gold-l); padding: 8px 10px; border: 1px solid rgba(184, 139, 74, 0.4); }
.layout { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(280px, 1fr); gap: 20px; align-items: start; }
.side { display: flex; flex-direction: column; gap: 20px; }
.actions { margin-top: 22px; }
.actions .grow { flex: 1; }
.actions > .btn { min-height: 46px; }
.plist { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.plist button { width: 100%; display: flex; flex-direction: column; align-items: flex-start; gap: 2px; padding: 10px 12px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; text-align: left; }
.plist button.on { border-color: var(--cinnabar); background: #fbf1ec; }
.pn { font-weight: 600; }
.pn small { font-weight: 400; color: var(--muted); margin-left: 4px; }
.pp { letter-spacing: 0.12em; color: #5b4a35; }
.more { display: block; margin-top: 10px; color: var(--cinnabar); font-size: 13px; }
.topics { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.topics button { display: flex; align-items: center; gap: 8px; min-height: 42px; padding: 0 10px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; font-size: 14px; }
.topics button.on { border-color: var(--cinnabar); color: var(--cinnabar); }
.g { width: 24px; height: 24px; display: grid; place-items: center; border: 1px solid var(--gold); color: #8f6a33; border-radius: 3px; font-size: 13px; }
.on .g { background: var(--cinnabar); border-color: var(--cinnabar); color: #fbeedd; }
.indep { margin-left: auto; padding: 0 5px; border: 1px solid var(--jade); border-radius: 3px; color: var(--jade); font-size: 11px; line-height: 1.5; white-space: nowrap; }
.u { text-decoration: underline; font-weight: 600; }
.topics button .g { flex: none; width: auto; min-width: 24px; padding: 0 2px; }
.topics .sanming-pick { grid-column: 1 / -1; }
.sm-switch { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 14px; border: 1px solid #e2d3b4; border-radius: 8px; background: linear-gradient(180deg, #fbf6ea, #f7f1e4); }
.sm-switch.on { justify-content: flex-start; border-color: var(--gold); }
.sm-switch-text { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.linklike { border: 0; background: none; padding: 0 0 0 6px; color: var(--cinnabar); text-decoration: underline; font: inherit; cursor: pointer; }
.sanming-result { scroll-margin-top: 76px; }
@media (max-width: 1100px) { .layout { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 860px) {
  .hero { padding: 22px 20px; }
  .hero h1 { font-size: 23px; letter-spacing: 0.1em; }
  .hero p { font-size: 13px; }
  .hero-side { font-size: 14px; margin-left: 12px; }
  .actions { margin-top: 0; }
  .topics button { min-height: 44px; }
  .more { padding: 12px 0; }
}
</style>
