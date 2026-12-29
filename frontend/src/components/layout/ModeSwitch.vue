<script setup lang="ts">
import { ref } from 'vue'
import Modal from '@/components/ui/Modal.vue'
import { isMockMode, switchMode } from '@/utils/storage'

const mock = isMockMode()
const isDev = import.meta.env.DEV
const open = ref(false)
function resetMock() {
  Object.keys(localStorage).filter((k) => k.startsWith('foresight.mock.')).forEach((k) => localStorage.removeItem(k))
  window.location.assign('/')
}
</script>

<template>
  <template v-if="isDev">
  <button type="button" class="mode" :class="{ live: !mock }" :aria-label="mock ? '当前为演示模式，点击切换' : '当前为真实后端，点击切换'" @click="open = true">
    <i />{{ mock ? 'Mock' : '后端' }}
  </button>
  <Modal :open="open" title="数据来源" variant="sheet" :width="440" @close="open = false">
    <div class="stack">
      <p>当前使用：<b>{{ mock ? 'Mock 演示数据' : '真实后端 /api/v1' }}</b></p>
      <p class="muted small">Mock 模式用于后端就绪前体验全流程，排盘结果为固定演示样例，不代表真实推算。两种模式的登录状态相互独立。</p>
      <button type="button" class="btn btn-primary" @click="switchMode(!mock)">切换到{{ mock ? '真实后端' : 'Mock 演示' }}</button>
      <button v-if="mock" type="button" class="btn" @click="resetMock">清空 Mock 数据</button>
    </div>
  </Modal>
  </template>
</template>

<style scoped>
.mode { display: inline-flex; align-items: center; gap: 6px; min-height: 32px; padding: 0 10px; border-radius: 999px; border: 1px solid var(--line-2); background: var(--card); font-size: 12px; color: var(--muted); }
.mode i { width: 7px; height: 7px; border-radius: 50%; background: var(--gold); }
.mode.live i { background: var(--jade); }
@media (max-width: 860px) { .mode { min-height: 44px; border-color: transparent; background: transparent; padding: 0 4px; gap: 4px; } }
</style>
