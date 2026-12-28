<script setup lang="ts">
import { computed, reactive, ref, shallowRef, watch } from 'vue'
import { xiaoliurenApi, type Gender, type XlrFateScope, type XlrMeta, type XlrMode, type XlrMoment, type XlrRequest } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import MomentFields from './MomentFields.vue'
import { LUNAR_MONTHS, momentPayload, nowMoment } from './xlr'

const props = defineProps<{ meta: XlrMeta; busy: boolean }>()
const emit = defineEmits<{ submit: [req: XlrRequest] }>()

const mode = shallowRef<XlrMode>('TIME')
const topic = shallowRef('GENERAL')
const quickTopic = shallowRef('GENERAL')
const gender = shallowRef<Gender>('MALE')
const moment = ref<XlrMoment>(nowMoment())
const birth = ref<XlrMoment>({ calendarType: 'LUNAR', lunarYear: 1990, lunarMonth: 1, lunarDay: 1, hourBranch: 7, time: null })
const f = reactive({
  number: '', character: '', strokes: null as number | null, draw: null as number | null,
  subject: '父母', taiji: '自身', question: '',
  scope: 'NATAL' as XlrFateScope, age: 22, flowMonth: 1, pregnancyMonth: 1,
  name: '', nameStrokes: [] as number[], code: '', useBirth: false,
})
const error = shallowRef('')
const showAll = shallowRef(false)

const modeInfo = computed(() => props.meta.modes.find((m) => m.id === mode.value)!)
const topicInfo = computed(() => props.meta.topics.find((t) => t.id === topic.value)!)
const isCast = computed(() => mode.value !== 'FATE' && mode.value !== 'QUICK')
const special = computed(() => (isCast.value ? topicInfo.value.special : null))
const topics = computed(() => (showAll.value ? props.meta.topics : props.meta.topics.filter((t, i) => i < 16 || t.id === topic.value)))
const subjects = computed(() => props.meta.relatives.filter((r) => r !== '自身' || topic.value === 'TIMING'))
const scopes = computed(() => Object.entries(props.meta.fateScopes) as [XlrFateScope, string][])

watch(topic, () => { if (f.subject === '自身' && topic.value !== 'TIMING') f.subject = '父母' })
watch(() => f.scope, (s) => {
  if (s === 'CHILD' && f.age > 10) f.age = 5
  if ((s === 'YEAR' || s === 'MONTH') && f.age < 10) f.age = 22
})

async function lookup(text: string): Promise<number[]> {
  try { return (await xiaoliurenApi.strokes(text)).strokes } catch { return [...text].map(() => 0) }
}
watch(() => f.character, async (v) => {
  const c = v.trim().slice(0, 1)
  if (!c) { f.strokes = null; return }
  const [n] = await lookup(c)
  if (f.character.trim().slice(0, 1) === c) f.strokes = n || null
})
watch(() => f.name, async (v) => {
  const n = v.trim()
  if (!n) { f.nameStrokes = []; return }
  const s = await lookup(n.slice(0, 8))
  if (f.name.trim() === n) f.nameStrokes = s
})

function useNow() { moment.value = nowMoment() }
function randomNumber() { f.number = String(1 + Math.floor(Math.random() * 999)) }
function randomDraw() { f.draw = 1 + Math.floor(Math.random() * 12) }

function build(): XlrRequest | string {
  const base: XlrRequest = { mode: mode.value, gender: gender.value, question: f.question.trim() || null }
  const m = momentPayload(moment.value)
  const b = momentPayload(birth.value)
  if (mode.value === 'FATE') {
    if (f.scope !== 'NATAL' && !f.age && f.scope !== 'DECADE') return '请填写年龄'
    if (['YEAR', 'MONTH', 'CHILD'].includes(f.scope) && b.calendarType === 'LUNAR' && !b.lunarYear) return '流年、流月、小运需要填写出生年份'
    return { ...base, birth: b, fateScope: f.scope, age: f.scope === 'NATAL' ? null : f.age, flowMonth: f.scope === 'MONTH' ? f.flowMonth : null }
  }
  if (mode.value === 'QUICK') return { ...base, topic: quickTopic.value, birth: b, moment: m }
  const r: XlrRequest = { ...base, topic: topic.value, moment: m }
  switch (special.value) {
    case 'PREGNANCY': return { ...r, birth: b, age: f.age, pregnancyMonth: f.pregnancyMonth }
    case 'AUSPICIOUS': return { ...r, birth: f.useBirth ? b : null }
    case 'NAME': {
      const n = f.name.trim()
      if (!n) return '请输入姓名'
      if (f.nameStrokes.length !== n.length || f.nameStrokes.some((s) => !s)) return '请补全每个字的笔画数'
      return { ...r, name: n, nameStrokes: [...f.nameStrokes] }
    }
    case 'CODE':
      if (!/^\d+$/.test(f.code.trim())) return '请输入纯数字号码'
      return { ...r, code: f.code.trim() }
  }
  if (mode.value === 'NUMBER') {
    if (!/^\d+$/.test(f.number.trim()) || /^0+$/.test(f.number.trim())) return '请报一个大于 0 的整数'
    r.number = f.number.trim()
  }
  if (mode.value === 'DRAW') {
    if (!f.draw) return '请先抽一支签'
    r.drawBranch = f.draw
  }
  if (mode.value === 'CHAR') {
    if (!f.strokes) return '请输入一个汉字并确认笔画数'
    r.character = f.character.trim().slice(0, 1) || null
    r.strokes = f.strokes
  }
  if (topicInfo.value.needsSubject) r.subject = f.subject
  if (f.taiji !== '自身') r.taiji = f.taiji
  return r
}

function submit() {
  const r = build()
  if (typeof r === 'string') { error.value = r; return }
  error.value = ''
  emit('submit', r)
}
</script>

<template>
  <form class="card form" novalidate @submit.prevent="submit">
    <h2 class="card-title">起课</h2>
    <div class="modes" role="tablist" aria-label="起课方式">
      <button v-for="m in meta.modes" :key="m.id" type="button" role="tab" class="mode" :aria-selected="mode === m.id" @click="mode = m.id">{{ m.name }}</button>
    </div>
    <p class="hint">{{ modeInfo.description }}</p>

    <div class="cols">
      <div class="stack left">
        <template v-if="isCast && !special">
          <template v-if="mode === 'TIME'">
            <div class="row"><span class="label">占问时间</span><span class="spacer" /><button type="button" class="btn sm" @click="useNow"><Icon name="refresh" :size="15" />取当前时辰</button></div>
            <MomentFields v-model="moment" :branches="meta.branches" id-prefix="t" />
          </template>
          <template v-else-if="mode === 'NUMBER'">
            <div class="field">
              <label for="x-num">所报之数</label>
              <div class="row nowrap">
                <input id="x-num" v-model="f.number" class="input" inputmode="numeric" maxlength="20" placeholder="心中默念所问之事，随口报一个数" />
                <button type="button" class="btn" @click="randomNumber">随机一数</button>
              </div>
              <span class="muted small">原书以一个数字代替日，再加当时时辰起课；课例中亦可以年龄代日。</span>
            </div>
            <MomentFields v-model="moment" :branches="meta.branches" id-prefix="n" :show-date="false" />
          </template>
          <template v-else-if="mode === 'DRAW'">
            <MomentFields v-model="moment" :branches="meta.branches" id-prefix="d" :show-hour="false" />
            <div class="field">
              <div class="row"><span class="label">抽签</span><span class="spacer" /><button type="button" class="btn sm" @click="randomDraw">随手一抽</button></div>
              <div class="lots">
                <button v-for="b in meta.branches" :key="b.index" type="button" class="lot serif" :aria-pressed="f.draw === b.index" @click="f.draw = b.index">{{ b.name }}</button>
              </div>
            </div>
          </template>
          <template v-else-if="mode === 'CHAR'">
            <div class="grid-2">
              <div class="field"><label for="x-ch">随手写一字</label><input id="x-ch" v-model="f.character" class="input" maxlength="1" placeholder="如：吉" /></div>
              <div class="field"><label for="x-st">笔画数</label><input id="x-st" v-model.number="f.strokes" class="input" type="number" min="1" max="64" /></div>
            </div>
            <span class="muted small">笔画数自动带出，可按实际写法修改。</span>
            <MomentFields v-model="moment" :branches="meta.branches" id-prefix="c" :show-date="false" />
          </template>
        </template>

        <template v-else-if="special === 'PREGNANCY'">
          <span class="label">孕妇生日</span>
          <MomentFields v-model="birth" :branches="meta.branches" id-prefix="p" :show-hour="false" />
          <div class="grid-2">
            <div class="field"><label for="x-pa">怀孕时年龄</label><input id="x-pa" v-model.number="f.age" class="input" type="number" min="1" max="120" /></div>
            <div class="field"><label for="x-pm">怀孕月份（农历）</label>
              <select id="x-pm" v-model.number="f.pregnancyMonth" class="select"><option v-for="(m, i) in LUNAR_MONTHS" :key="m" :value="i + 1">{{ m }}</option></select></div>
          </div>
        </template>
        <template v-else-if="special === 'AUSPICIOUS'">
          <span class="label">拟选日期与时辰</span>
          <MomentFields v-model="moment" :branches="meta.branches" id-prefix="a" />
          <label class="check"><input v-model="f.useBirth" type="checkbox" />对照本人生日是否冲克</label>
          <MomentFields v-if="f.useBirth" v-model="birth" :branches="meta.branches" id-prefix="ab" :show-hour="false" />
        </template>
        <template v-else-if="special === 'NAME'">
          <div class="field"><label for="x-nm">姓名</label><input id="x-nm" v-model="f.name" class="input" maxlength="8" placeholder="如：李小龙" /></div>
          <div v-if="f.nameStrokes.length" class="strokes">
            <label v-for="(ch, i) in f.name.trim().split('')" :key="i" class="stroke"><b class="serif">{{ ch }}</b>
              <input v-model.number="f.nameStrokes[i]" class="input" type="number" min="1" max="64" :aria-label="ch + '的笔画数'" /></label>
          </div>
        </template>
        <template v-else-if="special === 'CODE'">
          <div class="field"><label for="x-cd">号码（手机号、QQ 号、车牌数字等）</label><input id="x-cd" v-model="f.code" class="input" inputmode="numeric" maxlength="40" placeholder="只填数字" /></div>
        </template>

        <template v-else-if="mode === 'FATE'">
          <span class="label">出生时间</span>
          <MomentFields v-model="birth" :branches="meta.branches" id-prefix="f" year-required />
          <div class="pills">
            <button v-for="[k, v] in scopes" :key="k" type="button" class="pill" :aria-pressed="f.scope === k" @click="f.scope = k">{{ v }}</button>
          </div>
          <div v-if="f.scope !== 'NATAL'" class="grid-2">
            <div class="field"><label for="x-fa">年龄（当年 − 出生年）</label><input id="x-fa" v-model.number="f.age" class="input" type="number" min="0" max="119" /></div>
            <div v-if="f.scope === 'MONTH'" class="field"><label for="x-fm">流月（农历）</label>
              <select id="x-fm" v-model.number="f.flowMonth" class="select"><option v-for="(m, i) in LUNAR_MONTHS" :key="m" :value="i + 1">{{ m }}</option></select></div>
          </div>
        </template>

        <template v-else-if="mode === 'QUICK'">
          <span class="label">本人生日</span>
          <MomentFields v-model="birth" :branches="meta.branches" id-prefix="qb" :show-hour="false" />
          <div class="row"><span class="label">占问时间</span><span class="spacer" /><button type="button" class="btn sm" @click="useNow"><Icon name="refresh" :size="15" />取当前时辰</button></div>
          <MomentFields v-model="moment" :branches="meta.branches" id-prefix="q" />
        </template>

        <div class="opts">
          <div class="field">
            <span class="label">{{ mode === 'FATE' ? '命主性别' : '问事人性别' }}</span>
            <div class="seg" role="group" aria-label="性别">
              <button type="button" :aria-pressed="gender === 'MALE'" @click="gender = 'MALE'">男</button>
              <button type="button" :aria-pressed="gender === 'FEMALE'" @click="gender = 'FEMALE'">女</button>
            </div>
          </div>
          <div v-if="isCast && topicInfo.needsSubject" class="field">
            <label for="x-sub">所问对象</label>
            <select id="x-sub" v-model="f.subject" class="select"><option v-for="r in subjects" :key="r">{{ r }}</option></select>
          </div>
          <div v-if="isCast && !special" class="field">
            <label for="x-tj">转太极</label>
            <select id="x-tj" v-model="f.taiji" class="select">
              <option v-for="r in meta.relatives" :key="r" :value="r">{{ r === '自身' ? '不转（以自身为主）' : '以' + r + '为自身' }}</option>
            </select>
          </div>
        </div>
      </div>

      <div class="stack right">
        <template v-if="isCast">
          <span class="label">占问事项</span>
          <div class="pills">
            <button v-for="t in topics" :key="t.id" type="button" class="pill" :aria-pressed="topic === t.id" @click="topic = t.id">{{ t.name }}</button>
            <button type="button" class="pill more" @click="showAll = !showAll">{{ showAll ? '收起' : '更多 ' + (meta.topics.length - 16) + ' 项' }}</button>
          </div>
          <p class="tinfo"><b>{{ topicInfo.name }}</b> · 用神：{{ topicInfo.yongShen }}<br />{{ topicInfo.description }}</p>
        </template>
        <template v-else-if="mode === 'QUICK'">
          <span class="label">所问事项</span>
          <div class="pills">
            <button type="button" class="pill" :aria-pressed="quickTopic === 'GENERAL'" @click="quickTopic = 'GENERAL'">综合</button>
            <button v-for="q in meta.quickItems" :key="q" type="button" class="pill" :aria-pressed="quickTopic === q" @click="quickTopic = q">{{ q }}</button>
          </div>
        </template>
        <template v-else>
          <span class="label">天地人三盘</span>
          <ul class="plates">
            <li><b class="serif">天</b>五星为天盘，随运而转</li>
            <li><b class="serif">人</b>地支为人盘，以自身定人事</li>
            <li><b class="serif">地</b>六宫为地盘，固定不动</li>
          </ul>
        </template>
        <div class="field">
          <label for="x-q">所问之事（选填）</label>
          <input id="x-q" v-model="f.question" class="input" maxlength="100" placeholder="一句话写下心中所问" />
        </div>
        <p v-if="error" class="notice error" role="alert">{{ error }}</p>
        <button type="submit" class="btn btn-primary cta serif" :disabled="busy">{{ busy ? '推算中…' : '起课推算' }}</button>
      </div>
    </div>
  </form>
</template>

<style scoped>
.modes { display: flex; flex-wrap: wrap; gap: 6px; border-bottom: 1px solid var(--line); }
.mode { border: 0; background: none; padding: 10px 16px; font-family: var(--serif); font-size: 16px; letter-spacing: 0.08em; color: var(--muted); border-bottom: 2px solid transparent; margin-bottom: -1px; }
.mode:hover { color: var(--text); }
.mode[aria-selected="true"] { color: var(--cinnabar); border-bottom-color: var(--cinnabar); font-weight: 600; }
.hint { margin: 12px 0 18px; font-size: 13px; color: var(--muted); }
.cols { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 28px; }
.right { border-left: 1px dashed var(--line-2); padding-left: 28px; }
.sm { min-height: 32px; padding: 0 10px; font-size: 13px; }
.nowrap { flex-wrap: nowrap; }
.pills { display: flex; flex-wrap: wrap; gap: 7px; }
.pill { border: 1px solid var(--line-2); background: #fffdf8; border-radius: 999px; padding: 4px 13px; font-size: 13.5px; transition: all 0.18s; }
.pill:hover { border-color: var(--gold); }
.pill[aria-pressed="true"] { background: var(--cinnabar); border-color: var(--cinnabar); color: #fbf3e6; }
.pill.more { border-style: dashed; color: var(--muted); }
.tinfo { font-size: 13px; color: var(--muted); background: var(--paper); border-radius: var(--r-s); padding: 10px 12px; }
.tinfo b { color: var(--text); font-family: var(--serif); }
.opts { display: flex; flex-wrap: wrap; gap: 14px; align-items: flex-end; }
.opts .field:not(:first-child) { flex: 1; min-width: 150px; }
.lots { display: grid; grid-template-columns: repeat(12, minmax(0, 1fr)); gap: 5px; }
.lot { height: 64px; border: 1px solid var(--line-2); border-radius: 4px 4px 2px 2px; background: linear-gradient(#fbf4e2, #f1e4c6); font-size: 17px; border-top: 5px solid var(--gold-l); transition: transform 0.2s var(--spring); }
.lot:hover { transform: translateY(-3px); }
.lot[aria-pressed="true"] { background: var(--cinnabar); color: #fbf3e6; border-color: var(--cinnabar); border-top-color: var(--gold-l); transform: translateY(-6px); }
.strokes { display: flex; flex-wrap: wrap; gap: 10px; }
.stroke { display: flex; flex-direction: column; align-items: center; gap: 4px; width: 72px; }
.stroke b { font-size: 22px; }
.stroke .input { text-align: center; padding: 6px; }
.check { display: flex; align-items: center; gap: 6px; font-size: 14px; }
.plates { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.plates li { display: flex; align-items: center; gap: 12px; padding: 10px 12px; background: var(--paper); border-radius: var(--r-s); font-size: 14px; }
.plates b { width: 32px; height: 32px; display: grid; place-items: center; border-radius: 50%; background: var(--ink-2); color: var(--gold-l); }
.cta { min-height: 48px; font-size: 17px; letter-spacing: 0.3em; margin-top: auto; }
@media (max-width: 960px) { .cols { grid-template-columns: minmax(0, 1fr); gap: 20px; } .right { border-left: 0; padding-left: 0; border-top: 1px dashed var(--line-2); padding-top: 18px; } }
@media (max-width: 860px) { .mode { padding: 10px 10px; font-size: 15px; } .lots { grid-template-columns: repeat(6, minmax(0, 1fr)); } .lot { height: 52px; } .pill { min-height: 36px; } }
</style>
