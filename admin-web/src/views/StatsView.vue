<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { adminApi, type AdminOverview } from '@/api/admin'

const overview = ref<AdminOverview | null>(null)
const loading = ref(false)
const error = ref('')
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtNum = (n: number) => n.toLocaleString('zh-CN')

async function loadStats() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await adminApi.overview()
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

const cards = computed(() => {
  const o = overview.value
  if (!o) return []
  return [
    { label: '总用户', value: o.totalUsers, sub: '今日新增 ' + fmtNum(o.todayNewUsers) },
    { label: '今日新增', value: o.todayNewUsers, sub: '新注册账号' },
    { label: '总测算', value: o.totalReadings, sub: '今日测算 ' + fmtNum(o.todayReadings) },
    { label: '今日测算', value: o.todayReadings, sub: '今日生成报告' },
    { label: '公开分享数', value: o.publicShares, sub: '当前有效分享链接' },
    { label: '已封禁账号', value: o.disabledUsers, sub: '状态为已封禁' },
  ]
})

const trendMax = computed(() => Math.max(1, ...(overview.value?.trend ?? []).flatMap((t) => [t.newUsers, t.readings])))
const topicTotal = computed(() => (overview.value?.topicBreakdown ?? []).reduce((s, t) => s + t.count, 0))
const shortDate = (d: string) => (d.length >= 10 ? d.slice(5, 10).replace('-', '/') : d)
const pct = (count: number, max: number) => Math.round((count / max) * 100)

onMounted(loadStats)
</script>

<template>
  <div v-loading="loading && !overview">
    <div class="page-head">
      <h2>核心指标</h2>
      <el-button :icon="Refresh" :loading="loading" @click="loadStats">刷新</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />

    <template v-if="overview">
      <el-row :gutter="16" class="mb">
        <el-col v-for="c in cards" :key="c.label" :xs="12" :sm="8" :lg="4" class="metric-col">
          <el-card shadow="never" class="metric">
            <div class="muted">{{ c.label }}</div>
            <div class="metric-value">{{ fmtNum(c.value) }}</div>
            <div class="muted small">{{ c.sub }}</div>
          </el-card>
        </el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :xs="24" :lg="12" class="metric-col">
          <el-card shadow="never">
            <template #header>
              <div class="card-head">
                <b>近 7 日趋势</b>
                <span class="legend"><i class="dot users" />新增用户 <i class="dot reads" />测算量</span>
              </div>
            </template>
            <div v-if="overview.trend.length" class="chart" role="img" aria-label="近7日新增用户与测算量柱状图">
              <div v-for="d in overview.trend" :key="d.date" class="chart-col">
                <div class="bars">
                  <div class="bar users" :style="{ height: Math.max(2, (d.newUsers / trendMax) * 100) + '%' }" :title="'新增用户 ' + d.newUsers"><span>{{ d.newUsers }}</span></div>
                  <div class="bar reads" :style="{ height: Math.max(2, (d.readings / trendMax) * 100) + '%' }" :title="'测算量 ' + d.readings"><span>{{ d.readings }}</span></div>
                </div>
                <span class="chart-date">{{ shortDate(d.date) }}</span>
              </div>
            </div>
            <el-empty v-else description="暂无趋势数据" :image-size="60" />
          </el-card>
        </el-col>
        <el-col :xs="24" :lg="12" class="metric-col">
          <el-card shadow="never">
            <template #header><b>各专题热度排行</b></template>
            <ol v-if="overview.topicBreakdown.length" class="topics">
              <li v-for="(tp, i) in overview.topicBreakdown" :key="tp.topic + i">
                <span class="rank" :class="{ top: i < 3 }">{{ i + 1 }}</span>
                <span class="topic-name">{{ tp.topicName }}</span>
                <el-progress :percentage="pct(tp.count, topicTotal || 1)" :show-text="false" class="topic-bar" />
                <span class="topic-count">{{ fmtNum(tp.count) }}<small v-if="topicTotal" class="muted"> · {{ pct(tp.count, topicTotal) }}%</small></span>
              </li>
            </ol>
            <el-empty v-else description="暂无专题数据" :image-size="60" />
          </el-card>
        </el-col>
      </el-row>
    </template>
  </div>
</template>

<style scoped>
.mb { margin-bottom: 16px; }
.metric-col { margin-bottom: 16px; }
.metric-value { font-size: 28px; font-weight: 600; margin: 6px 0 2px; }
.card-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
.legend { font-size: 12px; color: #8a8175; display: inline-flex; align-items: center; gap: 6px; }
.dot { display: inline-block; width: 10px; height: 10px; border-radius: 2px; }
.dot.users { background: #b88b4a; }
.dot.reads { background: #a63429; }
.chart { display: flex; align-items: flex-end; gap: 10px; height: 240px; padding-top: 18px; }
.chart-col { flex: 1; display: flex; flex-direction: column; align-items: center; height: 100%; min-width: 0; }
.bars { flex: 1; display: flex; align-items: flex-end; gap: 4px; width: 100%; justify-content: center; }
.bar { width: 38%; max-width: 28px; border-radius: 3px 3px 0 0; position: relative; min-height: 2px; }
.bar.users { background: #b88b4a; }
.bar.reads { background: #a63429; }
.bar span { position: absolute; top: -16px; left: 50%; transform: translateX(-50%); font-size: 11px; color: #6b6258; }
.chart-date { margin-top: 6px; font-size: 12px; color: #8a8175; }
.topics { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.topics li { display: grid; grid-template-columns: 26px 100px 1fr auto; align-items: center; gap: 10px; }
.rank { text-align: center; font-weight: 600; color: #8a8175; }
.rank.top { color: #a63429; }
.topic-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.topic-count { white-space: nowrap; }
</style>
