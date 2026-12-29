<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, shallowRef } from 'vue'
import type { LiuyaoGender, LiuyaoMethod, LiuyaoRequest, LiuyaoSchool } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import AskDetailFields from './AskDetailFields.vue'
import { askDetailParams, emptyAskDetail, type AskDetail, COIN_VALUE_NAME, LINE_NAMES, METHODS, YONGSHEN_OVERRIDES, ZHU_SCHOOL_LABEL, nowLocalInput, type TopicOption } from './liuyao'
import { HEXAGRAM_OPTIONS } from './hexagrams'

const props = defineProps<{ topics: TopicOption[]; busy: boolean }>()
const emit = defineEmits<{ submit: [req: LiuyaoRequest] }>()

const method = shallowRef<LiuyaoMethod>('COIN')
const topic = shallowRef('GENERAL')
const gender = shallowRef<LiuyaoGender | ''>('')
const school = shallowRef<LiuyaoSchool>('STANDARD')
const yongshenOverride = shallowRef('')
const datetime = shallowRef(nowLocalInput())
const f = reactive({ num1: '', num2: '', num3: '', hexagramKey: '1-1', question: '' })
const detail = shallowRef<AskDetail>(emptyAskDetail())
const NO_SUBSCENES: string[] = []
const manualMoving = shallowRef<number[]>([])
const error = shallowRef('')

/** 每爻三枚铜钱：true = 背（阳，3），false = 字（阴，2）；null = 未摇 */
type Coin = boolean | null
const coinRows = reactive<Coin[][]>(Array.from({ length: 6 }, () => [null, null, null]))
const autoRows = reactive<Coin[][]>(Array.from({ length: 6 }, () => [null, null, null]))
const autoRunning = shallowRef(false)
const autoStep = shallowRef(-1)
let autoTimer: ReturnType<typeof setTimeout> | null = null
const reduceMotion = typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

const methodInfo = computed(() => METHODS.find((m) => m.id === method.value)!)
const topicInfo = computed(() => props.topics.find((t) => t.code === topic.value))
const qLen = computed(() => [...f.question].length)

function rowValue(row: Coin[]): number | null {
  if (row.some((c) => c == null)) return null
  return row.reduce<number>((s, c) => s + (c ? 3 : 2), 0)
}
const coinValues = computed(() => coinRows.map(rowValue))
const autoValues = computed(() => autoRows.map(rowValue))
const coinDone = computed(() => coinValues.value.filter((v) => v != null).length)
const autoDone = computed(() => !autoRunning.value && autoValues.value.every((v) => v != null))

function toggleCoin(r: number, c: number) {
  const cur = coinRows[r][c]
  coinRows[r][c] = cur == null ? false : !cur
}
function setCoin(r: number, c: number, back: boolean) { coinRows[r][c] = back }
function resetCoins() { coinRows.forEach((row) => row.fill(null)) }
function randomCoins() { coinRows.forEach((row) => row.forEach((_, i) => { row[i] = Math.random() < 0.5 })) }

function stopAuto() { if (autoTimer) { clearTimeout(autoTimer); autoTimer = null } }
onBeforeUnmount(stopAuto)

function runAuto() {
  stopAuto()
  autoRows.forEach((row) => row.fill(null))
  autoRunning.value = true
  autoStep.value = 0
  const finals = Array.from({ length: 6 }, () => Array.from({ length: 3 }, () => Math.random() < 0.5))
  if (reduceMotion) {
    finals.forEach((row, i) => row.forEach((v, j) => { autoRows[i][j] = v }))
    autoRunning.value = false
    autoStep.value = 6
    return
  }
  const tick = (step: number) => {
    if (step >= 6) {
      autoRunning.value = false
      autoStep.value = 6
      autoTimer = null
      return
    }
    autoStep.value = step
    // 翻转过程中快速变换正反面
    let flips = 0
    const spin = () => {
      if (flips < 5) {
        finals[step].forEach((_, j) => { autoRows[step][j] = Math.random() < 0.5 })
        flips++
        autoTimer = setTimeout(spin, 90)
      } else {
        finals[step].forEach((v, j) => { autoRows[step][j] = v })
        autoTimer = setTimeout(() => tick(step + 1), 260)
      }
    }
    spin()
  }
  tick(0)
}

function toggleManualMoving(p: number) {
  manualMoving.value = manualMoving.value.includes(p) ? manualMoving.value.filter((x) => x !== p) : [...manualMoving.value, p].sort()
}

function useNow() { datetime.value = nowLocalInput() }

function intOrNull(v: string, label: string): number | null | string {
  const s = v.trim()
  if (!s) return null
  const n = Number(s)
  if (!Number.isInteger(n) || n <= 0 || n > 999999999) return label + '须为正整数'
  return n
}

function build(): LiuyaoRequest | string {
  const req: LiuyaoRequest = { method: method.value, topic: topic.value, school: school.value }
  if (datetime.value) req.datetime = datetime.value
  if (method.value === 'COIN') {
    const vals = coinValues.value
    if (vals.some((v) => v == null)) return `请自下而上点选六爻的铜钱（已完成 ${coinDone.value}/6 爻）`
    req.coins = vals as number[]
  } else if (method.value === 'AUTO') {
    if (autoRunning.value) return '铜钱尚在翻转，请稍候'
    if (autoValues.value.some((v) => v == null)) return '请先点击「开始摇卦」逐爻摇出六爻'
  } else if (method.value === 'NUMBER') {
    const a = intOrNull(f.num1, '第一个数')
    const b = intOrNull(f.num2, '第二个数')
    const c = intOrNull(f.num3, '第三个数')
    if (typeof a === 'string') return a
    if (typeof b === 'string') return b
    if (typeof c === 'string') return c
    if (a == null) return '请至少填写第一个数'
    if (c != null && b == null) return '填写第三个数前请先填写第二个数'
    req.num1 = a
    if (b != null) req.num2 = b
    if (c != null) req.num3 = c
  } else if (method.value === 'MANUAL') {
    req.hexagramKey = f.hexagramKey
    if (manualMoving.value.length) req.movingLines = [...manualMoving.value]
  }
  if (yongshenOverride.value) req.yongshenOverride = yongshenOverride.value
  if (topic.value === 'MARRIAGE' && gender.value) req.gender = gender.value
  const q = f.question.trim()
  if ([...q].length > 100) return '备忘问题不能超过 100 字'
  if (q) req.question = q
  return { ...req, ...askDetailParams(detail.value) }
}

function submit() {
  const r = build()
  if (typeof r === 'string') { error.value = r; return }
  error.value = ''
  emit('submit', r)
}

const displayRows = [5, 4, 3, 2, 1, 0]
function lineClass(v: number | null) {
  return { yang: v === 7 || v === 9, yin: v === 6 || v === 8, moving: v === 6 || v === 9 }
}
</script>

<template>
  <section class="card bench" aria-labelledby="ly-bench-title">
    <h2 id="ly-bench-title" class="card-title">起卦工作台<span class="spacer" /><span class="muted small hint">{{ methodInfo.hint }}</span></h2>

    <div class="seg block methods" role="tablist" aria-label="起卦方式">
      <button v-for="m in METHODS" :key="m.id" type="button" role="tab" :aria-selected="method === m.id" @click="method = m.id; error = ''">{{ m.label }}</button>
    </div>

    <form class="fields" @submit.prevent="submit">
      <!-- 三钱摇卦 / 自动摇卦 -->
      <div v-if="method === 'COIN' || method === 'AUTO'" class="coin-area">
        <div class="coin-head">
          <p class="muted small">三枚铜钱：<b>背</b>为阳记三，<b>字</b>为阴记二。三背为老阳（○动），三字为老阴（×动），一背为少阳，二背为少阴。自下而上逐爻。</p>
          <div class="row coin-tools">
            <template v-if="method === 'COIN'">
              <span class="tag">已完成 {{ coinDone }}/6 爻</span>
              <button type="button" class="btn" @click="randomCoins">随机摇出</button>
              <button type="button" class="btn" @click="resetCoins"><Icon name="refresh" :size="16" />一键重摇</button>
            </template>
            <template v-else>
              <button type="button" class="btn btn-ink" :disabled="autoRunning" @click="runAuto">{{ autoRunning ? '摇卦中…' : autoDone ? '重新摇卦' : '开始摇卦' }}</button>
              <span class="muted small">自动摇卦由服务端生成铜钱结果，排盘以服务端结果为准。</span>
            </template>
          </div>
        </div>
        <ol class="coin-rows" :aria-label="method === 'COIN' ? '三钱摇卦，自上爻至初爻' : '自动摇卦结果'">
          <li v-for="r in displayRows" :key="r" class="coin-row" :class="{ active: method === 'AUTO' && autoRunning && autoStep === r }">
            <span class="pos serif">{{ LINE_NAMES[r] }}</span>
            <div class="coins">
              <template v-for="c in 3" :key="c">
                <button v-if="method === 'COIN'" type="button" class="coin" :class="{ back: coinRows[r][c - 1] === true, zi: coinRows[r][c - 1] === false }"
                  :aria-label="`${LINE_NAMES[r]}第${c}枚铜钱：${coinRows[r][c - 1] == null ? '未选' : coinRows[r][c - 1] ? '背' : '字'}，点击切换`"
                  @click="toggleCoin(r, c - 1)" @contextmenu.prevent="setCoin(r, c - 1, true)">
                  <span class="coin-face serif">{{ coinRows[r][c - 1] == null ? '·' : coinRows[r][c - 1] ? '背' : '字' }}</span>
                </button>
                <span v-else class="coin still" :class="{ back: autoRows[r][c - 1] === true, zi: autoRows[r][c - 1] === false, spinning: autoRunning && autoStep === r }" aria-hidden="true">
                  <span class="coin-face serif">{{ autoRows[r][c - 1] == null ? '·' : autoRows[r][c - 1] ? '背' : '字' }}</span>
                </span>
              </template>
            </div>
            <span class="val serif" :class="{ mv: (method === 'COIN' ? coinValues[r] : autoValues[r]) === 6 || (method === 'COIN' ? coinValues[r] : autoValues[r]) === 9 }">
              <template v-if="(method === 'COIN' ? coinValues[r] : autoValues[r]) != null">{{ COIN_VALUE_NAME[(method === 'COIN' ? coinValues[r] : autoValues[r])!] }}</template>
              <template v-else>—</template>
            </span>
            <span class="mini-line" :class="lineClass(method === 'COIN' ? coinValues[r] : autoValues[r])" aria-hidden="true">
              <i /><i />
              <em v-if="(method === 'COIN' ? coinValues[r] : autoValues[r]) === 9">○</em>
              <em v-else-if="(method === 'COIN' ? coinValues[r] : autoValues[r]) === 6">×</em>
            </span>
          </li>
        </ol>
      </div>

      <!-- 时间 -->
      <div v-else-if="method === 'TIME'" class="grid-2">
        <div class="field">
          <label for="ly-dt">起卦时间（北京时间）</label>
          <div class="row now-row">
            <input id="ly-dt" v-model="datetime" type="datetime-local" class="input" />
            <button type="button" class="btn" @click="useNow"><Icon name="refresh" :size="16" />当前时刻</button>
          </div>
        </div>
        <p class="muted small explain">时间起卦沿用梅花易数法：以年支数、农历月数、日数之和定上卦，再加时辰数定下卦与动爻。具体取数见装卦后的起卦说明。</p>
      </div>

      <!-- 数字 -->
      <div v-else-if="method === 'NUMBER'" class="stack-s">
        <div class="grid-3">
          <div class="field"><label for="ly-n1">第一个数 <em>上卦</em></label><input id="ly-n1" v-model="f.num1" class="input" inputmode="numeric" placeholder="正整数" /></div>
          <div class="field"><label for="ly-n2">第二个数 <em>下卦，可空</em></label><input id="ly-n2" v-model="f.num2" class="input" inputmode="numeric" placeholder="可空" /></div>
          <div class="field"><label for="ly-n3">第三个数 <em>动爻，可空</em></label><input id="ly-n3" v-model="f.num3" class="input" inputmode="numeric" placeholder="可空" /></div>
        </div>
        <p class="muted small explain">可报一至三个正整数。只报一个数时，以该数定上卦、以时辰定下卦；报两个数时，以两数定上下卦，再加时辰定动爻；报三个数时，第三个数定动爻。具体取法见装卦后的起卦说明。</p>
      </div>

      <!-- 手动 -->
      <div v-else class="manual">
        <div class="field">
          <label for="ly-hex">本卦（六十四卦）</label>
          <select id="ly-hex" v-model="f.hexagramKey" class="select">
            <optgroup v-for="g in HEXAGRAM_OPTIONS" :key="g.palace" :label="g.palace + '宫（' + g.element + '）'">
              <option v-for="h in g.items" :key="h.key" :value="h.key">{{ h.name }} · {{ h.role }}</option>
            </optgroup>
          </select>
        </div>
        <div class="field">
          <span class="label" id="ly-mv-label">动爻（可多选，不选为静卦）</span>
          <div class="mv-chips" role="group" aria-labelledby="ly-mv-label">
            <button v-for="n in 6" :key="n" type="button" class="chip mv" :aria-pressed="manualMoving.includes(n)" @click="toggleManualMoving(n)">{{ LINE_NAMES[n - 1] }}</button>
          </div>
        </div>
      </div>

      <!-- 时间（非时间起卦时用于定四柱干支） -->
      <div v-if="method !== 'TIME'" class="field time-inline">
        <label for="ly-dt2">起卦时间（用于排四柱干支、月建、日辰与旬空）</label>
        <div class="row now-row">
          <input id="ly-dt2" v-model="datetime" type="datetime-local" class="input" />
          <button type="button" class="btn" @click="useNow">当前时刻</button>
        </div>
      </div>

      <!-- 专题 / 用神 / 体系 -->
      <div class="grid-3 opts">
        <div class="field">
          <label for="ly-topic">研习专题</label>
          <select id="ly-topic" v-model="topic" class="select">
            <option v-for="t in topics" :key="t.code" :value="t.code">{{ t.title }}</option>
          </select>
          <p v-if="topicInfo?.defaultYongshen" class="muted small topic-note">默认用神：{{ topicInfo.defaultYongshen }}</p>
        </div>
        <div v-if="topic === 'MARRIAGE'" class="field">
          <span class="label" id="ly-gender-label">求测性别 <span class="muted">（可选）</span></span>
          <div class="seg block" role="radiogroup" aria-labelledby="ly-gender-label">
            <button type="button" role="radio" :aria-checked="gender === ''" @click="gender = ''">未指明</button>
            <button type="button" role="radio" :aria-checked="gender === 'MALE'" @click="gender = 'MALE'">男</button>
            <button type="button" role="radio" :aria-checked="gender === 'FEMALE'" @click="gender = 'FEMALE'">女</button>
          </div>
          <p class="muted small topic-note">{{ gender ? (gender === 'MALE' ? '男占婚姻，默认以妻财为用神。' : '女占婚姻，默认以官鬼为用神。') : '未指明性别时，婚姻专题暂以应爻为用神。' }}</p>
        </div>
        <div class="field">
          <label for="ly-ys">用神覆盖 <span class="muted">（可选）</span></label>
          <select id="ly-ys" v-model="yongshenOverride" class="select">
            <option value="">按专题默认</option>
            <option v-for="y in YONGSHEN_OVERRIDES" :key="y" :value="y">{{ y }}</option>
          </select>
        </div>
        <div class="field">
          <span class="label" id="ly-school-label">研习体系</span>
          <div class="seg block" role="radiogroup" aria-labelledby="ly-school-label">
            <button type="button" role="radio" :aria-checked="school === 'STANDARD'" @click="school = 'STANDARD'">通行</button>
            <button type="button" role="radio" :aria-checked="school === 'ZHU_CHENBIN'" @click="school = 'ZHU_CHENBIN'">{{ ZHU_SCHOOL_LABEL }}</button>
          </div>
        </div>
      </div>

      <div class="field">
        <label for="ly-q">备忘问题 <span class="muted">（可选）</span></label>
        <div class="q-wrap">
          <textarea id="ly-q" v-model="f.question" class="textarea" rows="2" maxlength="120" placeholder="记下所问之事，便于日后对照研习" />
          <span class="counter small" :class="{ over: qLen > 100 }">{{ qLen }}/100</span>
        </div>
      </div>

      <AskDetailFields v-model="detail" :subscenes="topicInfo?.subscenes ?? NO_SUBSCENES" :topic-title="topicInfo?.title ?? ''" />

      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      <div class="actions">
        <button type="submit" class="btn btn-primary cast" :disabled="busy || (method === 'AUTO' && autoRunning)">{{ busy ? '装卦中…' : '装卦排盘' }}</button>
      </div>
    </form>
  </section>
</template>

<style scoped>
.bench { display: flex; flex-direction: column; gap: 16px; }
.fields { display: flex; flex-direction: column; gap: 16px; }
.hint { font-weight: 400; }
.methods button { min-height: 44px; }
.now-row { gap: 8px; flex-wrap: nowrap; }
.now-row .input { flex: 1; min-width: 0; }
.now-row .btn { flex: none; min-height: 44px; }
.input, .select, .textarea { font-size: 16px; }
.explain { align-self: end; line-height: 1.7; padding-bottom: 8px; }
.field em { font-style: normal; color: var(--faint); font-size: 12px; margin-left: 4px; }

.coin-area { display: flex; flex-direction: column; gap: 10px; }
.coin-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.coin-head p { flex: 1 1 320px; line-height: 1.7; }
.coin-tools { gap: 8px; }
.coin-tools .btn { min-height: 44px; }
.coin-rows { list-style: none; margin: 0; padding: 8px 12px; display: flex; flex-direction: column; gap: 6px; border: 1px solid var(--line); border-radius: var(--r-s); background: #fbf8f0; }
.coin-row { display: grid; grid-template-columns: 48px auto minmax(52px, 1fr) 96px; align-items: center; gap: 12px; padding: 4px 6px; border-radius: 6px; transition: background 0.2s; }
.coin-row.active { background: #f4ead3; }
.pos { color: #6b5436; font-size: 14px; }
.coins { display: flex; gap: 8px; }
.coin { width: 46px; height: 46px; border-radius: 50%; border: 2px solid #b08d57; background: radial-gradient(circle at 35% 30%, #f6e7c1, #d9b878 70%, #b8904f); color: #5a4322;
  display: grid; place-items: center; position: relative; box-shadow: inset 0 0 0 3px rgba(255, 248, 230, 0.45), 0 1px 2px rgba(60, 45, 25, 0.2); padding: 0; }
.coin::after { content: ""; position: absolute; width: 12px; height: 12px; border: 1.5px solid rgba(90, 67, 34, 0.55); border-radius: 2px; }
.coin-face { position: relative; z-index: 1; font-size: 15px; background: rgba(255, 250, 238, 0.82); border-radius: 3px; padding: 0 3px; line-height: 1.3; }
.coin.zi { background: radial-gradient(circle at 35% 30%, #efe2c4, #c9a76a 70%, #9d7a42); }
.coin.back { background: radial-gradient(circle at 35% 30%, #f9edcf, #e2c489 70%, #c49c5a); border-color: var(--cinnabar); }
.coin.back .coin-face { color: var(--cinnabar-d); }
.coin.still { cursor: default; }
.coin.spinning { animation: flip 0.45s linear infinite; }
@keyframes flip { 0% { transform: rotateY(0); } 100% { transform: rotateY(360deg); } }
.val { font-size: 15px; color: #4a3c2a; text-align: center; }
.val.mv { color: var(--cinnabar); font-weight: 600; }
.mini-line { display: flex; gap: 6px; align-items: center; justify-content: flex-end; height: 12px; }
.mini-line i { display: block; height: 6px; border-radius: 1px; background: transparent; }
.mini-line.yang i { flex: 1; background: #2f2a24; }
.mini-line.yin i { flex: 1; background: #2f2a24; }
.mini-line.yin i:first-child { margin-right: 8px; }
.mini-line.moving i { background: var(--cinnabar); }
.mini-line em { font-style: normal; color: var(--cinnabar); font-size: 14px; width: 14px; }
.mini-line:not(.yang):not(.yin) i { flex: 1; background: #e3d8c2; }

.manual { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.2fr); gap: 14px; }
.mv-chips { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 6px; }
.chip.mv { min-height: 44px; border: 1px solid var(--line-2); border-radius: var(--r-s); background: var(--card); font-family: var(--serif); }
.chip.mv[aria-pressed="true"] { border-color: var(--cinnabar); color: var(--cinnabar); background: var(--cinnabar-bg); font-weight: 600; }
.opts .seg button { min-height: 40px; padding: 0 8px; }
.topic-note { line-height: 1.6; }
.q-wrap { position: relative; }
.q-wrap .textarea { min-height: 64px; padding-bottom: 22px; }
.counter { position: absolute; right: 10px; bottom: 6px; color: var(--faint); }
.counter.over { color: var(--cinnabar); }
.actions { display: flex; justify-content: flex-end; padding-right: 72px; }
.cast { min-height: 46px; min-width: 160px; font-family: var(--serif); font-size: 16px; letter-spacing: 0.3em; text-indent: 0.3em; }
@media (prefers-reduced-motion: reduce) { .coin.spinning { animation: none; } }
@media (max-width: 860px) {
  .opts { grid-template-columns: minmax(0, 1fr); }
  .methods { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); }
  .methods button { grid-column: span 2; padding: 0 4px; font-size: 14px; min-width: 0; }
  .methods button:nth-child(4) { grid-column: 2 / span 2; }
  .methods button:nth-child(5) { grid-column: 4 / span 2; }
  .hint { display: none; }
  .coin-row { grid-template-columns: 40px auto minmax(44px, 1fr) 62px; gap: 6px; padding: 4px 0; }
  .coins { gap: 6px; }
  .coin { width: 44px; height: 44px; }
  .manual { grid-template-columns: minmax(0, 1fr); }
  .mv-chips { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .actions { padding-right: 0; }
  .cast { width: 100%; }
}
@media (max-width: 380px) {
  .coin { width: 40px; height: 40px; }
}
</style>
