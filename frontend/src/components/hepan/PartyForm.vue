<script setup lang="ts">
import { computed, useId } from 'vue'
import type { BirthInput, ChartOptions, Gender, Profile } from '@/api'
import BirthForm from '@/components/form/BirthForm.vue'
import OptionsFields from '@/components/form/OptionsFields.vue'
import { RELATION_TEXT, profilePillarsText } from '@/utils/bazi'
import type { PartyDraft } from './draft'

const model = defineModel<PartyDraft>({ required: true })
const props = defineProps<{ label: string; profiles: Profile[] }>()
const uid = useId()
const patch = (p: Partial<PartyDraft>) => (model.value = { ...model.value, ...p })
const birth = computed({ get: () => model.value.birth, set: (v: BirthInput) => patch({ birth: v }) })
const options = computed({ get: () => model.value.options, set: (v: ChartOptions) => patch({ options: v }) })
const chosen = computed(() => props.profiles.find((p) => p.id === model.value.profileId))
const GENDERS: { key: Gender; label: string }[] = [{ key: 'MALE', label: '男 · 乾造' }, { key: 'FEMALE', label: '女 · 坤造' }]
</script>

<template>
  <section class="card stack party" :aria-label="label">
    <header class="head">
      <h2 class="card-title">{{ label }}</h2>
      <div class="seg" role="group" :aria-label="label + '信息来源'">
        <button type="button" :aria-pressed="model.mode === 'input'" @click="patch({ mode: 'input' })">手动填写</button>
        <button type="button" :aria-pressed="model.mode === 'profile'" @click="patch({ mode: 'profile' })">选择档案</button>
      </div>
    </header>

    <template v-if="model.mode === 'profile'">
      <template v-if="profiles.length">
        <div class="field">
          <label :for="uid + 'p'">命盘档案</label>
          <select :id="uid + 'p'" class="select" :value="model.profileId ?? ''" @change="patch({ profileId: Number(($event.target as HTMLSelectElement).value) })">
            <option value="" disabled>请选择档案</option>
            <option v-for="p in profiles" :key="p.id" :value="p.id">{{ p.name }}（{{ RELATION_TEXT[p.relation] ?? '其他' }}）</option>
          </select>
        </div>
        <div v-if="chosen" class="chosen">
          <b class="serif">{{ profilePillarsText(chosen) }}</b>
          <span class="muted small">{{ chosen.birthText }}</span>
        </div>
      </template>
      <p v-else class="muted">还没有命盘档案，可以先手动填写，或到<RouterLink class="link" :to="{ path: '/profile', query: { tab: 'profiles' } }">命盘档案</RouterLink>新建。</p>
    </template>

    <template v-else>
      <div class="field">
        <span :id="uid + 'g'" class="label">性别（仅用于排盘，两方可为任意组合）</span>
        <div class="seg block" role="radiogroup" :aria-labelledby="uid + 'g'">
          <button v-for="g in GENDERS" :key="g.key" type="button" role="radio" :aria-checked="model.gender === g.key" @click="patch({ gender: g.key })">{{ g.label }}</button>
        </div>
      </div>
      <BirthForm v-model="birth" hide-gender />
      <OptionsFields v-if="model.birth.calendarType !== 'PILLARS'" v-model="options" hide-school />
    </template>
  </section>
</template>

<style scoped>
.party { min-width: 0; align-self: start; }
.head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.head .card-title { margin: 0; }
.chosen { display: flex; flex-direction: column; gap: 4px; padding: 12px 14px; background: var(--paper-2); border-radius: var(--r-s); overflow-wrap: anywhere; }
.chosen b { font-size: 20px; letter-spacing: 0.08em; }
.link { color: var(--cinnabar); text-decoration: underline; margin: 0 2px; }
</style>
