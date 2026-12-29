<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { reportsApi, type ReportOverview } from '@/api/reports'
import EChart, { type ChartOption } from '@/components/EChart.vue'
import MockAlert from '@/components/MockAlert.vue'

const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const pad = (n: number) => String(n).padStart(2, '0')
const fmtDate = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
const pct = (v: number | null | undefined) => (v == null ? '—' : (v * 100).toFixed(1) + '%')

function defaultRange(): [string, string] {
  const to = new Date()
  const from = new Date()
  from.setDate(to.getDate() - 29)
  return [fmtDate(from), fmtDate(to)]
}

const range = ref<[string, string]>(defaultRange())
const shortcuts = [
  { text: '近 7 天', value: () => { const to = new Date(); const from = new Date(); from.setDate(to.getDate() - 6); return [from, to] } },
  { text: '近 30 天', value: () => { const to = new Date(); const from = new Date(); from.setDate(to.getDate() - 29); return [from, to] } },
  { text: '近 90 天', value: () => { const to = new Date(); const from = new Date(); from.setDate(to.getDate() - 89); return [from, to] } },
]

const data = ref<ReportOverview | null>(null)
const loading = ref(false)
const error = ref('')

async function load() {
  if (!range.value) return
  loading.value = true
  error.value = ''
  try {
    data.value = await reportsApi.overview({ from: range.value[0], to: range.value[1] })
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

const shortDate = (d: string) => d.slice(5).replace('-', '/')

const registrationOption = computed<ChartOption>(() => {
  const daily = data.value?.registrations.daily ?? []
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 40, right: 16, top: 24, bottom: 30 },
    xAxis: { type: 'category', data: daily.map((d) => shortDate(d.date)) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{ name: '注册量', type: 'bar', data: daily.map((d) => d.count), itemStyle: { color: '#b88b4a' } }],
  }
})

const moduleOption = computed<ChartOption>(() => {
  const list = data.value?.readings.byModule ?? []
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c}（{d}%）' },
    legend: { orient: 'vertical', right: 0, top: 'middle' },
    series: [{ name: '测算量', type: 'pie', radius: ['40%', '68%'], center: ['38%', '50%'], data: list.map((m) => ({ name: m.moduleName, value: m.count })) }],
  }
})

const readingsOption = computed<ChartOption>(() => {
  const daily = data.value?.readings.daily ?? []
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 44, right: 16, top: 24, bottom: 30 },
    xAxis: { type: 'category', data: daily.map((d) => shortDate(d.date)) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{ name: '测算量', type: 'line', smooth: true, areaStyle: {}, data: daily.map((d) => d.count), itemStyle: { color: '#a63429' } }],
  }
})

const inviteOption = computed<ChartOption>(() => {
  const c = data.value?.inviteConversion
  const invited = c?.invitedRegistrations ?? 0
  const other = Math.max(0, (c?.registrations ?? 0) - invited)
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c}（{d}%）' },
    legend: { bottom: 0 },
    series: [{ name: '注册来源', type: 'pie', radius: '62%', data: [{ name: '邀请注册', value: invited }, { name: '其他注册', value: other }] }],
  }
})

const retentionOption = computed<ChartOption>(() => {
  const cohorts = data.value?.retention.cohorts ?? []
  const toPct = (v: number | null) => (v == null ? null : Number((v * 100).toFixed(1)))
  return {
    tooltip: { trigger: 'axis', valueFormatter: (v) => (v == null ? '—' : v + '%') },
    legend: { top: 0 },
    grid: { left: 44, right: 16, top: 36, bottom: 30 },
    xAxis: { type: 'category', data: cohorts.map((c) => shortDate(c.date)) },
    yAxis: { type: 'value', max: 100, axisLabel: { formatter: '{value}%' } },
    series: [
      { name: '次日留存', type: 'line', connectNulls: false, data: cohorts.map((c) => toPct(c.nextDay)) },
      { name: '7 日留存', type: 'line', connectNulls: false, data: cohorts.map((c) => toPct(c.day7)) },
      { name: '30 日留存', type: 'line', connectNulls: false, data: cohorts.map((c) => toPct(c.day30)) },
    ],
  }
})

const giftOption = computed<ChartOption>(() => {
  const daily = data.value?.giftRedemptions.daily ?? []
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 40, right: 16, top: 24, bottom: 30 },
    xAxis: { type: 'category', data: daily.map((d) => shortDate(d.date)) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{ name: '兑换次数', type: 'bar', data: daily.map((d) => d.count), itemStyle: { color: '#5b7c6f' } }],
  }
})

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <MockAlert scope="报表数据" />
    <el-card shadow="never" class="mb">
      <el-form inline @submit.prevent="load">
        <el-form-item label="日期范围">
          <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" :clearable="false" :shortcuts="shortcuts" start-placeholder="开始日期" end-placeholder="结束日期" @change="load" />
        </el-form-item>
        <el-form-item><el-button type="primary" native-type="submit" :loading="loading">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />

    <template v-if="data">
      <el-row :gutter="16" class="mb">
        <el-col :xs="12" :md="8" :lg="4"><el-card shadow="never"><el-statistic title="注册量" :value="data.registrations.total" /></el-card></el-col>
        <el-col :xs="12" :md="8" :lg="4"><el-card shadow="never"><el-statistic title="测算量" :value="data.readings.total" /></el-card></el-col>
        <el-col :xs="12" :md="8" :lg="4"><el-card shadow="never"><el-statistic title="邀请注册" :value="data.inviteConversion.invitedRegistrations" /></el-card></el-col>
        <el-col :xs="12" :md="8" :lg="4"><el-card shadow="never"><div class="muted small">邀请转化率</div><div class="big">{{ pct(data.inviteConversion.conversionRate) }}</div></el-card></el-col>
        <el-col :xs="12" :md="8" :lg="4"><el-card shadow="never"><el-statistic title="礼品码兑换" :value="data.giftRedemptions.total" /></el-card></el-col>
        <el-col :xs="12" :md="8" :lg="4"><el-card shadow="never"><el-statistic title="兑换发放次数" :value="data.giftRedemptions.quotaGranted" /></el-card></el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :xs="24" :lg="12" class="mb"><el-card shadow="never"><template #header><b>注册量</b></template><EChart :option="registrationOption" /></el-card></el-col>
        <el-col :xs="24" :lg="12" class="mb"><el-card shadow="never"><template #header><b>各板块测算量</b></template><EChart :option="moduleOption" /></el-card></el-col>
        <el-col :xs="24" :lg="12" class="mb"><el-card shadow="never"><template #header><b>测算量趋势</b></template><EChart :option="readingsOption" /></el-card></el-col>
        <el-col :xs="24" :lg="12" class="mb">
          <el-card shadow="never">
            <template #header><b>邀请转化</b></template>
            <div class="muted small">区间注册 {{ data.inviteConversion.registrations }} 人，其中邀请注册 {{ data.inviteConversion.invitedRegistrations }} 人，发起邀请 {{ data.inviteConversion.inviters }} 人</div>
            <EChart :option="inviteOption" height="276px" />
          </el-card>
        </el-col>
        <el-col :xs="24" :lg="12" class="mb">
          <el-card shadow="never">
            <template #header><b>留存</b></template>
            <div class="retention">
              <span>次日留存 <b>{{ pct(data.retention.summary.nextDay) }}</b></span>
              <span>7 日留存 <b>{{ pct(data.retention.summary.day7) }}</b></span>
              <span>30 日留存 <b>{{ pct(data.retention.summary.day30) }}</b></span>
            </div>
            <EChart :option="retentionOption" height="260px" />
          </el-card>
        </el-col>
        <el-col :xs="24" :lg="12" class="mb"><el-card shadow="never"><template #header><b>礼品码兑换</b></template><EChart :option="giftOption" /></el-card></el-col>
      </el-row>
    </template>
  </div>
</template>

<style scoped>
.mb { margin-bottom: 16px; }
.big { font-size: 24px; font-weight: 600; margin-top: 4px; }
.retention { display: flex; gap: 20px; flex-wrap: wrap; margin-bottom: 8px; }
</style>
