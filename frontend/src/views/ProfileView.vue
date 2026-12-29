<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AccountPanel from '@/components/profile/AccountPanel.vue'
import CancelAccount from '@/components/profile/CancelAccount.vue'
import GiftRedeemCard from '@/components/quota/GiftRedeemCard.vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import ProfileList from '@/components/profile/ProfileList.vue'
import RecordList from '@/components/profile/RecordList.vue'
import QuotaSummary from '@/components/quota/QuotaSummary.vue'
import RetentionHub from '@/components/retention/RetentionHub.vue'
import HistoryPanel from '@/components/retention/HistoryPanel.vue'
import FavoritesPanel from '@/components/retention/FavoritesPanel.vue'
import NotesPanel from '@/components/retention/NotesPanel.vue'
import CheckinPanel from '@/components/retention/CheckinPanel.vue'
import Icon from '@/components/ui/Icon.vue'
import { useAuthStore } from '@/stores/auth'
import { useUiStore } from '@/stores/ui'

const TABS = [
  { key: 'account', label: '个人资料' },
  { key: 'profiles', label: '命盘档案' },
  { key: 'history', label: '测算记录' },
  { key: 'favorites', label: '收藏夹' },
  { key: 'timeline', label: '测算历史' },
  { key: 'clips', label: '我的收藏' },
  { key: 'notes', label: '个人笔记' },
  { key: 'checkin', label: '每日签到' },
] as const
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const extras = useSiteExtrasStore()
const chartEntry = computed(() => extras.chartEntry())
const tab = computed(() => TABS.find((t) => t.key === route.query.tab)?.key ?? 'account')
const go = (key: string) => router.replace({ path: '/profile', query: key === 'account' ? {} : { tab: key } })
onMounted(() => {
  if (auth.isLoggedIn && !auth.user) auth.fetchMe().catch(() => null)
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h1>个人中心</h1><p>管理命盘档案、测算记录与收藏</p></div>
      <div class="bottom-bar">
        <button type="button" class="btn btn-primary grow" @click="ui.openProfileEditor()"><Icon name="plus" :size="18" />新建命盘</button>
        <RouterLink v-if="chartEntry" :to="chartEntry" class="btn grow"><Icon name="chart" :size="18" />{{ extras.isOn('BAZI') ? '八字排盘' : '去排盘' }}</RouterLink>
      </div>
    </div>
    <div class="tabs" role="tablist" aria-label="个人中心">
      <button v-for="t in TABS" :key="t.key" type="button" role="tab" :aria-selected="tab === t.key" @click="go(t.key)">{{ t.label }}</button>
    </div>
    <template v-if="tab === 'account'">
      <QuotaSummary />
      <GiftRedeemCard v-if="auth.isLoggedIn" />
      <RetentionHub @go="go" />
      <AccountPanel />
      <CancelAccount v-if="auth.isLoggedIn && auth.user && auth.user.role !== 'ADMIN'" />
    </template>
    <ProfileList v-else-if="tab === 'profiles'" />
    <HistoryPanel v-else-if="tab === 'timeline'" />
    <FavoritesPanel v-else-if="tab === 'clips'" />
    <NotesPanel v-else-if="tab === 'notes'" />
    <CheckinPanel v-else-if="tab === 'checkin'" />
    <RecordList v-else :key="tab" :favorites-only="tab === 'favorites'" />
  </div>
</template>

<style scoped>
.tabs { display: flex; gap: 4px; border-bottom: 1px solid var(--line); overflow-x: auto; scrollbar-width: none; }
.tabs button { flex: none; min-height: 44px; padding: 0 16px; border: 0; background: none; color: var(--muted); font-family: var(--serif); font-size: 16px; border-bottom: 2px solid transparent; margin-bottom: -1px; }
.tabs button[aria-selected="true"] { color: var(--cinnabar); border-bottom-color: var(--cinnabar); font-weight: 600; }
@media (max-width: 860px) { .tabs button { flex: 1 0 auto; padding: 0 10px; font-size: 15px; white-space: nowrap; } }
</style>
