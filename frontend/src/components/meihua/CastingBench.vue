<script setup lang="ts">
import { computed, reactive, shallowRef } from 'vue'
import type { MeihuaDirection, MeihuaMethod, MeihuaRequest, MeihuaTrigramCode, MeihuaTrigramInfo, MeihuaWaiyingColor, MeihuaWaiyingState } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import { BRANCHES, DIRECTIONS, LINE_NAMES, METHODS, WAIYING_COLORS, WAIYING_STATES, nowLocalInput, type TopicOption } from './meihua'

const props = defineProps<{ topics: TopicOption[]; trigrams: MeihuaTrigramInfo[]; busy: boolean }>()
const emit = defineEmits<{ submit: [req: MeihuaRequest] }>()

const method = shallowRef<MeihuaMethod>('TIME')
const topic = shallowRef('GENERAL')
const datetime = shallowRef(nowLocalInput())
const f = reactive({
  num1: '', num2: '', num3: '',
  text: '',
  objectTrigram: '' as MeihuaTrigramCode | '',
  direction: '' as MeihuaDirection | '',
  upperTrigram: 'QIAN' as MeihuaTrigramCode,
  lowerTrigram: 'KUN' as MeihuaTrigramCode,
  movingLine: 1,
  monthBranch: '',
  waiyingState: '' as MeihuaWaiyingState | '',
  waiyingDirection: '' as MeihuaDirection | '',
  waiyingColor: '' as MeihuaWaiyingColor | '',
  question: '',
})
const error = shallowRef('')
const methodInfo = computed(() => METHODS.find((m) => m.id === method.value)!)
const topicInfo = computed(() => props.topics.find((t) => t.code === topic.value))
const qLen = computed(() => [...f.question].length)
const textLen = computed(() => [...f.text.replace(/[\s\p{P}]/gu, '')].length)
const waiyingCount = computed(() => [f.waiyingState, f.waiyingDirection, f.waiyingColor].filter(Boolean).length)

function useNow() { datetime.value = nowLocalInput() }

function intOrNull(v: string, label: string): number | null | string {
  const s = v.trim()
  if (!s) return null
  const n = Number(s)
  if (!Number.isInteger(n) || n <= 0 || n > 999999) return label + '须为正整数'
  return n
}

function build(): MeihuaRequest | string {
  const req: MeihuaRequest = { method: method.value, topic: topic.value }
  if (datetime.value) req.datetime = datetime.value
  if (method.value === 'NUMBER') {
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
  } else if (method.value === 'TEXT') {
    const t = f.text.trim()
    if (!t) return '请输入所占之字'
    const n = [...t].length
    if (n < 1 || n > 20 || t.length > 20) return '字占起卦请输入 1–20 个字（当前 ' + n + ' 字）'
    req.text = t
  } else if (method.value === 'DIRECTION') {
    if (!f.objectTrigram) return '请选择所见物象对应的八卦'
    if (!f.direction) return '请选择方位'
    req.objectTrigram = f.objectTrigram
    req.direction = f.direction
  } else if (method.value === 'MANUAL') {
    req.upperTrigram = f.upperTrigram
    req.lowerTrigram = f.lowerTrigram
    req.movingLine = f.movingLine
    if (f.monthBranch) req.monthBranch = f.monthBranch
  }
  if (f.waiyingState) req.waiyingState = f.waiyingState
  if (f.waiyingDirection) req.waiyingDirection = f.waiyingDirection
  if (f.waiyingColor) req.waiyingColor = f.waiyingColor
  const q = f.question.trim()
  if ([...q].length > 100) return '备忘问题不能超过 100 字'
  if (q) req.question = q
  return req
}

function submit() {
  const r = build()
  if (typeof r === 'string') { error.value = r; return }
  error.value = ''
  emit('submit', r)
}
</script>

<template>
  <section class="card bench" aria-labelledby="mh-bench-title">
    <h2 id="mh-bench-title" class="card-title">起卦工作台<span class="spacer" /><span class="muted small hint">{{ methodInfo.hint }}</span></h2>

    <div class="seg block methods" role="tablist" aria-label="起卦方式">
      <button v-for="m in METHODS" :key="m.id" type="button" role="tab" :aria-selected="method === m.id" @click="method = m.id; error = ''">{{ m.label }}</button>
    </div>

    <form class="fields" @submit.prevent="submit">
      <!-- 时间 -->
      <div v-if="method === 'TIME'" class="grid-2">
        <div class="field">
          <label for="mh-dt">起卦时间（北京时间）</label>
          <div class="row now-row">
            <input id="mh-dt" v-model="datetime" type="datetime-local" class="input" />
            <button type="button" class="btn" @click="useNow"><Icon name="refresh" :size="16" />当前时刻</button>
          </div>
        </div>
        <p class="muted small explain">以农历年支数、月数、日数之和除八得上卦；再加时辰数除八得下卦，除六得动爻。</p>
      </div>

      <!-- 数字 -->
      <div v-else-if="method === 'NUMBER'" class="stack-s">
        <div class="grid-3">
          <div class="field"><label for="mh-n1">第一个数 <em>上卦</em></label><input id="mh-n1" v-model="f.num1" class="input" inputmode="numeric" placeholder="正整数" /></div>
          <div class="field"><label for="mh-n2">第二个数 <em>下卦，可空</em></label><input id="mh-n2" v-model="f.num2" class="input" inputmode="numeric" placeholder="可空" /></div>
          <div class="field"><label for="mh-n3">第三个数 <em>动爻，可空</em></label><input id="mh-n3" v-model="f.num3" class="input" inputmode="numeric" placeholder="可空" /></div>
        </div>
        <div class="field time-inline">
          <label for="mh-dt-n">起卦时间（一数、两数起卦需用时辰数）</label>
          <div class="row now-row">
            <input id="mh-dt-n" v-model="datetime" type="datetime-local" class="input" />
            <button type="button" class="btn" @click="useNow">当前时刻</button>
          </div>
        </div>
      </div>

      <!-- 字占 -->
      <div v-else-if="method === 'TEXT'" class="grid-2">
        <div class="field">
          <label for="mh-text">所占之字 <span class="muted">（{{ textLen }}/20 字）</span></label>
          <input id="mh-text" v-model="f.text" class="input" maxlength="20" placeholder="如：今日动静如何" aria-describedby="mh-text-hint" autocomplete="off" />
          <p id="mh-text-hint" class="muted small">字占起卦限 1–20 字。</p>
        </div>
        <div class="field">
          <label for="mh-dt-t">起卦时间</label>
          <div class="row now-row">
            <input id="mh-dt-t" v-model="datetime" type="datetime-local" class="input" />
            <button type="button" class="btn" @click="useNow">当前时刻</button>
          </div>
        </div>
      </div>

      <!-- 方位物象 -->
      <div v-else-if="method === 'DIRECTION'" class="stack-s">
        <div class="field">
          <span class="label" id="mh-obj-label">所见物象 · 上卦</span>
          <div class="chips" role="radiogroup" aria-labelledby="mh-obj-label">
            <button v-for="t in trigrams" :key="t.code" type="button" class="chip" role="radio" :aria-checked="f.objectTrigram === t.code" @click="f.objectTrigram = t.code as MeihuaTrigramCode">
              <b class="serif">{{ t.name }}</b><small>{{ t.nature?.replace(/（.*）/, '') }} · {{ t.familyRole }}</small>
            </button>
          </div>
        </div>
        <div class="field">
          <span class="label" id="mh-dir-label">后天方位 · 下卦</span>
          <div class="chips" role="radiogroup" aria-labelledby="mh-dir-label">
            <button v-for="d in DIRECTIONS" :key="d.id" type="button" class="chip" role="radio" :aria-checked="f.direction === d.id" @click="f.direction = d.id">
              <b class="serif">{{ d.label }}</b><small>{{ d.trigram }}</small>
            </button>
          </div>
        </div>
        <div class="field time-inline">
          <label for="mh-dt-d">起卦时间（动爻需加时辰数）</label>
          <div class="row now-row">
            <input id="mh-dt-d" v-model="datetime" type="datetime-local" class="input" />
            <button type="button" class="btn" @click="useNow">当前时刻</button>
          </div>
        </div>
      </div>

      <!-- 手动 -->
      <div v-else class="grid-4">
        <div class="field">
          <label for="mh-up">上卦</label>
          <select id="mh-up" v-model="f.upperTrigram" class="select"><option v-for="t in trigrams" :key="t.code" :value="t.code">{{ t.name }}（{{ t.number }}）</option></select>
        </div>
        <div class="field">
          <label for="mh-lo">下卦</label>
          <select id="mh-lo" v-model="f.lowerTrigram" class="select"><option v-for="t in trigrams" :key="t.code" :value="t.code">{{ t.name }}（{{ t.number }}）</option></select>
        </div>
        <div class="field">
          <label for="mh-mv">动爻</label>
          <select id="mh-mv" v-model.number="f.movingLine" class="select"><option v-for="n in 6" :key="n" :value="n">{{ LINE_NAMES[n - 1] }}</option></select>
        </div>
        <div class="field">
          <label for="mh-mb">月建</label>
          <select id="mh-mb" v-model="f.monthBranch" class="select"><option value="">按起卦时间</option><option v-for="b in BRANCHES" :key="b" :value="b">{{ b }}月</option></select>
        </div>
      </div>

      <!-- 专题 -->
      <div class="field">
        <label for="mh-topic">研习专题</label>
        <div class="topic-row">
          <select id="mh-topic" v-model="topic" class="select">
            <option v-for="t in topics" :key="t.code" :value="t.code">{{ t.title }}</option>
          </select>
          <p v-if="topicInfo?.plainText" class="muted small topic-note">{{ topicInfo.plainText }}</p>
        </div>
      </div>

      <!-- 外应 -->
      <details class="waiying">
        <summary>
          <Icon name="chevron" :size="15" class="chev" />
          <span>外应与行坐立状态（可选）</span>
          <span v-if="waiyingCount" class="tag">已填 {{ waiyingCount }} 项</span>
        </summary>
        <div class="waiying-body">
          <div class="field">
            <span class="label">自身动静</span>
            <div class="seg wrap" role="radiogroup" aria-label="自身动静">
              <button type="button" role="radio" :aria-checked="!f.waiyingState" @click="f.waiyingState = ''">不填</button>
              <button v-for="s in WAIYING_STATES" :key="s.id" type="button" role="radio" :aria-checked="f.waiyingState === s.id" @click="f.waiyingState = s.id">{{ s.label }}</button>
            </div>
          </div>
          <div class="grid-2">
            <div class="field">
              <label for="mh-wd">外应方位</label>
              <select id="mh-wd" v-model="f.waiyingDirection" class="select">
                <option value="">不填</option>
                <option v-for="d in DIRECTIONS" :key="d.id" :value="d.id">{{ d.label }}（{{ d.trigram }}）</option>
              </select>
            </div>
            <div class="field">
              <label for="mh-wc">外应颜色</label>
              <select id="mh-wc" v-model="f.waiyingColor" class="select">
                <option value="">不填</option>
                <option v-for="c in WAIYING_COLORS" :key="c.id" :value="c.id">{{ c.label }}</option>
              </select>
            </div>
          </div>
        </div>
      </details>

      <div class="field">
        <label for="mh-q">备忘问题 <span class="muted">（可选）</span></label>
        <div class="q-wrap">
          <textarea id="mh-q" v-model="f.question" class="textarea" maxlength="100" rows="2" placeholder="记下所研习的事项，便于日后对照" />
          <span class="counter small" :class="{ over: qLen > 100 }">{{ qLen }}/100</span>
        </div>
      </div>

      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      <div class="actions">
        <button type="submit" class="btn btn-primary cast" :disabled="busy">{{ busy ? '起卦中…' : '起卦' }}</button>
      </div>
    </form>
  </section>
</template>

<style scoped>
.bench { display: flex; flex-direction: column; gap: 16px; }
.card-title { margin-bottom: 0; }
.hint { font-family: var(--sans); letter-spacing: 0; font-weight: 400; }
.methods button { min-height: 44px; padding: 0 10px; }
.fields { display: flex; flex-direction: column; gap: 16px; }
.stack-s { display: flex; flex-direction: column; gap: 14px; }
.grid-4 { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
label em { font-style: normal; color: var(--faint); font-size: 12px; margin-left: 4px; }
.now-row { flex-wrap: nowrap; }
.now-row .input { flex: 1; min-width: 0; }
.now-row .btn { min-height: 44px; flex: none; }
.explain { align-self: end; padding-bottom: 8px; line-height: 1.7; }
.input, .select { min-height: 44px; font-size: 16px; }
.textarea { font-size: 16px; }
.chips { display: grid; grid-template-columns: repeat(8, minmax(0, 1fr)); gap: 8px; }
.chip { min-height: 52px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 1px; border: 1px solid var(--line-2); border-radius: var(--r-s); background: #fffefb; padding: 4px 2px; transition: border-color 0.2s, background 0.2s; }
.chip b { font-size: 17px; font-weight: 600; }
.chip small { font-size: 11px; color: var(--muted); white-space: nowrap; }
.chip[aria-checked="true"] { border-color: var(--cinnabar); background: var(--cinnabar-bg); color: var(--cinnabar-d); box-shadow: inset 0 0 0 1px var(--cinnabar); }
.topic-row { display: grid; grid-template-columns: minmax(160px, 240px) minmax(0, 1fr); gap: 12px; align-items: center; }
.topic-note { line-height: 1.7; }
.waiying { border: 1px dashed var(--line-2); border-radius: var(--r-s); background: #fbf8f0; }
.waiying summary { cursor: pointer; list-style: none; display: flex; align-items: center; gap: 8px; min-height: 44px; padding: 0 14px; font-family: var(--serif); color: #5b4a35; }
.waiying summary::-webkit-details-marker { display: none; }
.waiying .chev { transition: transform 0.2s; color: var(--gold); }
.waiying[open] .chev { transform: rotate(90deg); }
.waiying-body { display: flex; flex-direction: column; gap: 12px; padding: 4px 14px 14px; }
.seg.wrap { flex-wrap: wrap; align-self: flex-start; }
.seg.wrap button { min-height: 40px; flex: none; }
.seg.wrap button[aria-checked="true"] { background: var(--card); color: var(--cinnabar); box-shadow: 0 1px 3px rgba(60, 45, 25, 0.12); font-weight: 600; }
.q-wrap { position: relative; }
.q-wrap .textarea { min-height: 64px; padding-bottom: 22px; }
.counter { position: absolute; right: 10px; bottom: 6px; color: var(--faint); }
.counter.over { color: var(--cinnabar); }
.actions { display: flex; justify-content: flex-end; padding-right: 72px; }
.cast { min-height: 46px; min-width: 160px; font-family: var(--serif); font-size: 16px; letter-spacing: 0.3em; text-indent: 0.3em; }
@media (max-width: 860px) {
  .grid-4 { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .chips { grid-template-columns: repeat(4, minmax(0, 1fr)); }
  .topic-row { grid-template-columns: minmax(0, 1fr); gap: 6px; }
  .methods { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); }
  .methods button { grid-column: span 2; padding: 0 4px; font-size: 14px; }
  .methods button:nth-child(4) { grid-column: 2 / span 2; }
  .methods button:nth-child(5) { grid-column: 4 / span 2; }
  .hint { display: none; }
  .actions { padding-right: 0; }
  .cast { width: 100%; }
}
</style>
