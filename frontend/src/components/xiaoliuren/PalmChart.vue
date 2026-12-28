<script setup lang="ts">
import { computed } from 'vue'
import type { XlrPalace, XlrResult } from '@/api'
import { EL_CLASS } from './xlr'

const props = defineProps<{ palaces: XlrPalace[]; result: XlrResult }>()
const emit = defineEmits<{ select: [index: number] }>()

const X = [118, 196, 274]
const Y = [78, 232]
const at = (i: number) => {
  const p = props.palaces[i]
  return { x: X[p.palmCol], y: Y[p.palmRow] + (p.palmRow === 0 && p.palmCol === 1 ? -14 : 0) }
}

const nodes = computed(() => props.palaces.map((p) => {
  const steps = props.result.steps.filter((s) => s.palaceIndex === p.index)
  const last = props.result.steps[props.result.steps.length - 1]
  return {
    p, ...at(p.index), steps,
    final: last?.palaceIndex === p.index,
    yong: props.result.yongShenPalace === p.index && props.result.cells.length > 0,
  }
}))

const ring = computed(() => props.palaces.map((p) => at(p.index)).map((q, i) => (i ? 'L' : 'M') + q.x + ' ' + q.y).join(' ') + 'Z')

const links = computed(() => props.result.steps.slice(1).map((s, i) => {
  const a = at(props.result.steps[i].palaceIndex), b = at(s.palaceIndex)
  if (a.x === b.x && a.y === b.y) return { key: s.order, d: `M${a.x - 10} ${a.y - 30} c -18 -26 38 -26 20 0` }
  const dx = b.x - a.x, dy = b.y - a.y, len = Math.hypot(dx, dy)
  const ux = dx / len, uy = dy / len
  const sx = a.x + ux * 31, sy = a.y + uy * 31, ex = b.x - ux * 34, ey = b.y - uy * 34
  const bend = 16 + (i % 3) * 10
  const mx = (sx + ex) / 2 - uy * bend, my = (sy + ey) / 2 + ux * bend
  return { key: s.order, d: `M${sx} ${sy} Q${mx} ${my} ${ex} ${ey}` }
}))

const path = computed(() => props.result.steps.map((s) => ({ ...s, info: props.palaces[s.palaceIndex] })))
</script>

<template>
  <section class="card palmcard">
    <h2 class="card-title">起课流转 · 掌上六宫<span class="spacer" /><span class="tag">{{ result.reverse ? '逆行' : '顺行' }}</span></h2>
    <div class="wrap">
      <svg class="hand" viewBox="0 0 380 430" role="img" aria-label="左手掌上六宫定位图">
        <defs>
          <marker id="xlr-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
            <path d="M0 0L10 5L0 10z" fill="#a63429" />
          </marker>
        </defs>
        <g class="outline">
          <rect x="84" y="40" width="68" height="250" rx="34" />
          <rect x="162" y="24" width="68" height="266" rx="34" />
          <rect x="240" y="40" width="68" height="250" rx="34" />
          <rect x="312" y="120" width="50" height="170" rx="25" />
          <path d="M84 250 C 60 230 40 205 24 200 C 6 196 4 220 16 240 C 40 280 70 330 100 370 C 120 400 140 418 160 424 L 300 424 C 330 400 360 350 362 280 L 362 260 Z" />
        </g>
        <path :d="ring" class="ring" />
        <g v-for="n in nodes" :key="n.p.index" class="node" :class="{ on: n.steps.length, final: n.final, yong: n.yong }"
          :transform="`translate(${n.x} ${n.y})`" tabindex="0" role="button" :aria-label="n.p.name + '宫，' + n.p.palm"
          @click="emit('select', n.p.index)" @keydown.enter="emit('select', n.p.index)">
          <circle v-if="n.yong" r="35" class="halo" />
          <circle r="29" class="disc" />
          <text y="2" class="nm">{{ n.p.name }}</text>
          <text y="17" class="sub">{{ n.p.element }}·{{ n.p.yinYang }}</text>
          <g v-for="(s, k) in n.steps" :key="s.order" :transform="`translate(${-22 + k * 15} -30)`">
            <circle r="8" class="badge" /><text y="3.5" class="bt">{{ s.order }}</text>
          </g>
        </g>
        <path v-for="l in links" :key="l.key" :d="l.d" class="link" marker-end="url(#xlr-arrow)" />
        <text x="118" y="282" class="finger">食指</text>
        <text x="196" y="282" class="finger">中指</text>
        <text x="274" y="282" class="finger">无名指</text>
        <text x="220" y="350" class="legend">大安 → 留连 → 速喜</text>
        <text x="220" y="372" class="legend">→ 赤口 → 小吉 → 空亡</text>
      </svg>

      <ol class="steps">
        <li v-for="s in path" :key="s.order" :class="{ last: s.order === path.length }">
          <span class="no serif">{{ s.order }}</span>
          <div class="body">
            <div class="row top"><b class="serif">{{ s.label }}</b><span class="muted small">{{ s.input }}</span></div>
            <div class="row">
              <span class="pname serif">{{ s.palace }}</span>
              <span class="tag" :class="EL_CLASS[s.info.element]">{{ s.info.elementLabel }}</span>
              <span class="tag">{{ s.info.yinYang }}</span>
              <span class="tag" :class="s.info.fortune === '吉' ? 'lv-GOOD' : 'lv-CAUTION'">{{ s.info.fortune }}</span>
            </div>
            <p class="muted small">{{ s.info.palm }} · {{ s.info.keywords }}</p>
          </div>
        </li>
      </ol>
    </div>
  </section>
</template>

<style scoped>
.wrap { display: grid; grid-template-columns: minmax(260px, 380px) minmax(0, 1fr); gap: 24px; align-items: center; }
.hand { width: 100%; height: auto; }
.outline { fill: #f7efe0; stroke: #d8c7a6; stroke-width: 1.4; }
.outline path { stroke: #d8c7a6; }
.ring { fill: none; stroke: var(--gold); stroke-width: 1.2; stroke-dasharray: 4 5; opacity: 0.7; }
.link { pointer-events: none; fill: none; stroke: var(--cinnabar); stroke-width: 2; opacity: 0.75; stroke-dasharray: 6 4; animation: flow 1.6s linear infinite; }
@keyframes flow { to { stroke-dashoffset: -20; } }
.node { cursor: pointer; outline: none; }
.disc { fill: var(--card); stroke: var(--line-2); stroke-width: 1.5; transition: fill 0.2s; }
.node:hover .disc, .node:focus-visible .disc { stroke: var(--gold); }
.on .disc { fill: var(--gold-bg); stroke: var(--gold); stroke-width: 2; }
.final .disc { fill: var(--cinnabar); stroke: var(--cinnabar-d); }
.halo { fill: none; stroke: var(--jade); stroke-width: 2; stroke-dasharray: 3 3; }
.nm { text-anchor: middle; font-family: var(--serif); font-size: 16px; font-weight: 600; fill: var(--text); }
.sub { text-anchor: middle; font-size: 9.5px; fill: var(--muted); }
.final .nm, .final .sub { fill: #fbf3e6; }
.badge { fill: var(--ink-2); }
.bt { text-anchor: middle; font-size: 10px; fill: var(--gold-l); font-weight: 600; }
.finger { text-anchor: middle; font-size: 11px; fill: #a08a68; font-family: var(--serif); }
.legend { text-anchor: middle; font-size: 12px; fill: #8a7352; font-family: var(--serif); letter-spacing: 0.05em; }
.steps { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; position: relative; }
.steps li { display: flex; gap: 12px; padding: 10px 14px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; }
.steps li.last { border-color: var(--cinnabar); background: #fbf1ea; }
.no { flex: none; width: 28px; height: 28px; border-radius: 50%; display: grid; place-items: center; background: var(--ink-2); color: var(--gold-l); font-size: 14px; }
.last .no { background: var(--cinnabar); color: #fbf3e6; }
.body { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.body .row { gap: 6px; }
.pname { font-size: 20px; font-weight: 600; margin-right: 4px; }
@media (max-width: 860px) { .wrap { grid-template-columns: minmax(0, 1fr); } .hand { max-width: 340px; margin: 0 auto; } }
</style>
