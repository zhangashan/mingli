<script setup lang="ts">
import { computed, useId } from 'vue'
import type { BirthInput, CalendarType, PillarKey } from '@/api'
import { JIAZI, LUNAR_DAYS, LUNAR_MONTHS, currentYear, elClass } from '@/utils/bazi'

const model = defineModel<BirthInput>({ required: true })
defineProps<{ hideGender?: boolean }>()
const uid = useId()
const patch = (p: Partial<BirthInput>) => (model.value = { ...model.value, ...p })

const TABS: { key: CalendarType; label: string }[] = [
  { key: 'SOLAR', label: '公历' },
  { key: 'LUNAR', label: '农历' },
  { key: 'PILLARS', label: '直接输入八字' },
]
const PILLARS: { key: PillarKey; label: string }[] = [
  { key: 'year', label: '年柱' }, { key: 'month', label: '月柱' }, { key: 'day', label: '日柱' }, { key: 'hour', label: '时柱' },
]
const years = Array.from({ length: currentYear() - 1899 }, (_, i) => currentYear() - i)
const pillars = computed(() => model.value.pillars ?? { year: '', month: '', day: '', hour: '' })
function setPillar(key: PillarKey, e: Event) {
  patch({ pillars: { ...pillars.value, [key]: (e.target as HTMLSelectElement).value } })
}
const num = (e: Event) => {
  const v = (e.target as HTMLInputElement | HTMLSelectElement).value
  return v === '' ? null : Number(v)
}
const str = (e: Event) => (e.target as HTMLInputElement).value || null
const today = new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 10)
</script>

<template>
  <div class="stack birth">
    <div class="seg block" role="tablist" aria-label="输入方式">
      <button v-for="t in TABS" :key="t.key" type="button" role="tab" :aria-selected="model.calendarType === t.key" @click="patch({ calendarType: t.key })">{{ t.label }}</button>
    </div>

    <div v-if="!hideGender" class="field">
      <span class="label" :id="uid + 'g'">性别</span>
      <div class="seg block" role="radiogroup" :aria-labelledby="uid + 'g'">
        <button type="button" role="radio" :aria-checked="model.gender === 'MALE'" @click="patch({ gender: 'MALE' })">男 · 乾造</button>
        <button type="button" role="radio" :aria-checked="model.gender === 'FEMALE'" @click="patch({ gender: 'FEMALE' })">女 · 坤造</button>
      </div>
    </div>

    <div v-if="model.calendarType === 'SOLAR'" class="field">
      <label :for="uid + 'd'">公历出生日期</label>
      <input :id="uid + 'd'" class="input" type="date" min="1900-01-01" :max="today" :value="model.solarDate ?? ''" @input="patch({ solarDate: str($event) })" />
    </div>

    <div v-else-if="model.calendarType === 'LUNAR'" class="field">
      <span class="label">农历出生日期</span>
      <div class="grid-3 lunar">
        <select class="select" aria-label="农历年" :value="model.lunarYear ?? ''" @change="patch({ lunarYear: num($event) })">
          <option value="" disabled>年</option>
          <option v-for="y in years" :key="y" :value="y">{{ y }}年</option>
        </select>
        <select class="select" aria-label="农历月" :value="model.lunarMonth ?? ''" @change="patch({ lunarMonth: num($event) })">
          <option value="" disabled>月</option>
          <option v-for="(m, i) in LUNAR_MONTHS" :key="m" :value="i + 1">{{ m }}</option>
        </select>
        <select class="select" aria-label="农历日" :value="model.lunarDay ?? ''" @change="patch({ lunarDay: num($event) })">
          <option value="" disabled>日</option>
          <option v-for="(d, i) in LUNAR_DAYS" :key="d" :value="i + 1">{{ d }}</option>
        </select>
      </div>
      <label class="check"><input type="checkbox" :checked="model.lunarLeapMonth" @change="patch({ lunarLeapMonth: ($event.target as HTMLInputElement).checked })" />该月为闰月</label>
    </div>

    <template v-else>
      <div class="pillars">
        <div v-for="p in PILLARS" :key="p.key" class="pillar">
          <label :for="uid + p.key">{{ p.label }}</label>
          <div class="gz serif" aria-hidden="true">
            <template v-if="p.key === 'hour' && model.hourUnknown"><span class="muted">?</span><span class="muted">?</span></template>
            <template v-else>
              <span :class="elClass(pillars[p.key]?.[0])">{{ pillars[p.key]?.[0] ?? '—' }}</span>
              <span :class="elClass(pillars[p.key]?.[1])">{{ pillars[p.key]?.[1] ?? '—' }}</span>
            </template>
          </div>
          <select :id="uid + p.key" class="select" :value="pillars[p.key] ?? ''" :disabled="p.key === 'hour' && model.hourUnknown" @change="setPillar(p.key, $event)">
            <option value="" disabled>选择</option>
            <option v-for="g in JIAZI" :key="g" :value="g">{{ g }}</option>
          </select>
        </div>
      </div>
      <div class="field">
        <label :for="uid + 'y'">出生年份（可选，用于对应大运与流年的公历年份）</label>
        <select :id="uid + 'y'" class="select" :value="model.birthYear ?? ''" @change="patch({ birthYear: num($event) })">
          <option value="">不填写</option>
          <option v-for="y in years" :key="y" :value="y">{{ y }}年</option>
        </select>
      </div>
    </template>

    <div class="field">
      <div class="row between">
        <label :for="uid + 't'" class="label">{{ model.calendarType === 'PILLARS' ? '时柱' : '出生时间（北京时间）' }}</label>
        <label class="check"><input type="checkbox" :checked="model.hourUnknown" @change="patch({ hourUnknown: ($event.target as HTMLInputElement).checked })" />时辰不详</label>
      </div>
      <input v-if="model.calendarType !== 'PILLARS'" :id="uid + 't'" class="input" type="time" :disabled="model.hourUnknown" :value="model.birthTime ?? ''" @input="patch({ birthTime: str($event) })" />
      <p v-if="model.hourUnknown" class="muted small">时辰不详时只排年、月、日三柱，时柱相关结论不输出。</p>
    </div>
  </div>
</template>

<style scoped>
.between { justify-content: space-between; }
.check { display: inline-flex; align-items: center; gap: 8px; font-size: 14px; color: var(--text); cursor: pointer; min-height: 32px; align-self: flex-start; }
.check input { width: 18px; height: 18px; accent-color: var(--cinnabar); margin: 0; }
.pillars { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.pillar { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 10px 8px; border: 1px solid var(--line); border-radius: var(--r-s); background: #fffdf8; }
.pillar label { font-size: 13px; color: var(--muted); }
.gz { display: flex; flex-direction: column; font-size: 26px; line-height: 1.25; font-weight: 600; text-align: center; }
.pillar .select { padding: 6px; text-align: center; }
@media (max-width: 860px) {
  .check { min-height: 44px; }
  .pillars { gap: 6px; }
  .pillar { padding: 8px 4px; }
  .pillar .select { padding: 4px 0; appearance: none; text-align-last: center; }
  .lunar { gap: 8px; }
  .lunar .select { padding: 8px 6px; }
}
</style>
