<script setup lang="ts">
import { computed, nextTick, useTemplateRef, watch } from 'vue'
import type { LiuyaoHexagram, LiuyaoResult, LiuyaoShenRole, LiuyaoYao } from '@/api'
import { contextTags, isYang, lineName, sideText } from './liuyao'
import { useReadingFocus } from './readingFocus'
import { useMedia } from '@/composables/useMedia'

const props = defineProps<{ result: LiuyaoResult }>()
const reading = useReadingFocus()
const focus = computed(() => reading?.focus.value ?? null)
const isHit = (side: 'MAIN' | 'CHANGED', pos: number) => focus.value?.side === side && focus.value.positions.includes(pos)
const stacked = useMedia('(max-width: 980px)')
const barEl = useTemplateRef<HTMLElement>('barEl')
const changedSlot = useTemplateRef<HTMLElement>('changedSlot')
/** 上下堆叠时，变卦侧的标注条紧贴变卦表 */
const barNearChanged = computed(() => stacked.value && focus.value?.side === 'CHANGED' && !!changedSlot.value)
watch(focus, async (f) => {
  if (!f) return
  await nextTick()
  const calm = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  barEl.value?.scrollIntoView({ behavior: calm ? 'auto' : 'smooth', block: 'start' })
})
const askTags = computed(() => contextTags(props.result.context))

const ben = computed(() => props.result.benGua)
const bian = computed(() => props.result.bianGua)
const gz = computed(() => props.result.ganzhi)
const topDown = (g: LiuyaoHexagram | null) => [...(g?.yaos ?? [])].sort((a, b) => b.position - a.position)
const benRows = computed(() => topDown(ben.value))
const bianRows = computed(() => topDown(bian.value))

const yongshen = computed(() => props.result.yongshen)
const guaShen = computed(() => props.result.guaShen)

function positionsOf(role: LiuyaoShenRole | null): Set<number> {
  return new Set(role?.positions ?? [])
}
const yuanPos = computed(() => positionsOf(yongshen.value.yuanshen))
const jiPos = computed(() => positionsOf(yongshen.value.jishen))
const chouPos = computed(() => positionsOf(yongshen.value.choushen))

function isYongLine(y: LiuyaoYao): boolean {
  const ys = yongshen.value
  if (ys.isFushen) return false
  return y.position === ys.position
}
function isYongFu(y: LiuyaoYao): boolean {
  const ys = yongshen.value
  return ys.isFushen && y.position === ys.position
}
function roleOf(y: LiuyaoYao): string {
  if (isYongLine(y) || isYongFu(y)) return '用神'
  if (yuanPos.value.has(y.position)) return '原神'
  if (jiPos.value.has(y.position)) return '忌神'
  if (chouPos.value.has(y.position)) return '仇神'
  return ''
}
function roleClass(y: LiuyaoYao) {
  const r = roleOf(y)
  return { yong: r === '用神', yuan: r === '原神', ji: r === '忌神', chou: r === '仇神' }
}
function movingMark(y: LiuyaoYao): string {
  if (!y.isMoving) return ''
  return isYang(y) ? '○' : '×'
}
function fuText(y: LiuyaoYao): string {
  const f = y.fushen
  if (!f) return ''
  return [f.liuqin, f.najiaStem + f.branch + f.element].filter(Boolean).join(' ')
}
function najiaText(y: { najiaStem: string; branch: string; element: string }) {
  return y.najiaStem + y.branch + y.element
}
function changedText(y: LiuyaoYao): string {
  const c = y.changeTo
  if (!c) return ''
  const rel = c.relations.length ? ' · ' + c.relations.join('、') : ''
  return c.liuqin + ' ' + najiaText(c) + rel
}
function tags(y: LiuyaoYao): { t: string; k: string }[] {
  const out: { t: string; k: string }[] = []
  if (y.isKong) out.push({ t: '空', k: 'kong' })
  if (y.isYuePo) out.push({ t: '月破', k: 'po' })
  if (y.isRiPo) out.push({ t: '日破', k: 'po' })
  if (y.isAnDong) out.push({ t: '暗动', k: 'andong' })
  if (y.changsheng) out.push({ t: y.changsheng, k: 'cs' })
  return out
}
function guaTags(g: LiuyaoHexagram | null): string[] {
  if (!g) return []
  const out: string[] = []
  if (g.palace) out.push(g.palace + '宫' + (g.palaceElement ? '属' + g.palaceElement : ''))
  if (g.palaceRole) out.push(g.palaceRole)
  if (g.isLiuChong) out.push('六冲')
  if (g.isLiuHe) out.push('六合')
  if (g.isYouhun) out.push('游魂')
  if (g.isGuihun) out.push('归魂')
  return [...new Set(out)]
}
function shenText(role: LiuyaoShenRole | null): string {
  if (!role) return ''
  const where = role.positions.length ? role.positions.map(lineName).join('、') : ''
  const hide = role.hidden ? '伏' : ''
  return [role.liuqin, where ? hide + where : '', role.wangshuai].filter(Boolean).join(' · ')
}
const castTimeText = computed(() => props.result.castTime.replace('T', ' ').slice(0, 16))
const movingText = computed(() => {
  const mv = ben.value.yaos.filter((y) => y.isMoving).map((y) => lineName(y.position))
  return mv.length ? mv.join('、') : '静卦'
})
const xunKongText = computed(() => gz.value.xunKongText || gz.value.xunKong.join(''))
const yongWhere = computed(() => {
  const ys = yongshen.value
  return ys.isFushen ? '伏于' + lineName(ys.position) + '之下' : '居' + lineName(ys.position)
})
</script>

<template>
  <section class="card board" aria-labelledby="ly-board-title">
    <h2 id="ly-board-title" class="card-title">六爻纳甲排盘<span class="spacer" /><span class="seal">六爻</span></h2>

    <dl class="meta">
      <div><dt>起卦时间</dt><dd>{{ castTimeText || '—' }}</dd></div>
      <div><dt>四柱干支</dt><dd class="serif pillars"><span>{{ gz.year || '—' }}</span><span>{{ gz.month || '—' }}</span><span>{{ gz.day || '—' }}</span><span>{{ gz.hour || '—' }}</span></dd></div>
      <div><dt>月建</dt><dd class="serif">{{ gz.yueJian }}</dd></div>
      <div><dt>日辰</dt><dd class="serif">{{ gz.riChen }}</dd></div>
      <div><dt>旬空</dt><dd class="serif">{{ xunKongText }}</dd></div>
      <div><dt>动爻</dt><dd>{{ movingText }}</dd></div>
    </dl>

    <ul v-if="askTags.length" class="ctx-tags" aria-label="问事情境">
      <li v-for="t in askTags" :key="t.label" class="ctx-tag"><span>{{ t.label }}：</span>{{ t.value }}</li>
    </ul>

    <Teleport :to="changedSlot" :disabled="!barNearChanged">
    <div v-if="focus" ref="barEl" class="focus-bar" role="status">
      <p>已标注{{ sideText(focus.side) }}{{ focus.positions.map(lineName).join('、') }} · {{ focus.title }}</p>
      <button type="button" class="btn" @click="reading?.clear(true)">返回条文</button>
      <button type="button" class="btn btn-ghost" @click="reading?.clear()">取消</button>
    </div>
    </Teleport>

    <div class="gua-heads" :class="{ single: !bian }">
      <div class="gua-head">
        <span class="gh-label">本卦</span>
        <b class="serif gh-name">{{ ben.fullName }}</b><span class="muted small">{{ ben.id }} · {{ ben.key }}</span>
        <span class="gh-tags"><span v-for="t in guaTags(ben)" :key="t" class="tag">{{ t }}</span></span>
      </div>
      <div v-if="bian" class="gua-head bian">
        <span class="gh-label">变卦</span>
        <b class="serif gh-name">{{ bian.fullName }}</b><span class="muted small">{{ bian.id }} · {{ bian.key }}</span>
        <span class="gh-tags"><span v-for="t in guaTags(bian)" :key="t" class="tag">{{ t }}</span></span>
      </div>
    </div>

    <div class="tables" :class="{ single: !bian }">
      <!-- 本卦 -->
      <div class="tbl-wrap">
        <table class="najia ben" aria-label="本卦排盘">
          <thead>
            <tr><th scope="col">六神</th><th scope="col">伏神</th><th scope="col">六亲 · 纳甲</th><th scope="col">爻画</th><th scope="col">世应</th><th scope="col">变爻</th></tr>
          </thead>
          <tbody>
            <tr v-for="y in benRows" :key="y.position" :class="[roleClass(y), { moving: y.isMoving, hit: isHit('MAIN', y.position) }]" :data-pos="y.position">
              <th scope="row" class="liushen serif">{{ y.liushen || '—' }}<small>{{ lineName(y.position) }}</small></th>
              <td class="fushen"><span v-if="fuText(y)">{{ fuText(y) }}</span><span v-else class="none">—</span></td>
              <td class="qin">
                <span class="qin-main serif"><b>{{ y.liuqin }}</b> {{ najiaText(y) }}</span>
                <span class="qin-tags">
                  <span v-if="isHit('MAIN', y.position)" class="st s-hit">条文所涉</span>
                  <span v-if="roleOf(y)" class="role" :class="roleOf(y) === '用神' ? 'r-yong' : ''">{{ roleOf(y) }}</span>
                  <span v-for="t in tags(y)" :key="t.t" class="st" :class="'s-' + t.k">{{ t.t }}</span>
                </span>
              </td>
              <td class="hua">
                <span class="yao-line" :class="{ yang: isYang(y), moving: y.isMoving }" :aria-label="lineName(y.position) + (isYang(y) ? '阳爻' : '阴爻') + (y.isMoving ? '，动爻' : '')"><i /><i /></span>
                <em v-if="movingMark(y)" class="mv-mark">{{ movingMark(y) }}</em>
              </td>
              <td class="sy">
                <span v-if="y.isShi" class="badge shi">世</span>
                <span v-if="y.isYing" class="badge ying">应</span>
              </td>
              <td class="chg"><span v-if="changedText(y)" class="serif">{{ changedText(y) }}</span><span v-else class="none">·</span></td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 变卦 -->
      <div v-if="bian" ref="changedSlot" class="changed-slot" />
      <div v-if="bian" class="tbl-wrap">
        <table class="najia bian" aria-label="变卦排盘">
          <thead>
            <tr><th scope="col">爻位</th><th scope="col">六亲 · 纳甲</th><th scope="col">爻画</th><th scope="col">世应</th></tr>
          </thead>
          <tbody>
            <tr v-for="y in bianRows" :key="y.position" :class="{ moving: y.changedFrom, hit: isHit('CHANGED', y.position) }" :data-pos="y.position">
              <th scope="row" class="liushen serif">{{ lineName(y.position) }}</th>
              <td class="qin">
                <span class="qin-main serif"><b>{{ y.liuqin }}</b> {{ najiaText(y) }}</span>
                <span class="qin-tags">
                  <span v-if="isHit('CHANGED', y.position)" class="st s-hit">条文所涉</span>
                  <span v-if="y.isKong" class="st s-kong">空</span>
                  <span v-if="y.isYuePo" class="st s-po">月破</span>
                </span>
              </td>
              <td class="hua"><span class="yao-line" :class="{ yang: isYang(y), changed: y.changedFrom }"><i /><i /></span></td>
              <td class="sy">
                <span v-if="y.isShi" class="badge shi">世</span>
                <span v-if="y.isYing" class="badge ying">应</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
    <p v-if="!bian" class="muted small static-note">本卦为静卦，无动爻，故无变卦。</p>

    <div class="summary">
      <div class="sum-item">
        <span class="sum-label">用神</span>
        <b class="serif">{{ yongshen.target }}</b>
        <span class="muted small">{{ yongshen.liuqin }}{{ yongshen.branch }}{{ yongshen.element }} · {{ yongWhere }}</span>
        <span v-if="yongshen.overridden" class="tag">已指定</span>
      </div>
      <div class="sum-item soft">
        <span v-if="yongshen.yuanshen"><span class="sum-label">原神</span>{{ shenText(yongshen.yuanshen) }}</span>
        <span v-if="yongshen.jishen"><span class="sum-label">忌神</span>{{ shenText(yongshen.jishen) }}</span>
        <span v-if="yongshen.choushen"><span class="sum-label">仇神</span>{{ shenText(yongshen.choushen) }}</span>
      </div>
      <div class="sum-item">
        <span class="sum-label">{{ guaShen.name }}</span>
        <b class="serif">{{ guaShen.branch }}{{ guaShen.element }}</b>
        <span class="muted small">{{ guaShen.status }}<template v-if="guaShen.positions.length">（{{ guaShen.positions.map(lineName).join('、') }}）</template></span>
      </div>
    </div>
    <p v-if="yongshen.summary" class="muted small ys-note">{{ yongshen.summary }}</p>
    <p v-if="yongshen.basis" class="muted small ys-note">{{ yongshen.basis }}</p>

    <ul class="legend" aria-label="图例">
      <li><i class="lg yong" />用神</li>
      <li><i class="lg yuan" />原神</li>
      <li><i class="lg ji" />忌神</li>
      <li><em class="mv-mark">○</em>老阳动</li>
      <li><em class="mv-mark">×</em>老阴动</li>
    </ul>
  </section>
</template>

<style scoped>
.board { display: flex; flex-direction: column; gap: 14px; }
.meta { margin: 0; display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 8px; }
.meta div { padding: 8px 10px; background: #fbf8f0; border: 1px solid var(--line); border-radius: var(--r-s); min-width: 0; }
.meta dt { font-size: 12px; color: #8a7352; }
.meta dd { margin: 2px 0 0; font-size: 15px; color: #3a2e22; overflow-wrap: anywhere; }
.pillars { display: flex; gap: 6px; flex-wrap: wrap; letter-spacing: 0.04em; }

.gua-heads { display: grid; grid-template-columns: minmax(0, 1.45fr) minmax(0, 1fr); gap: 14px; }
.gua-heads.single { grid-template-columns: minmax(0, 1fr); }
.gua-head { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; padding: 8px 12px; border-left: 3px solid var(--cinnabar); background: linear-gradient(90deg, #f8f1e2, transparent); }
.gua-head.bian { border-left-color: var(--jade); }
.gh-label { font-size: 12px; color: #8a7352; letter-spacing: 0.1em; }
.gh-name { font-size: 22px; letter-spacing: 0.08em; color: var(--ink-2); }
.gh-tags { display: flex; gap: 6px; flex-wrap: wrap; }

.tables { display: grid; grid-template-columns: minmax(0, 1.45fr) minmax(0, 1fr); gap: 14px; align-items: start; }
.tables.single { grid-template-columns: minmax(0, 1fr); }
.tbl-wrap { overflow-x: auto; border: 1px solid var(--line); border-radius: var(--r-s); background: var(--card); -webkit-overflow-scrolling: touch; }
table.najia { width: 100%; border-collapse: separate; border-spacing: 0; font-size: 14px; }
.najia th, .najia td { padding: 8px 6px; text-align: center; border-bottom: 1px solid #ece3d1; vertical-align: middle; white-space: nowrap; }
.najia thead th { font-size: 12px; font-weight: 500; color: #8a7352; background: #f6efe0; letter-spacing: 0.06em; }
.najia tbody tr:last-child th, .najia tbody tr:last-child td { border-bottom: 0; }
.najia tbody th.liushen { position: sticky; left: 0; z-index: 1; background: var(--card); font-weight: 500; color: #4a3c2a; min-width: 48px; border-right: 1px solid #ece3d1; }
.liushen small { display: block; font-size: 10px; color: #a08a68; font-family: var(--sans); }
.fushen { color: #7a6446; font-size: 13px; }
.none { color: #c9bba2; }
.qin { text-align: left !important; min-width: 120px; }
.qin-main { display: block; font-size: 15px; color: #3a2e22; }
.qin-main b { font-weight: 600; margin-right: 4px; }
.qin-tags { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 3px; }
.qin-tags:empty { display: none; }
.st, .role { display: inline-flex; align-items: center; height: 18px; padding: 0 5px; border-radius: 3px; font-size: 11px; line-height: 1; border: 1px solid transparent; }
.s-kong { color: #5d6b86; background: #eef1f6; border-color: #d5dbe7; }
.s-po { color: var(--cinnabar-d); background: var(--cinnabar-bg); border-color: #ecc9c2; }
.s-andong { color: #8f6a33; background: var(--gold-bg); border-color: #e6d3ad; }
.s-cs { color: var(--jade); background: var(--jade-bg); border-color: #c9dcd5; }
.role { color: #7a6446; background: #f3ecdd; }
.role.r-yong { color: #6b4a10; background: #f6e3b0; border-color: #d9b45e; font-weight: 600; }

.hua { min-width: 84px; }
.yao-line { display: inline-flex; gap: 6px; width: 58px; height: 9px; vertical-align: middle; }
.yao-line i { flex: 1; background: #2f2a24; border-radius: 1px; }
.yao-line.yang i + i { display: none; }
.yao-line.yang i { flex: 1; }
.yao-line.moving i, .yao-line.changed i { background: var(--cinnabar); }
.mv-mark { font-style: normal; color: var(--cinnabar); font-size: 15px; margin-left: 4px; vertical-align: middle; font-weight: 600; }
.badge { display: inline-flex; width: 22px; height: 22px; align-items: center; justify-content: center; border-radius: 4px; font-family: var(--serif); font-size: 13px; }
.badge.shi { background: var(--ink-2); color: var(--gold-l); }
.badge.ying { border: 1px solid var(--gold); color: #8f6a33; }
.chg { font-size: 13px; color: #4f5f59; }

tbody tr.yong > * { background: #fbf1d6; }
tbody tr.yong > th.liushen { background: #fbf1d6; box-shadow: inset 3px 0 0 #c9a24a; }
tbody tr.yuan .qin-main, tbody tr.ji .qin-main, tbody tr.chou .qin-main { opacity: 0.78; }
tbody tr.ji .qin-main b::after, tbody tr.yuan .qin-main b::after { font-size: 10px; margin-left: 3px; font-family: var(--sans); color: #8a7352; }
tbody tr.yuan .qin-main b::after { content: "原神"; }
tbody tr.ji .qin-main b::after { content: "忌神"; }

.ctx-tags { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 6px 8px; }
.ctx-tag { max-width: 100%; padding: 2px 10px; border: 1px solid #e0c99c; border-radius: 4px; background: var(--gold-bg); color: #6b4a10; font-size: 13px; overflow-wrap: anywhere; }
.ctx-tag span { color: #8a7352; }
.focus-bar { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 8px; padding: 8px 12px; border: 1px solid #a9c7bd; border-radius: var(--r-s); background: var(--jade-bg); color: var(--jade); font-size: 14px; scroll-margin-top: 90px; }
.focus-bar p { flex: 1 1 220px; min-width: 0; overflow-wrap: anywhere; }
.focus-bar .btn { min-height: 36px; font-size: 13px; }
.changed-slot:empty { display: none; }
.s-hit { color: #f7f3e8; background: var(--jade); }
tbody tr.hit > *, tbody tr.hit > th.liushen { background: #d7e8e1; box-shadow: inset 0 2px 0 var(--jade), inset 0 -2px 0 var(--jade); }
tbody tr.hit > th.liushen { box-shadow: inset 4px 0 0 var(--jade), inset 0 2px 0 var(--jade), inset 0 -2px 0 var(--jade); }
tbody tr.hit > :last-child { box-shadow: inset -3px 0 0 var(--jade), inset 0 2px 0 var(--jade), inset 0 -2px 0 var(--jade); }

.static-note { text-align: center; }
.summary { display: flex; flex-wrap: wrap; gap: 10px; }
.sum-item { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; padding: 8px 12px; border: 1px solid #e6d3ad; border-radius: var(--r-s); background: #fdf8ec; }
.sum-item.soft { border-color: var(--line); background: #fbf8f0; color: #6b5a44; gap: 14px; }
.sum-label { font-size: 12px; color: #8a7352; margin-right: 4px; }
.ys-note { margin-top: -6px; }
.legend { list-style: none; margin: 0; padding: 0; display: flex; gap: 14px; flex-wrap: wrap; font-size: 12px; color: var(--muted); }
.legend li { display: inline-flex; align-items: center; gap: 5px; }
.lg { width: 14px; height: 10px; border-radius: 2px; display: inline-block; }
.lg.yong { background: #f6e3b0; border: 1px solid #d9b45e; }
.lg.yuan { background: #f3ecdd; border: 1px solid #dccdb0; }
.lg.ji { background: #f3ecdd; border: 1px dashed #b9a584; }

@media (max-width: 980px) {
  .tables, .gua-heads { grid-template-columns: minmax(0, 1fr); }
  .meta { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 520px) {
  .meta { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .najia th, .najia td { padding: 7px 5px; }
  .gh-name { font-size: 19px; }
}
</style>
