<script setup lang="ts">
import { computed } from 'vue'
import { LINE_NAMES } from './meihua'

const props = withDefaults(defineProps<{
  /** 六爻自下而上，1 阳 0 阴 */
  lines: number[]
  /** 动爻 1–6（仅本卦标注） */
  movingLine?: number | null
  size?: 'md' | 'sm'
}>(), { movingLine: null, size: 'md' })

/** 自上爻向下渲染，符合传统卦画自上而下书写的视觉 */
const rows = computed(() => props.lines.map((v, i) => ({ pos: i + 1, yang: !!v, moving: props.movingLine === i + 1 })).reverse())
const label = computed(() => props.lines.map((v, i) => LINE_NAMES[i] + (v ? '阳' : '阴') + (props.movingLine === i + 1 ? '（动）' : '')).join('，'))
</script>

<template>
  <div class="hex" :class="size" role="img" :aria-label="'卦画：' + label">
    <div v-for="r in rows" :key="r.pos" class="yao" :class="{ moving: r.moving, yang: r.yang, upper: r.pos > 3 }">
      <span class="bar" aria-hidden="true">
        <i /><i v-if="!r.yang" />
      </span>
      <span v-if="movingLine" class="mark serif" aria-hidden="true">{{ r.moving ? '● 动' : '' }}</span>
    </div>
  </div>
</template>

<style scoped>
.hex { display: flex; flex-direction: column; gap: 7px; align-items: center; }
.yao { display: flex; align-items: center; gap: 8px; width: 100%; justify-content: center; }
.bar { display: flex; gap: 12%; width: 112px; height: 9px; }
.bar i { flex: 1; background: var(--ink-3); border-radius: 2px; }
.moving .bar i { background: var(--cinnabar); box-shadow: 0 0 0 2px rgba(166, 52, 41, 0.14); }
.mark { width: 34px; font-size: 12px; color: var(--cinnabar); white-space: nowrap; letter-spacing: 0; }
.sm { gap: 4px; }
.sm .bar { width: 64px; height: 6px; }
.sm .mark { display: none; }
@media (max-width: 520px) {
  .bar { width: 84px; height: 8px; }
  .mark { width: 30px; font-size: 11px; }
}
</style>
