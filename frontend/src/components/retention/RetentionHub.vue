<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { checkinApi, favoriteApi, historyApi, noteApi } from '@/api/retention'
import { useAuthStore } from '@/stores/auth'

const emit = defineEmits<{ go: [tab: string] }>()
const auth = useAuthStore()
const counts = ref<{ history: number | null; favorites: number | null; notes: number | null }>({ history: null, favorites: null, notes: null })
const checkinText = ref('')

onMounted(async () => {
  const [h, f, n] = await Promise.allSettled([
    historyApi.list({ size: 1 }), favoriteApi.list({ size: 1 }), noteApi.list({ size: 1 }),
  ])
  counts.value = {
    history: h.status === 'fulfilled' ? h.value.total : null,
    favorites: f.status === 'fulfilled' ? f.value.total : null,
    notes: n.status === 'fulfilled' ? n.value.total : null,
  }
  if (auth.isLoggedIn) {
    try {
      const s = await checkinApi.status()
      checkinText.value = !s.enabled ? '暂未开放' : s.checkedInToday ? `今日已签到 · 连续 ${s.streak} 天` : `今日未签到 · 连续 ${s.streak} 天`
    } catch { checkinText.value = '' }
  } else checkinText.value = '登录后可签到'
})
const n = (v: number | null) => (v === null ? '—' : String(v))
</script>

<template>
  <section class="hub" aria-label="我的留存">
    <h2 class="hub-title">我的记录与日常</h2>
    <div class="grid">
      <button type="button" class="tile" @click="emit('go', 'timeline')">
        <span class="k">测算历史</span><span class="v">{{ n(counts.history) }} 条</span><span class="d">六个板块的测算记录</span>
      </button>
      <button type="button" class="tile" @click="emit('go', 'clips')">
        <span class="k">我的收藏</span><span class="v">{{ n(counts.favorites) }} 条</span><span class="d">收藏的结论与古籍原文</span>
      </button>
      <button type="button" class="tile" @click="emit('go', 'notes')">
        <span class="k">个人笔记</span><span class="v">{{ n(counts.notes) }} 条</span><span class="d">仅自己可见的纯文本笔记</span>
      </button>
      <button type="button" class="tile" @click="emit('go', 'checkin')">
        <span class="k">每日签到</span><span class="v small">{{ checkinText || '—' }}</span><span class="d">签到领取测算次数</span>
      </button>
      <RouterLink to="/almanac" class="tile">
        <span class="k">干支历与节气</span><span class="v small">今日干支</span><span class="d">年月日干支、农历、节气时刻</span>
      </RouterLink>
      <RouterLink to="/feedback" class="tile" data-testid="profile-feedback-entry">
        <span class="k">留言反馈</span><span class="v small">建议与问题</span><span class="d">私信站方，不会公开展示</span>
      </RouterLink>
    </div>
  </section>
</template>

<style scoped>
.hub { display: flex; flex-direction: column; gap: 10px; }
.hub-title { font-size: 18px; }
.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 10px; }
.tile { display: flex; flex-direction: column; align-items: flex-start; gap: 4px; padding: 14px; text-align: left; border: 1px solid var(--line);
  border-radius: var(--r-s); background: var(--card); color: inherit; text-decoration: none; min-width: 0; }
.tile:hover { border-color: var(--gold); }
.k { font-family: var(--serif); font-size: 16px; }
.v { color: var(--cinnabar); font-size: 18px; }
.v.small { font-size: 14px; }
.d { color: var(--muted); font-size: 12px; }
@media (max-width: 480px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
