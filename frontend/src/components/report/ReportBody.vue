<script setup lang="ts">
import { computed } from 'vue'
import type { DecadeTrend, Report } from '@/api'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import { LEVEL_TEXT, POLARITY_TEXT, SCHOOL_TEXT, elClass } from '@/utils/bazi'
import CitationCard from './CitationCard.vue'
import SaveFavoriteButton from '@/components/retention/SaveFavoriteButton.vue'
import TiaoHouBoard from './TiaoHouBoard.vue'
import SanmingTopics from './SanmingTopics.vue'

const props = withDefaults(defineProps<{
  report: Report
  /** 只读（分享页）：大运条不可点击切换 */
  readonly?: boolean
  /** 正在切换大运 */
  decadeBusy?: boolean
  /** 深度报告中嵌入：标题改用分章名，不重复页脚 */
  embeddedTitle?: string
}>(), { readonly: false, decadeBusy: false })

const emit = defineEmits<{ decade: [index: number] }>()

/** 白话解读：缺失、null、空白串均视为无，自然隐藏 */
type Range = Pick<DecadeTrend, 'startAge' | 'endAge' | 'startYear' | 'endYear'>
/** 区间文案：两端都有才显示区间，只有一端时显示“X起 / 至X”，都没有则返回空串（不出现 null / 孤立横杠） */
function rangeOf(a?: number | null, b?: number | null, suffix = ''): string {
  if (a != null && b != null) return `${a}–${b}${suffix}`
  if (a != null) return `${a}${suffix}起`
  if (b != null) return `至${b}${suffix}`
  return ''
}
const yearsOf = (r: Range) => rangeOf(r.startYear, r.endYear)
const agesOf = (r: Range) => rangeOf(r.startAge, r.endAge, '岁')
/** 主显：有公历年份则显示年份区间，否则（如脱敏分享）只显示岁数区间 */
const decadeMain = (r: Range) => yearsOf(r) || agesOf(r)
/** 辅显：主显为年份时附带岁数区间 */
const decadeSub = (r: Range) => (yearsOf(r) ? agesOf(r) : '')

const extras = useSiteExtrasStore()
const decade = computed(() => props.report.decadeInfo ?? null)
const isSanmingSection = (key: string) => key === 'sanming_topics' || key === 'sanmingTopics'
const visibleSections = computed(() => (props.report.tiaoHou ? props.report.sections.filter((s) => s.conclusions.length) : props.report.sections).filter((s) => !isSanmingSection(s.key)))
const decadeTrend = computed(() => decade.value?.trend ?? [])
const CN_STEP = ['', '一', '二', '三', '四', '五', '六', '七', '八', '九', '十']
const stepText = (i: number) => `第${CN_STEP[i] ?? i}步`

function pickDecade(item: DecadeTrend) {
  if (props.readonly || props.decadeBusy || !decade.value || item.index === decade.value.index) return
  emit('decade', item.index)
}

const plainOf = (c: Report['sections'][number]['conclusions'][number]) => c.plainText?.trim() || ''
const classicalOf = (c: Report['sections'][number]['conclusions'][number]) => c.classicalText?.trim() || ''
/** 规范 3.3 若把白话放在 text、古文放在 classicalText，则主文展示古文，白话落到解读区 */
function mainText(c: Report['sections'][number]['conclusions'][number]) {
  const classical = classicalOf(c)
  if (classical && classical !== c.text.trim()) return classical
  return c.text
}
function vernacularOf(c: Report['sections'][number]['conclusions'][number]) {
  const plain = plainOf(c)
  if (plain) return plain
  const classical = classicalOf(c)
  if (classical && classical !== c.text.trim()) return c.text.trim()
  return ''
}
</script>

<template>
  <article class="report">
    <section class="card summary">
      <div class="row">
        <h2>{{ embeddedTitle || report.topicName }}</h2>
        <span v-if="report.summary.level" class="tag" :class="'lv-' + report.summary.level">{{ LEVEL_TEXT[report.summary.level] }}</span>
        <span v-if="report.topic === 'CHILDREN'" class="seal gold">{{ SCHOOL_TEXT[report.childrenSchool] }}</span>
        <span v-if="report.topic === 'TIAO_HOU' || report.tiaoHou" class="seal jade">穷通调候 · 独立体系</span>
      </div>
      <div v-if="report.yearInfo" class="yinfo">
        <span><b class="serif">{{ report.yearInfo.year }}</b> 年</span>
        <span class="serif big"><b :class="elClass(report.yearInfo.ganZhi[0])">{{ report.yearInfo.ganZhi[0] }}</b><b :class="elClass(report.yearInfo.ganZhi[1])">{{ report.yearInfo.ganZhi[1] }}</b></span>
        <span v-if="report.yearInfo.decade" class="muted">所在大运 <b class="serif">{{ report.yearInfo.decade.ganZhi }}</b>
          <template v-if="report.yearInfo.decade.startYear != null && report.yearInfo.decade.endYear != null">（{{ report.yearInfo.decade.startYear }}–{{ report.yearInfo.decade.endYear }}）</template></span>
      </div>
      <div v-if="decade" class="yinfo dinfo">
        <span class="muted">{{ stepText(decade.index) }}大运</span>
        <span class="serif big"><b :class="elClass(decade.ganZhi[0])">{{ decade.ganZhi[0] }}</b><b :class="elClass(decade.ganZhi[1])">{{ decade.ganZhi[1] }}</b></span>
        <span v-if="decadeMain(decade)" class="serif">{{ decadeMain(decade) }}</span>
        <span v-if="decadeSub(decade)" class="muted">{{ decadeSub(decade) }}</span>
      </div>
      <p class="sum">{{ report.summary.text }}</p>
      <p v-for="n in report.notices" :key="n" class="notice">{{ n }}</p>
    </section>

    <TiaoHouBoard v-if="report.tiaoHou" :info="report.tiaoHou" />

    <section v-if="decade && decadeTrend.length" class="card dstrip" aria-label="十年大运切换">
      <div class="row dhead">
        <h3 class="serif">十年大运</h3>
        <span class="muted small">{{ readonly ? '各步大运走势' : '点击任一步大运，查看该步推算' }}</span>
      </div>
      <div class="dlist" :class="{ busy: decadeBusy }" role="list">
        <component
          :is="readonly ? 'div' : 'button'"
          v-for="item in decadeTrend"
          :key="item.index"
          :type="readonly ? undefined : 'button'"
          role="listitem"
          class="ditem"
          :class="{ on: item.index === decade.index }"
          :aria-pressed="readonly ? undefined : item.index === decade.index"
          :aria-current="item.index === decade.index ? 'true' : undefined"
          :disabled="readonly ? undefined : decadeBusy"
          @click="pickDecade(item)"
        >
          <span class="dstep">{{ stepText(item.index) }}</span>
          <span class="serif gz"><b :class="elClass(item.ganZhi[0])">{{ item.ganZhi[0] }}</b><b :class="elClass(item.ganZhi[1])">{{ item.ganZhi[1] }}</b></span>
          <span v-if="decadeMain(item)" class="dmain">{{ decadeMain(item) }}</span>
          <span v-if="decadeSub(item)" class="dsub">{{ decadeSub(item) }}</span>
          <span v-if="item.level" class="tag" :class="'lv-' + item.level">{{ LEVEL_TEXT[item.level] }}</span>
        </component>
      </div>
    </section>

    <section v-for="s in visibleSections" :key="s.key" class="sec">
      <h3 class="sec-title"><span>{{ s.title }}</span></h3>
      <div v-for="c in s.conclusions" :key="c.ruleId" class="card concl" :class="'p-' + c.polarity">
        <div class="row ch">
          <span class="pol serif" :title="POLARITY_TEXT[c.polarity]">{{ POLARITY_TEXT[c.polarity] }}</span>
          <h4>{{ c.title }}</h4>
          <span v-if="c.level" class="tag" :class="'lv-' + c.level">{{ LEVEL_TEXT[c.level] }}</span>
          <span v-if="c.school !== 'ANY'" class="seal gold">{{ SCHOOL_TEXT[c.school] }}</span>
          <span class="spacer" />
          <span v-for="t in c.tags" :key="t" class="tag">{{ t }}</span>
          <SaveFavoriteButton v-if="!readonly" kind="CONCLUSION" :title="c.title" :content="mainText(c)" :module="report.topic === 'TIAO_HOU' ? 'QIONGTONG' : 'BAZI'" :ref-key="c.ruleId" />
        </div>
        <p class="text">{{ mainText(c) }}</p>
        <div v-if="vernacularOf(c)" class="plain">
          <span class="plain-label">白话解读</span>
          <p class="plain-text">{{ vernacularOf(c) }}</p>
        </div>
        <details open class="cites">
          <summary>典籍依据 · {{ c.citations.length }} 条</summary>
          <div class="list"><CitationCard v-for="(ci, i) in c.citations" :key="i" :citation="ci" /></div>
        </details>
      </div>
    </section>

    <SanmingTopics v-if="extras.isOn('SANMING')" :report="report" />

    <CloudDivider v-if="!embeddedTitle" />
    <p v-if="!embeddedTitle" class="muted small disclaim">{{ report.topic === 'TIAO_HOU' || report.tiaoHou ? '依据《穷通宝鉴》调候取用法生成，独立于子平格局与扶抑' : '依据《子平真诠》（某知名大师评注）、《原注滴天髓》《滴天髓阐微》《渊海子平》四部典籍规则生成' }} · 规则库 v{{ report.ruleSetVersion }} · 仅供参考</p>
  </article>
</template>

<style scoped>
.report { display: flex; flex-direction: column; gap: 18px; }
.summary { display: flex; flex-direction: column; gap: 12px; border-top: 3px solid var(--cinnabar); }
.summary h2 { font-size: 22px; }
.sum { font-family: var(--serif); font-size: 16px; line-height: 1.9; }
.yinfo { display: flex; align-items: baseline; flex-wrap: wrap; gap: 6px 16px; }
.big { font-size: 24px; }
.dstrip { display: flex; flex-direction: column; gap: 12px; }
.dhead { gap: 10px; align-items: baseline; }
.dhead h3 { font-size: 17px; color: #5b4a35; }
.dlist { display: grid; grid-template-columns: repeat(auto-fill, minmax(96px, 1fr)); gap: 8px; transition: opacity 0.2s; }
.dlist.busy { opacity: 0.6; }
.ditem { display: flex; flex-direction: column; align-items: center; gap: 3px; min-width: 0; min-height: 44px; padding: 8px 4px 9px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; color: inherit; font: inherit; text-align: center; transition: border-color 0.2s, box-shadow 0.2s, background 0.2s; }
button.ditem { cursor: pointer; }
button.ditem:hover:not(:disabled) { border-color: var(--gold); }
button.ditem:focus-visible { outline: 2px solid var(--cinnabar); outline-offset: 2px; }
.ditem.on { border-color: var(--cinnabar); background: #fbf1ea; box-shadow: 0 0 0 2px rgba(166, 52, 41, 0.18); }
.ditem.on .dstep { color: var(--cinnabar); font-weight: 600; }
.dstep { font-size: 12px; color: var(--muted); }
.gz { font-size: 20px; line-height: 1.25; letter-spacing: 0.05em; }
.dmain { font-size: 12px; color: #4a433a; white-space: nowrap; }
.dsub { font-size: 11px; color: var(--faint, var(--muted)); white-space: nowrap; }
.sec { display: flex; flex-direction: column; gap: 12px; }
.sec-title { display: flex; align-items: center; gap: 12px; font-size: 17px; color: #5b4a35; }
.sec-title::after { content: ""; flex: 1; height: 1px; background: var(--line); }
.concl { border-left: 3px solid var(--line-2); }
.p-POSITIVE { border-left-color: var(--jade); --pc: var(--jade); }
.p-NEUTRAL { border-left-color: var(--gold); --pc: #8f6a33; }
.p-NEGATIVE { border-left-color: var(--cinnabar); --pc: var(--cinnabar); }
.p-CAUTION { border-left-color: #c0712c; --pc: #b0642a; }
.ch { gap: 8px; }
.pol { width: 26px; height: 26px; display: grid; place-items: center; border-radius: 4px; background: var(--pc, var(--muted)); color: #fff8ec; font-size: 14px; }
h4 { font-size: 17px; }
.text { margin: 10px 0 12px; line-height: 1.85; }
.plain { margin: -2px 0 12px; padding: 10px 14px 11px; background: linear-gradient(90deg, #f7f1e3, #f3f6f1); border: 1px solid #e8dfcc; border-left: 3px solid var(--jade); border-radius: 0 var(--r-s, 6px) var(--r-s, 6px) 0; }
.plain-label { display: inline-block; font-family: var(--serif); font-size: 12px; line-height: 1.6; letter-spacing: 0.12em; color: var(--jade); background: var(--jade-bg); border: 1px solid #c9dcd5; border-radius: 3px; padding: 0 7px; margin-bottom: 5px; }
.plain-text { margin: 0; font-family: var(--sans); font-size: 15px; line-height: 1.85; color: #3b3630; overflow-wrap: anywhere; word-break: break-word; }
.cites summary { cursor: pointer; font-size: 13px; color: var(--muted); padding: 4px 0; user-select: none; }
.list { display: flex; flex-direction: column; gap: 10px; margin-top: 8px; }
.disclaim { text-align: center; }
@media (max-width: 860px) { .dlist { grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 6px; } .ditem { padding: 7px 2px 8px; } .gz { font-size: 18px; } .dmain { font-size: 11px; } .plain { padding: 9px 12px 10px; } .plain-text { font-size: 14.5px; } .cites summary { min-height: 44px; display: flex; align-items: center; } .ch .spacer { display: none; } }
</style>
