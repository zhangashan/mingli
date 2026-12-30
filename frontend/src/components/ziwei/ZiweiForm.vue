<script setup lang="ts">
import { computed, shallowRef, useId } from 'vue'
import type { Gender } from '@/api'
import { LUNAR_DAYS, LUNAR_MONTHS, currentYear } from '@/utils/bazi'
import { ZIWEI_HOUR_BRANCHES, ZIWEI_HOUR_RANGES, type ZiweiCalendar, type ZiweiHourBranch, type ZiweiRequest } from '@/api/ziwei'

defineProps<{ busy?: boolean }>()
const emit = defineEmits<{ submit: [req: ZiweiRequest] }>()
const uid = useId()

const calendarType = shallowRef<ZiweiCalendar>('SOLAR')
const gender = shallowRef<Gender>('MALE')
const solarDate = shallowRef('')
const lunarYear = shallowRef<number | ''>('')
const lunarMonth = shallowRef<number | ''>('')
const lunarDay = shallowRef<number | ''>('')
const lunarLeapMonth = shallowRef(false)
const hourBranch = shallowRef<ZiweiHourBranch | ''>('')
const error = shallowRef('')

const years = Array.from({ length: currentYear() - 1899 }, (_, i) => currentYear() - i)
const today = new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 10)
const num = (e: Event) => {
  const v = (e.target as HTMLSelectElement).value
  return v === '' ? '' : Number(v)
}

interface Example { label: string; req: ZiweiRequest }
const EXAMPLES: Example[] = [
  { label: '公历 1990-05-18 午时 · 男', req: { calendarType: 'SOLAR', gender: 'MALE', hourBranch: '午', solarDate: '1990-05-18' } },
  { label: '农历 1988 年三月初八 子时 · 女', req: { calendarType: 'LUNAR', gender: 'FEMALE', hourBranch: '子', lunarYear: 1988, lunarMonth: 3, lunarDay: 8, lunarLeapMonth: false } },
  { label: '公历 2000-01-01 辰时 · 男', req: { calendarType: 'SOLAR', gender: 'MALE', hourBranch: '辰', solarDate: '2000-01-01' } },
]

function apply(req: ZiweiRequest) {
  calendarType.value = req.calendarType
  gender.value = req.gender
  hourBranch.value = req.hourBranch
  solarDate.value = req.solarDate ?? ''
  lunarYear.value = req.lunarYear ?? ''
  lunarMonth.value = req.lunarMonth ?? ''
  lunarDay.value = req.lunarDay ?? ''
  lunarLeapMonth.value = !!req.lunarLeapMonth
  error.value = ''
}

function useExample(ex: Example) {
  apply(ex.req)
  emit('submit', { ...ex.req })
}

const hourLabel = computed(() => (hourBranch.value ? hourBranch.value + '时' : ''))

function submit() {
  error.value = ''
  if (!hourBranch.value) { error.value = '请选择出生时辰。'; return }
  if (calendarType.value === 'SOLAR') {
    if (!solarDate.value) { error.value = '请填写公历出生日期。'; return }
    if (solarDate.value < '1900-01-01' || solarDate.value > today) { error.value = '公历出生日期需在 1900-01-01 至今天之间。'; return }
    emit('submit', { calendarType: 'SOLAR', gender: gender.value, hourBranch: hourBranch.value, solarDate: solarDate.value })
    return
  }
  if (lunarYear.value === '' || lunarMonth.value === '' || lunarDay.value === '') { error.value = '请完整选择农历出生年、月、日。'; return }
  emit('submit', {
    calendarType: 'LUNAR', gender: gender.value, hourBranch: hourBranch.value,
    lunarYear: lunarYear.value, lunarMonth: lunarMonth.value, lunarDay: lunarDay.value, lunarLeapMonth: lunarLeapMonth.value,
  })
}
</script>

<template>
  <form class="card form" @submit.prevent="submit">
    <h2 class="card-title">出生信息</h2>
    <div class="seg block" role="tablist" aria-label="历法">
      <button type="button" role="tab" :aria-selected="calendarType === 'SOLAR'" @click="calendarType = 'SOLAR'">公历</button>
      <button type="button" role="tab" :aria-selected="calendarType === 'LUNAR'" @click="calendarType = 'LUNAR'">农历</button>
    </div>

    <div class="field">
      <span class="label" :id="uid + 'g'">性别</span>
      <div class="seg block" role="radiogroup" :aria-labelledby="uid + 'g'">
        <button type="button" role="radio" :aria-checked="gender === 'MALE'" @click="gender = 'MALE'">男</button>
        <button type="button" role="radio" :aria-checked="gender === 'FEMALE'" @click="gender = 'FEMALE'">女</button>
      </div>
    </div>

    <div v-if="calendarType === 'SOLAR'" class="field">
      <label :for="uid + 'd'">公历出生日期</label>
      <input :id="uid + 'd'" v-model="solarDate" class="input" type="date" min="1900-01-01" :max="today" />
    </div>
    <div v-else class="field">
      <span class="label">农历出生日期</span>
      <div class="grid-3 lunar">
        <select class="select" aria-label="农历年" :value="lunarYear" @change="lunarYear = num($event)">
          <option value="" disabled>年</option>
          <option v-for="y in years" :key="y" :value="y">{{ y }}年</option>
        </select>
        <select class="select" aria-label="农历月" :value="lunarMonth" @change="lunarMonth = num($event)">
          <option value="" disabled>月</option>
          <option v-for="(m, i) in LUNAR_MONTHS" :key="m" :value="i + 1">{{ m }}</option>
        </select>
        <select class="select" aria-label="农历日" :value="lunarDay" @change="lunarDay = num($event)">
          <option value="" disabled>日</option>
          <option v-for="(d, i) in LUNAR_DAYS" :key="d" :value="i + 1">{{ d }}</option>
        </select>
      </div>
      <label class="check"><input v-model="lunarLeapMonth" type="checkbox" />该月为闰月</label>
    </div>

    <div class="field">
      <label :for="uid + 'h'">出生时辰</label>
      <select :id="uid + 'h'" v-model="hourBranch" class="select">
        <option value="" disabled>选择十二时辰</option>
        <option v-for="b in ZIWEI_HOUR_BRANCHES" :key="b" :value="b">{{ b }}时（{{ ZIWEI_HOUR_RANGES[b] }}）</option>
      </select>
      <p v-if="hourLabel" class="muted small">已选 {{ hourLabel }}</p>
    </div>

    <div class="examples">
      <span class="label">快捷示例</span>
      <div class="row">
        <button v-for="ex in EXAMPLES" :key="ex.label" type="button" class="chip" :disabled="busy" @click="useExample(ex)">{{ ex.label }}</button>
      </div>
    </div>

    <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    <div class="actions">
      <button type="submit" class="btn btn-primary" :disabled="busy">{{ busy ? '排盘中…' : '排盘' }}</button>
    </div>
  </form>
</template>

<style scoped>
.form { display: flex; flex-direction: column; gap: 16px; }
.check { display: inline-flex; align-items: center; gap: 8px; font-size: 14px; cursor: pointer; min-height: 32px; align-self: flex-start; }
.check input { width: 18px; height: 18px; accent-color: var(--cinnabar); margin: 0; }
.examples { display: flex; flex-direction: column; gap: 8px; }
.chip { border: 1px solid var(--line-2); background: #fffdf8; border-radius: 999px; padding: 6px 12px; font-size: 13px; min-height: 36px; color: #5b4a35; }
.chip:hover:not(:disabled) { border-color: var(--gold); }
.actions { display: flex; justify-content: flex-end; }
.actions .btn { min-width: 140px; }
@media (max-width: 860px) {
  .check { min-height: 44px; }
  .chip { min-height: 44px; }
  .lunar { gap: 8px; }
  .lunar .select { padding: 8px 6px; }
  .actions .btn { width: 100%; }
}
</style>
