<script setup lang="ts">
import type { CeziOption } from '@/api/cezi'

const { options, label, none = '不填' } = defineProps<{ options: CeziOption[]; label: string; none?: string }>()
const value = defineModel<string>({ required: true })
</script>

<template>
  <div class="field">
    <span class="label">{{ label }}</span>
    <div class="pick" role="radiogroup" :aria-label="label">
      <button v-if="none" type="button" role="radio" :aria-checked="!value" @click="value = ''">{{ none }}</button>
      <button v-for="o in options" :key="o.code" type="button" role="radio" :aria-checked="value === o.code" @click="value = o.code">{{ o.label }}</button>
    </div>
  </div>
</template>

<style scoped>
.pick { display: flex; flex-wrap: wrap; gap: 8px; }
button { min-height: 38px; padding: 0 14px; border: 1px solid var(--line-2); border-radius: var(--r-s); background: #fffefb; color: #5b4a35; font-size: 14px; transition: border-color 0.2s, background 0.2s; }
button[aria-checked="true"] { border-color: var(--cinnabar); background: var(--cinnabar-bg); color: var(--cinnabar-d); box-shadow: inset 0 0 0 1px var(--cinnabar); font-weight: 600; }
</style>
