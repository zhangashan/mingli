<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { checkinApi, type CheckinStatus } from '@/api/retention'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useQuotaStore } from '@/stores/quota'

const auth = useAuthStore()
const quota = useQuotaStore()
const status = ref<CheckinStatus | null>(null)
const loading = ref(true)
const busy = ref(false)
const month = ref('')

async function load() {
  if (!auth.isLoggedIn) { loading.value = false; return }
  loading.value = true
  try {
    status.value = await checkinApi.status(month.value || undefined)
    month.value = status.value.today.slice(0, 7)
  } catch { status.value = null } finally { loading.value = false }
}
onMounted(load)

async function changeMonth(delta: number) {
  const [y, m] = month.value.split('-').map(Number)
  const d = new Date(Date.UTC(y, m - 1 + delta, 1))
  month.value = d.toISOString().slice(0, 7)
  try { status.value = await checkinApi.status(month.value) } catch { /* handled */ }
}

async function doCheckin() {
  busy.value = true
  try {
    const r = await checkinApi.checkin()
    toast(r.reward > 0 ? `签到成功，获得 ${r.reward} 次测算次数` : '签到成功', 'success')
    await load()
    quota.refresh?.()
  } catch {
    await load()
  } finally { busy.value = false }
}

const cells = computed(() => {
  if (!month.value) return []
  const [y, m] = month.value.split('-').map(Number)
  const first = new Date(Date.UTC(y, m - 1, 1))
  const lead = (first.getUTCDay() + 6) % 7
  const days = new Date(Date.UTC(y, m, 0)).getUTCDate()
  const done = new Set(status.value?.monthDates ?? [])
  const out: { day: number | null; date: string; done: boolean; today: boolean }[] = []
  for (let i = 0; i < lead; i++) out.push({ day: null, date: '', done: false, today: false })
  for (let d = 1; d <= days; d++) {
    const date = `${month.value}-${String(d).padStart(2, '0')}`
    out.push({ day: d, date, done: done.has(date), today: date === status.value?.today })
  }
  return out
})
</script>

<template>
  <section class="card checkin">
    <div v-if="!auth.isLoggedIn" class="empty">
      <p>每日签到仅限登录用户，登录后每天可领取测算次数。</p>
      <RouterLink class="btn btn-primary" :to="{ path: '/auth', query: { redirect: '/profile?tab=checkin' } }">去登录</RouterLink>
    </div>
    <p v-else-if="loading" class="muted">加载中…</p>
    <template v-else-if="status">
      <div class="top">
        <div class="stat"><span class="num">{{ status.streak }}</span><span class="muted small">连续签到（天）</span></div>
        <div class="stat"><span class="num">{{ status.monthCheckins }}</span><span class="muted small">本月签到（天）</span></div>
        <div class="stat"><span class="num">{{ status.remaining ?? '—' }}</span><span class="muted small">剩余次数</span></div>
      </div>
      <div class="action">
        <button v-if="status.enabled" type="button" class="btn btn-primary big" :disabled="busy || status.checkedInToday" @click="doCheckin">
          {{ status.checkedInToday ? '今日已签到' : `签到 + ${status.reward} 次` }}
        </button>
        <p v-else class="muted">签到功能暂未开放</p>
        <p class="muted small">每天（北京时间）可签到一次，连续签到天数按自然日计算。</p>
      </div>
      <div class="cal">
        <div class="cal-head">
          <button type="button" class="btn btn-sm" @click="changeMonth(-1)">上月</button>
          <b>{{ month }}</b>
          <button type="button" class="btn btn-sm" @click="changeMonth(1)">下月</button>
        </div>
        <div class="grid week"><span v-for="w in ['一','二','三','四','五','六','日']" :key="w">{{ w }}</span></div>
        <div class="grid">
          <span v-for="(c, i) in cells" :key="i" class="cell" :class="{ done: c.done, today: c.today, blank: c.day === null }">{{ c.day ?? '' }}</span>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.checkin { display: flex; flex-direction: column; gap: 16px; }
.top { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.stat { display: flex; flex-direction: column; align-items: center; gap: 2px; padding: 12px 4px; border: 1px solid var(--line); border-radius: var(--r-s); background: var(--paper-2); text-align: center; }
.num { font-family: var(--serif); font-size: 26px; color: var(--cinnabar); }
.action { display: flex; flex-direction: column; align-items: center; gap: 6px; text-align: center; }
.big { min-width: 180px; min-height: 44px; font-size: 16px; }
.cal { display: flex; flex-direction: column; gap: 8px; max-width: 420px; width: 100%; margin: 0 auto; }
.cal-head { display: flex; align-items: center; justify-content: space-between; }
.grid { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 4px; }
.week span { text-align: center; color: var(--muted); font-size: 13px; }
.cell { aspect-ratio: 1; display: grid; place-items: center; border-radius: 6px; font-size: 14px; border: 1px solid transparent; }
.cell.done { background: #fbf1ec; color: var(--cinnabar); font-weight: 600; }
.cell.today { border-color: var(--gold); }
.btn-sm { min-height: 32px; padding: 0 10px; font-size: 13px; }
</style>
