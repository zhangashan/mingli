<script setup lang="ts">
import { ref } from 'vue'
import Icon from './Icon.vue'

const props = defineProps<{ active: boolean; count: number; disabled?: boolean }>()
const emit = defineEmits<{ toggle: [] }>()
const burst = ref(0)
const particles = Array.from({ length: 10 }, (_, i) => ({ a: i * 36, c: i % 2 ? 'var(--gold)' : 'var(--cinnabar)', d: i % 3 ? 22 : 28 }))

function click() {
  if (!props.active) burst.value++
  emit('toggle')
}
</script>

<template>
  <button type="button" class="fav" :class="{ active }" :aria-pressed="active" :disabled="disabled"
    :aria-label="active ? '取消收藏' : '收藏报告'" @click="click">
    <span class="ico" :key="burst" :class="{ pop: burst && active }">
      <Icon name="star" :size="19" :filled="active" />
      <template v-if="burst && active">
        <i v-for="p in particles" :key="p.a" :style="{ '--a': p.a + 'deg', '--d': p.d + 'px', background: p.c }" />
      </template>
    </span>
    <span class="txt">{{ active ? '已收藏' : '收藏' }}</span>
    <span class="num" :key="'n' + count" :title="'收藏总数'">{{ count }}</span>
  </button>
</template>

<style scoped>
.fav { display: inline-flex; align-items: center; justify-content: center; gap: 6px; min-height: 40px; padding: 0 12px; border: 1px solid var(--line-2);
  border-radius: var(--r-s); background: var(--card); font-size: 14px; white-space: nowrap; transition: border-color 0.2s, color 0.2s; }
.fav.active { color: var(--cinnabar); border-color: rgba(166, 52, 41, 0.45); background: #fbf1ec; }
.ico { position: relative; display: inline-grid; }
.active .ico { color: var(--gold); }
.pop { animation: pop 0.5s var(--spring); }
@keyframes pop { 0% { transform: scale(1); } 25% { transform: scale(0.7); } 60% { transform: scale(1.25); } 100% { transform: scale(1); } }
.ico i { position: absolute; left: 50%; top: 50%; width: 5px; height: 5px; margin: -2.5px; border-radius: 50%; pointer-events: none; animation: burst 0.6s ease-out forwards; }
@keyframes burst { from { transform: rotate(var(--a)) translateY(0) scale(1); opacity: 1; } to { transform: rotate(var(--a)) translateY(calc(var(--d) * -1)) scale(0.2); opacity: 0; } }
.num { min-width: 20px; padding: 0 5px; border-radius: 9px; background: var(--paper-2); font-size: 12px; text-align: center; animation: bump 0.35s var(--spring); }
@keyframes bump { from { transform: translateY(6px); opacity: 0; } }
@media (max-width: 860px) { .fav { min-height: 44px; } }
</style>
