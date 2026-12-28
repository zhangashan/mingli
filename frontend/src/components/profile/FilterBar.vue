<script setup lang="ts">
import { ref } from 'vue'
import Icon from '@/components/ui/Icon.vue'
import Modal from '@/components/ui/Modal.vue'

defineProps<{ placeholder: string; chips: { key: string; label: string }[] }>()
const keyword = defineModel<string>({ required: true })
const emit = defineEmits<{ remove: [key: string]; reset: [] }>()
const open = ref(false)
</script>

<template>
  <div class="fb">
    <div class="bar">
      <label class="search">
        <Icon name="search" :size="18" />
        <input v-model="keyword" type="search" class="input" :placeholder="placeholder" :aria-label="placeholder" />
      </label>
      <button type="button" class="btn" @click="open = true"><Icon name="filter" :size="17" />筛选<span v-if="chips.length" class="badge">{{ chips.length }}</span></button>
    </div>
    <div v-if="chips.length" class="chips">
      <button v-for="c in chips" :key="c.key" type="button" class="chip" :aria-label="'移除筛选：' + c.label" @click="emit('remove', c.key)">{{ c.label }}<Icon name="close" :size="13" /></button>
      <button type="button" class="clear" @click="emit('reset')">清除全部</button>
    </div>
    <Modal :open="open" title="筛选条件" variant="sheet" :width="480" @close="open = false">
      <div class="stack"><slot /></div>
      <template #footer>
        <button type="button" class="btn" @click="emit('reset')">重置</button>
        <button type="button" class="btn btn-primary" @click="open = false">完成</button>
      </template>
    </Modal>
  </div>
</template>

<style scoped>
.fb { display: flex; flex-direction: column; gap: 10px; }
.bar { display: flex; gap: 10px; }
.search { position: relative; flex: 1; color: var(--muted); }
.search .icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); }
.search .input { padding-left: 38px; color: var(--text); }
.bar .btn { min-height: 42px; }
.badge { min-width: 18px; height: 18px; border-radius: 9px; background: var(--cinnabar); color: #fff; font-size: 11px; display: grid; place-items: center; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { display: inline-flex; align-items: center; gap: 4px; min-height: 30px; padding: 0 10px; border-radius: 999px; border: 1px solid rgba(166, 52, 41, 0.35); background: var(--cinnabar-bg); color: var(--cinnabar-d); font-size: 13px; }
.clear { border: 0; background: none; color: var(--muted); font-size: 13px; }
@media (max-width: 860px) { .bar .btn { min-height: 44px; } .chip, .clear { min-height: 44px; } }
</style>
