<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { profileApi, type BirthInput, type ChartOptions, type Profile, type Topic } from '@/api'
import BirthForm from '@/components/form/BirthForm.vue'
import OptionsFields from '@/components/form/OptionsFields.vue'
import PillarPreview from '@/components/form/PillarPreview.vue'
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

const birth = ref<BirthInput>(defaultBirth())
const options = ref<ChartOptions>({ ...defaultOptions(), ...(auth.user?.preferences ?? {}) })
const profiles = ref<Profile[]>([])
const selected = ref<Profile | null>(null)
const topic = ref<Topic>(parseTopic(route.query.topic) ?? 'OVERALL')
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
  topic.value = parseTopic(q) ?? 'OVERALL'
})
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

const label = computed(() => (selected.value ? '一键重算' : '开始推算'))

async function submit() {
  const b = normalizeBirth(birth.value)
  const o = normalizeOptions(options.value)
  error.value = validateBirth(b) ?? validateOptions(o) ?? ''
  if (error.value) return false
  const res = await reading.start({ profileId: selected.value?.id, profileName: selected.value?.name, birth: b, options: o }, topic.value)
  window.setTimeout(() => router.push(res.recordId ? `/report/${res.recordId}` : `/reading/${topic.value.toLowerCase()}`), 550)
  return true
}
</script>

<template>
  <div class="page home">
    <section class="hero">
      <Taiji class="hero-bg" :size="340" bagua />
      <div class="hero-text">
        <span class="seal solid">子平</span>
        <h1>干支历法排盘 · 溯源典籍</h1>
        <p>以《子平真诠评注》《原注滴天髓》《滴天髓阐微》《渊海子平》为子平格局之据，并另立《穷通宝鉴》穷通调候独立取用，每一条结论皆附原文出处。</p>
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
          <PillarPreview :birth="birth" :options="options" />
          <div class="field">
            <label for="home-topic">推算专项</label>
            <select id="home-topic" v-model="topic" class="select">
              <option v-for="t in meta.topics" :key="t.topic" :value="t.topic">{{ t.topic === 'TIAO_HOU' ? t.name + ' · 独立体系' : t.name }}</option>
            </select>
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
            <button v-for="t in meta.topics" :key="t.topic" type="button" :class="{ on: topic === t.topic }" :aria-pressed="topic === t.topic" @click="topic = t.topic">
              <span class="serif g">{{ TOPIC_GLYPH[t.topic] }}</span>{{ t.name }}<small v-if="t.topic === 'TIAO_HOU'" class="indep">独立体系</small>
            </button>
          </div>
        </section>
        <section v-if="!auth.isLoggedIn" class="notice">
          <span>当前为游客身份，测算记录会临时保存。<RouterLink to="/auth" class="u">登录或注册</RouterLink>后将自动归档到您的账号。</span>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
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
