<script setup lang="ts">
import { computed } from 'vue'
import type { XlrBranch, XlrMoment } from '@/api'
import { LUNAR_DAYS, LUNAR_MONTHS, branchOfTime } from './xlr'

const model = defineModel<XlrMoment>({ required: true })
const props = withDefaults(defineProps<{ branches: XlrBranch[]; idPrefix: string; showDate?: boolean; showHour?: boolean; yearRequired?: boolean }>(), {
  showDate: true, showHour: true, yearRequired: false,
})

function patch(p: Partial<XlrMoment>) { model.value = { ...model.value, ...p } }

function setCalendar(t: 'SOLAR' | 'LUNAR') {
  if (t === model.value.calendarType) return
  if (t === 'LUNAR') {
    patch({ calendarType: t, lunarYear: model.value.lunarYear ?? (props.yearRequired ? new Date().getFullYear() - 30 : null), lunarMonth: model.value.lunarMonth ?? 1, lunarDay: model.value.lunarDay ?? 1 })
  } else {
    patch({ calendarType: t, solarDate: model.value.solarDate || new Date().toISOString().slice(0, 10) })
  }
}

const hour = computed(() => model.value.hourBranch ?? (model.value.time ? branchOfTime(model.value.time) : 1))
const hourInfo = computed(() => props.branches[hour.value - 1])

function setHour(v: number) { patch({ hourBranch: v, time: null }) }
function setTime(v: string) { patch({ time: v, hourBranch: null }) }
</script>

<template>
  <div class="moment">
    <template v-if="showDate">
      <div class="seg" role="group" aria-label="历法">
        <button type="button" :aria-pressed="model.calendarType === 'SOLAR'" @click="setCalendar('SOLAR')">公历</button>
        <button type="button" :aria-pressed="model.calendarType === 'LUNAR'" @click="setCalendar('LUNAR')">农历</button>
      </div>
      <div v-if="model.calendarType === 'SOLAR'" class="field">
        <label :for="idPrefix + '-date'">公历日期</label>
        <input :id="idPrefix + '-date'" class="input" type="date" min="1900-01-01" max="2100-12-31" :value="model.solarDate ?? ''" @input="patch({ solarDate: ($event.target as HTMLInputElement).value })" />
      </div>
      <div v-else class="lunar">
        <div class="field">
          <label :for="idPrefix + '-y'">农历年{{ yearRequired ? '' : '（可空）' }}</label>
          <input :id="idPrefix + '-y'" class="input" type="number" min="1900" max="2100" placeholder="如 1998" :value="model.lunarYear ?? ''"
            @input="patch({ lunarYear: Number(($event.target as HTMLInputElement).value) || null })" />
        </div>
        <div class="field">
          <label :for="idPrefix + '-m'">月</label>
          <select :id="idPrefix + '-m'" class="select" :value="model.lunarMonth ?? 1" @change="patch({ lunarMonth: Number(($event.target as HTMLSelectElement).value) })">
            <option v-for="(m, i) in LUNAR_MONTHS" :key="m" :value="i + 1">{{ m }}</option>
          </select>
        </div>
        <div class="field">
          <label :for="idPrefix + '-d'">日</label>
          <select :id="idPrefix + '-d'" class="select" :value="model.lunarDay ?? 1" @change="patch({ lunarDay: Number(($event.target as HTMLSelectElement).value) })">
            <option v-for="(d, i) in LUNAR_DAYS" :key="d" :value="i + 1">{{ d }}</option>
          </select>
        </div>
        <label v-if="model.lunarYear" class="leap"><input type="checkbox" :checked="!!model.lunarLeapMonth" @change="patch({ lunarLeapMonth: ($event.target as HTMLInputElement).checked })" />闰月</label>
      </div>
    </template>
    <div v-if="showHour" class="hour">
      <div class="field">
        <label :for="idPrefix + '-h'">时辰</label>
        <select :id="idPrefix + '-h'" class="select" :value="hour" @change="setHour(Number(($event.target as HTMLSelectElement).value))">
          <option v-for="b in branches" :key="b.index" :value="b.index">{{ b.name }}时（{{ b.hours }}）</option>
        </select>
      </div>
      <div class="field">
        <label :for="idPrefix + '-t'">或具体时间</label>
        <input :id="idPrefix + '-t'" class="input" type="time" :value="model.time ?? ''" @input="setTime(($event.target as HTMLInputElement).value)" />
      </div>
      <span v-if="hourInfo" class="tag htag">{{ hourInfo.name }}时 · {{ hourInfo.yinYang }} · {{ hourInfo.element }}</span>
    </div>
  </div>
</template>

<style scoped>
.moment { display: flex; flex-direction: column; gap: 12px; }
.moment > .seg { align-self: flex-start; }
.lunar { display: grid; grid-template-columns: 1.2fr 1fr 1fr; gap: 10px; align-items: end; }
.leap { grid-column: 1 / -1; display: flex; align-items: center; gap: 6px; font-size: 13px; color: var(--muted); }
.hour { display: grid; grid-template-columns: 1.4fr 1fr auto; gap: 10px; align-items: end; }
.htag { margin-bottom: 10px; }
@media (max-width: 860px) { .hour { grid-template-columns: 1fr 1fr; } .htag { grid-column: 1 / -1; justify-self: start; margin: 0; } }
</style>
