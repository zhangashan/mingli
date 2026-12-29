<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  adminApi,
  type AdminOverview,
  type AdminShare,
  type AdminUser,
  type UserStatus,
} from '@/api/admin'
import type { SitePublicConfig } from '@/api/types'
import AdminQuotaPanel from '@/components/admin/AdminQuotaPanel.vue'
import Icon from '@/components/ui/Icon.vue'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import Loader from '@/components/ui/Loader.vue'
import Modal from '@/components/ui/Modal.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { PASSWORD_HINT, validatePassword } from '@/utils/password'

type Tab = 'stats' | 'users' | 'quota' | 'content'
const TABS: { id: Tab; label: string; glyph: string }[] = [
  { id: 'stats', label: '流量看板', glyph: '览' },
  { id: 'users', label: '用户与防刷', glyph: '户' },
  { id: 'quota', label: '次数与邀请', glyph: '邀' },
  { id: 'content', label: '公告与分享', glyph: '告' },
]

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const site = useSiteConfigStore()

const ready = ref(false)
const isAdmin = computed(() => auth.isLoggedIn && auth.user?.role === 'ADMIN')
const tab = ref<Tab>(TABS.some((t) => t.id === route.query.tab) ? (route.query.tab as Tab) : 'stats')

function selectTab(id: Tab) {
  tab.value = id
  router.replace({ query: { ...route.query, tab: id } })
}

const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')
const fmtNum = (n: number) => n.toLocaleString('zh-CN')

/* ---------- 流量看板 ---------- */
const overview = ref<AdminOverview | null>(null)
const statsLoading = ref(false)
const statsError = ref('')

async function loadStats() {
  statsLoading.value = true
  statsError.value = ''
  try {
    overview.value = await adminApi.overview()
  } catch (e) {
    statsError.value = errText(e)
  } finally {
    statsLoading.value = false
  }
}

const cards = computed(() => {
  const o = overview.value
  if (!o) return []
  return [
    { label: '总用户', value: o.totalUsers, sub: '今日新增 ' + fmtNum(o.todayNewUsers), glyph: '人' },
    { label: '今日新增', value: o.todayNewUsers, sub: '新注册账号', glyph: '新' },
    { label: '总测算', value: o.totalReadings, sub: '今日测算 ' + fmtNum(o.todayReadings), glyph: '测' },
    { label: '今日测算', value: o.todayReadings, sub: '今日生成报告', glyph: '日' },
    { label: '公开分享数', value: o.publicShares, sub: '当前有效分享链接', glyph: '享' },
    { label: '已封禁账号', value: o.disabledUsers, sub: '状态为已封禁', glyph: '禁' },
  ]
})

const trendMax = computed(() => Math.max(1, ...(overview.value?.trend ?? []).flatMap((t) => [t.newUsers, t.readings])))
const topicTotal = computed(() => (overview.value?.topicBreakdown ?? []).reduce((s, t) => s + t.count, 0))
const topicMax = computed(() => Math.max(1, ...(overview.value?.topicBreakdown ?? []).map((t) => t.count)))
const shortDate = (d: string) => (d.length >= 10 ? d.slice(5, 10).replace('-', '/') : d)

/* ---------- 用户与防刷 ---------- */
const SIZE = 20
const keyword = ref('')
const appliedKeyword = ref('')
const statusFilter = ref<'' | UserStatus>('')
const userPage = ref(0)
const users = ref<AdminUser[]>([])
const userTotal = ref(0)
const usersLoading = ref(false)
const usersError = ref('')
const userPages = computed(() => Math.max(1, Math.ceil(userTotal.value / SIZE)))
let debounce = 0

async function loadUsers() {
  usersLoading.value = true
  usersError.value = ''
  try {
    const res = await adminApi.users({ keyword: appliedKeyword.value, status: statusFilter.value, page: userPage.value, size: SIZE })
    users.value = res.list
    userTotal.value = res.total
    if (!res.list.length && userPage.value > 0 && res.total <= userPage.value * SIZE) {
      userPage.value = Math.max(0, Math.ceil(res.total / SIZE) - 1)
      return loadUsers()
    }
  } catch (e) {
    usersError.value = errText(e)
  } finally {
    usersLoading.value = false
  }
}

function searchNow() {
  window.clearTimeout(debounce)
  appliedKeyword.value = keyword.value.trim()
  userPage.value = 0
  loadUsers()
}
watch(keyword, () => {
  window.clearTimeout(debounce)
  debounce = window.setTimeout(searchNow, 400)
})
watch(statusFilter, () => {
  userPage.value = 0
  loadUsers()
})
function goUserPage(p: number) {
  userPage.value = Math.min(Math.max(0, p), userPages.value - 1)
  loadUsers()
}
const isSelf = (u: AdminUser) => !!auth.user && u.id === auth.user.id
/** 管理员账号（含本人）不允许被重置密码或封禁/解封 */
const isProtectedAdmin = (u: AdminUser) => u.role === 'ADMIN'
const ADMIN_PROTECTED_TIP = '不可操作管理员账号'
/** 展示手机号：后端已脱敏（如 138****1234）则原样展示；若返回完整 11 位手机号则前端再脱敏 */
function displayPhone(phone: string | null | undefined): string {
  if (!phone) return '—'
  const v = phone.trim()
  return /^1\d{10}$/.test(v) ? v.slice(0, 3) + '****' + v.slice(7) : v
}

/* 二次确认 */
const confirm = ref<{ title: string; text: string; action: string; danger: boolean; run: () => Promise<void> } | null>(null)
const confirming = ref(false)

async function runConfirm() {
  if (!confirm.value) return
  confirming.value = true
  try {
    await confirm.value.run()
    confirm.value = null
  } catch {
    /* 错误已由请求层提示 */
  } finally {
    confirming.value = false
  }
}

function askUnbind(u: AdminUser) {
  confirm.value = {
    title: '解绑设备',
    text: '确定解除账号「' + u.nickname + '（' + u.username + '）」的注册设备绑定吗？解绑后该设备可重新用于注册。',
    action: '确认解绑',
    danger: false,
    run: async () => {
      await adminApi.unbindDevice(u.id)
      toast('已解绑设备', 'success')
      await loadUsers()
    },
  }
}

function askStatus(u: AdminUser) {
  if (isSelf(u) || isProtectedAdmin(u)) return
  const disable = u.status !== 'DISABLED'
  confirm.value = {
    title: disable ? '封禁账号' : '解封账号',
    text: disable
      ? '确定封禁账号「' + u.nickname + '（' + u.username + '）」吗？封禁后该账号将无法登录。'
      : '确定解封账号「' + u.nickname + '（' + u.username + '）」吗？解封后该账号可正常登录。',
    action: disable ? '确认封禁' : '确认解封',
    danger: disable,
    run: async () => {
      await adminApi.setStatus(u.id, disable ? 'DISABLED' : 'ACTIVE')
      toast(disable ? '已封禁该账号' : '已解封该账号', 'success')
      await Promise.all([loadUsers(), overview.value ? loadStats() : Promise.resolve()])
    },
  }
}

/* 重置密码 */
const pwTarget = ref<AdminUser | null>(null)
const pwForm = reactive({ next: '', again: '' })
const pwError = ref('')
const pwSaving = ref(false)
const pwConfirming = ref(false)

function openReset(u: AdminUser) {
  if (isProtectedAdmin(u)) {
    toast(ADMIN_PROTECTED_TIP, 'error')
    return
  }
  pwTarget.value = u
  pwForm.next = ''
  pwForm.again = ''
  pwError.value = ''
  pwConfirming.value = false
}
function checkPassword(): boolean {
  const pwProblem = validatePassword(pwForm.next, '新密码')
  if (pwProblem) pwError.value = pwProblem
  else if (pwForm.next !== pwForm.again) pwError.value = '两次输入的密码不一致'
  else pwError.value = ''
  return !pwError.value
}
function requestReset() {
  if (checkPassword()) pwConfirming.value = true
}
async function submitReset() {
  if (!pwTarget.value || !checkPassword()) return
  pwSaving.value = true
  try {
    await adminApi.resetPassword(pwTarget.value.id, pwForm.next)
    toast('已重置「' + pwTarget.value.username + '」的密码', 'success')
    pwTarget.value = null
  } catch {
    pwConfirming.value = false
  } finally {
    pwSaving.value = false
  }
}

/* ---------- 公告与分享 ---------- */
const cfg = reactive<SitePublicConfig>({ announcementEnabled: false, announcementText: '', maintenanceMode: false, maintenanceMessage: '', registrationEnabled: true })
const cfgLoading = ref(false)
const cfgSaving = ref(false)
const cfgError = ref('')

async function loadConfig() {
  cfgLoading.value = true
  cfgError.value = ''
  try {
    Object.assign(cfg, await adminApi.getSiteConfig())
  } catch (e) {
    cfgError.value = errText(e)
  } finally {
    cfgLoading.value = false
  }
}
async function saveConfig() {
  if (cfg.announcementEnabled && !cfg.announcementText.trim()) {
    toast('开启全站公告时请填写公告文案', 'error')
    return
  }
  cfgSaving.value = true
  try {
    const saved = await adminApi.saveSiteConfig({
      announcementEnabled: cfg.announcementEnabled,
      announcementText: cfg.announcementText.trim(),
      maintenanceMode: cfg.maintenanceMode,
      maintenanceMessage: cfg.maintenanceMessage.trim(),
      registrationEnabled: cfg.registrationEnabled,
    })
    Object.assign(cfg, saved)
    site.apply(saved)
    toast('站点配置已保存', 'success')
  } catch {
    /* 已提示 */
  } finally {
    cfgSaving.value = false
  }
}

const sharePage = ref(0)
const shares = ref<AdminShare[]>([])
const shareTotal = ref(0)
const sharesLoading = ref(false)
const sharesError = ref('')
const sharePages = computed(() => Math.max(1, Math.ceil(shareTotal.value / SIZE)))

async function loadShares() {
  sharesLoading.value = true
  sharesError.value = ''
  try {
    const res = await adminApi.shares({ page: sharePage.value, size: SIZE })
    shares.value = res.list
    shareTotal.value = res.total
    if (!res.list.length && sharePage.value > 0) {
      sharePage.value -= 1
      return loadShares()
    }
  } catch (e) {
    sharesError.value = errText(e)
  } finally {
    sharesLoading.value = false
  }
}
function goSharePage(p: number) {
  sharePage.value = Math.min(Math.max(0, p), sharePages.value - 1)
  loadShares()
}
function askUnshare(s: AdminShare) {
  confirm.value = {
    title: '下架分享',
    text: '确定下架分享「' + s.topicName + (s.nickname ? ' · ' + s.nickname : '') + '」吗？下架后原链接将无法访问。',
    action: '确认下架',
    danger: true,
    run: async () => {
      await adminApi.removeShare(s.shareToken)
      toast('已下架该分享', 'success')
      await loadShares()
    },
  }
}

const loadedTabs = new Set<Tab>()
function ensureTab(t: Tab) {
  if (!isAdmin.value || loadedTabs.has(t)) return
  loadedTabs.add(t)
  if (t === 'stats') loadStats()
  if (t === 'users') loadUsers()
  if (t === 'content') {
    loadConfig()
    loadShares()
  }
}
watch(tab, ensureTab)

onMounted(async () => {
  if (auth.isLoggedIn && !auth.user) await auth.fetchMe().catch(() => null)
  ready.value = true
  ensureTab(tab.value)
})
onBeforeUnmount(() => window.clearTimeout(debounce))
</script>
<template>
  <div class="admin page">
    <Loader v-if="!ready" />

    <section v-else-if="!isAdmin" class="card denied" role="alert">
      <span class="seal solid big-seal" aria-hidden="true">禁</span>
      <h1>仅管理员可访问</h1>
      <p class="muted">当前账号没有管理后台权限。如需开通，请联系站点管理员。</p>
      <RouterLink to="/" class="btn btn-primary">返回首页</RouterLink>
    </section>

    <template v-else>
      <header class="admin-head">
        <div>
          <h1>管理后台</h1>
          <p class="muted">运营概览、用户防刷与站点公告管理</p>
        </div>
        <span class="seal gold">管理员 · {{ auth.user?.nickname }}</span>
      </header>

      <div class="tabs" role="tablist" aria-label="后台功能">
        <button v-for="tb in TABS" :key="tb.id" type="button" role="tab" class="tab" :aria-selected="tab === tb.id" @click="selectTab(tb.id)">
          <span class="tab-glyph" aria-hidden="true">{{ tb.glyph }}</span>{{ tb.label }}
        </button>
      </div>

      <!-- 流量看板 -->
      <section v-if="tab === 'stats'" class="stack-lg" role="tabpanel">
        <div class="row between">
          <h2 class="sec-title">核心指标</h2>
          <button type="button" class="btn" :disabled="statsLoading" @click="loadStats"><Icon name="refresh" :size="16" />刷新</button>
        </div>
        <p v-if="statsError" class="notice error">{{ statsError }}</p>
        <Loader v-else-if="statsLoading && !overview" />
        <template v-if="overview">
          <div class="metrics">
            <article v-for="c in cards" :key="c.label" class="card metric">
              <span class="metric-glyph serif" aria-hidden="true">{{ c.glyph }}</span>
              <div>
                <p class="metric-label">{{ c.label }}</p>
                <p class="metric-value serif">{{ fmtNum(c.value) }}</p>
                <p class="metric-sub">{{ c.sub }}</p>
              </div>
            </article>
          </div>

          <div class="two-col">
            <section class="card">
              <h2 class="card-title">近 7 日趋势</h2>
              <div class="legend"><span><i class="dot users" />新增用户</span><span><i class="dot reads" />测算量</span></div>
              <div v-if="overview.trend.length" class="chart" role="img" aria-label="近7日新增用户与测算量柱状图">
                <div v-for="d in overview.trend" :key="d.date" class="chart-col">
                  <div class="bars">
                    <div class="bar users" :style="{ height: Math.max(2, (d.newUsers / trendMax) * 100) + '%' }" :title="'新增用户 ' + d.newUsers"><span>{{ d.newUsers }}</span></div>
                    <div class="bar reads" :style="{ height: Math.max(2, (d.readings / trendMax) * 100) + '%' }" :title="'测算量 ' + d.readings"><span>{{ d.readings }}</span></div>
                  </div>
                  <span class="chart-date">{{ shortDate(d.date) }}</span>
                </div>
              </div>
              <p v-else class="muted">暂无趋势数据</p>
            </section>

            <section class="card">
              <h2 class="card-title">各专题热度排行</h2>
              <ol v-if="overview.topicBreakdown.length" class="topics">
                <li v-for="(tp, i) in overview.topicBreakdown" :key="tp.topic + i">
                  <span class="rank serif" :class="{ top: i < 3 }">{{ i + 1 }}</span>
                  <span class="topic-name">{{ tp.topicName }}</span>
                  <span class="topic-bar"><i :style="{ width: (tp.count / topicMax) * 100 + '%' }" /></span>
                  <span class="topic-count">{{ fmtNum(tp.count) }}<small v-if="topicTotal"> · {{ Math.round((tp.count / topicTotal) * 100) }}%</small></span>
                </li>
              </ol>
              <p v-else class="muted">暂无专题数据</p>
            </section>
          </div>
        </template>
      </section>

      <!-- 用户与防刷 -->
      <section v-else-if="tab === 'users'" class="stack-lg" role="tabpanel">
        <form class="card filters" @submit.prevent="searchNow">
          <div class="search">
            <Icon name="search" :size="18" />
            <input v-model="keyword" class="input" type="search" placeholder="搜索账号 / 昵称 / 手机号" aria-label="搜索用户" enterkeyhint="search" />
          </div>
          <div class="seg" role="group" aria-label="状态筛选">
            <button type="button" :aria-pressed="statusFilter === ''" @click="statusFilter = ''">全部</button>
            <button type="button" :aria-pressed="statusFilter === 'ACTIVE'" @click="statusFilter = 'ACTIVE'">正常</button>
            <button type="button" :aria-pressed="statusFilter === 'DISABLED'" @click="statusFilter = 'DISABLED'">已封禁</button>
          </div>
          <button type="submit" class="btn btn-ink">搜索</button>
        </form>

        <p v-if="usersError" class="notice error">{{ usersError }}</p>
        <Loader v-if="usersLoading && !users.length" />
        <p v-else-if="!users.length && !usersError" class="card muted empty">没有符合条件的用户</p>

        <template v-else-if="users.length">
          <div class="card table-wrap desktop-table">
            <table class="tbl">
              <thead><tr><th>ID</th><th>账号</th><th>昵称</th><th>手机号</th><th>角色</th><th>状态</th><th>设备</th><th>注册时间</th><th class="ops-h">操作</th></tr></thead>
              <tbody>
                <tr v-for="u in users" :key="u.id">
                  <td>{{ u.id }}</td>
                  <td>{{ u.username }}<span v-if="isSelf(u)" class="tag self">本人</span></td>
                  <td>{{ u.nickname }}</td>
                  <td>{{ displayPhone(u.phone) }}</td>
                  <td><span class="tag" :class="{ admin: u.role === 'ADMIN' }">{{ u.role === 'ADMIN' ? '管理员' : '用户' }}</span></td>
                  <td><span class="status" :class="u.status === 'DISABLED' ? 'off' : 'on'">{{ u.status === 'DISABLED' ? '已封禁' : '正常' }}</span></td>
                  <td>{{ u.deviceBound === null ? '—' : u.deviceBound ? '已绑定' : '未绑定' }}</td>
                  <td class="nowrap">{{ fmtTime(u.createdAt) }}</td>
                  <td>
                    <div class="ops">
                      <button type="button" class="btn sm" :disabled="isProtectedAdmin(u)" :title="isProtectedAdmin(u) ? ADMIN_PROTECTED_TIP : undefined" @click="openReset(u)">重置密码</button>
                      <button type="button" class="btn sm" @click="askUnbind(u)">解绑设备</button>
                      <button type="button" class="btn sm" :class="{ danger: u.status !== 'DISABLED' }" :disabled="isSelf(u) || isProtectedAdmin(u)" :title="isProtectedAdmin(u) ? ADMIN_PROTECTED_TIP : isSelf(u) ? '不能封禁当前登录的管理员账号' : undefined" @click="askStatus(u)">
                        {{ u.status === 'DISABLED' ? '解封' : '封禁' }}
                      </button>
                      <span v-if="isProtectedAdmin(u)" class="muted small ops-tip">{{ ADMIN_PROTECTED_TIP }}</span>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <ul class="cards-list mobile-cards">
            <li v-for="u in users" :key="u.id" class="card user-card">
              <div class="uc-head">
                <b>{{ u.nickname }}</b><span class="muted">@{{ u.username }}</span>
                <span v-if="isSelf(u)" class="tag self">本人</span>
                <span class="spacer" />
                <span class="status" :class="u.status === 'DISABLED' ? 'off' : 'on'">{{ u.status === 'DISABLED' ? '已封禁' : '正常' }}</span>
              </div>
              <dl class="uc-meta">
                <div><dt>ID</dt><dd>{{ u.id }}</dd></div>
                <div><dt>手机号</dt><dd>{{ displayPhone(u.phone) }}</dd></div>
                <div><dt>角色</dt><dd>{{ u.role === 'ADMIN' ? '管理员' : '用户' }}</dd></div>
                <div><dt>设备</dt><dd>{{ u.deviceBound === null ? '—' : u.deviceBound ? '已绑定' : '未绑定' }}</dd></div>
                <div><dt>注册</dt><dd>{{ fmtTime(u.createdAt) }}</dd></div>
              </dl>
              <div class="ops">
                <button type="button" class="btn sm" :disabled="isProtectedAdmin(u)" :title="isProtectedAdmin(u) ? ADMIN_PROTECTED_TIP : undefined" @click="openReset(u)">重置密码</button>
                <button type="button" class="btn sm" @click="askUnbind(u)">解绑设备</button>
                <button type="button" class="btn sm" :class="{ danger: u.status !== 'DISABLED' }" :disabled="isSelf(u) || isProtectedAdmin(u)" :title="isProtectedAdmin(u) ? ADMIN_PROTECTED_TIP : undefined" @click="askStatus(u)">{{ u.status === 'DISABLED' ? '解封' : '封禁' }}</button>
              </div>
              <p v-if="isProtectedAdmin(u)" class="muted small">{{ ADMIN_PROTECTED_TIP }}</p>
              <p v-else-if="isSelf(u)" class="muted small">当前登录的管理员账号不能封禁自己</p>
            </li>
          </ul>
        </template>

        <nav v-if="userTotal > 0" class="pager" aria-label="用户分页">
          <button type="button" class="btn" :disabled="userPage <= 0 || usersLoading" @click="goUserPage(userPage - 1)">上一页</button>
          <span class="muted small">{{ userPage + 1 }} / {{ userPages }} · 共 {{ userTotal }} 条</span>
          <button type="button" class="btn" :disabled="userPage >= userPages - 1 || usersLoading" @click="goUserPage(userPage + 1)">下一页</button>
        </nav>
      </section>

      <!-- 公告与分享 -->
      <AdminQuotaPanel v-else-if="tab === 'quota'" />
      <section v-else class="stack-lg" role="tabpanel">
        <section class="card">
          <h2 class="card-title">站点配置</h2>
          <p v-if="cfgError" class="notice error">{{ cfgError }}</p>
          <Loader v-if="cfgLoading" />
          <form v-else class="cfg" @submit.prevent="saveConfig">
            <div class="cfg-row">
              <div class="cfg-label"><b>全站公告</b><small>开启后在页面顶部展示可关闭的公告条</small></div>
              <JellySwitch v-model="cfg.announcementEnabled" label="全站公告开关" on-text="开" off-text="关" />
            </div>
            <div class="field">
              <label for="cfg-ann">公告文案</label>
              <textarea id="cfg-ann" v-model="cfg.announcementText" class="textarea" rows="2" maxlength="500" placeholder="例如：本周六 02:00–04:00 系统升级，期间可能短暂无法访问。" />
            </div>
            <div class="cfg-row">
              <div class="cfg-label"><b>维护模式</b><small>开启后在除管理后台、登录页以外的页面顶部展示维护提示</small></div>
              <JellySwitch v-model="cfg.maintenanceMode" label="维护模式开关" on-text="开" off-text="关" />
            </div>
            <div class="field">
              <label for="cfg-mnt">维护提示文案</label>
              <textarea id="cfg-mnt" v-model="cfg.maintenanceMessage" class="textarea" rows="2" maxlength="500" placeholder="留空则显示默认维护提示" />
            </div>
            <div class="cfg-row">
              <div class="cfg-label"><b>开放注册</b><small>关闭后新用户无法注册账号</small></div>
              <JellySwitch v-model="cfg.registrationEnabled" label="开放注册开关" on-text="开" off-text="关" />
            </div>
            <div class="row end">
              <button type="button" class="btn" :disabled="cfgSaving" @click="loadConfig">重新读取</button>
              <button type="submit" class="btn btn-primary" :disabled="cfgSaving">{{ cfgSaving ? '保存中…' : '保存配置' }}</button>
            </div>
          </form>
        </section>

        <section class="stack-lg">
          <div class="row between">
            <h2 class="sec-title">公开分享 <small class="muted">共 {{ shareTotal }} 条</small></h2>
            <button type="button" class="btn" :disabled="sharesLoading" @click="loadShares"><Icon name="refresh" :size="16" />刷新</button>
          </div>
          <p v-if="sharesError" class="notice error">{{ sharesError }}</p>
          <Loader v-if="sharesLoading && !shares.length" />
          <p v-else-if="!shares.length && !sharesError" class="card muted empty">暂无公开分享</p>
          <template v-else-if="shares.length">
            <div class="card table-wrap desktop-table">
              <table class="tbl">
                <thead><tr><th>专题</th><th>分享者</th><th>摘要</th><th>分享时间</th><th>链接</th><th class="ops-h">操作</th></tr></thead>
                <tbody>
                  <tr v-for="s in shares" :key="s.shareToken">
                    <td class="nowrap">{{ s.topicName }}</td>
                    <td>{{ s.nickname || '—' }}<small v-if="s.username && s.username !== s.nickname" class="muted"> @{{ s.username }}</small></td>
                    <td class="summary">{{ s.summaryText || '—' }}</td>
                    <td class="nowrap">{{ fmtTime(s.createdAt) }}</td>
                    <td><RouterLink :to="'/share/' + s.shareToken" target="_blank" class="link">查看</RouterLink></td>
                    <td><button type="button" class="btn sm danger" @click="askUnshare(s)">下架</button></td>
                  </tr>
                </tbody>
              </table>
            </div>
            <ul class="cards-list mobile-cards">
              <li v-for="s in shares" :key="s.shareToken" class="card user-card">
                <div class="uc-head"><b>{{ s.topicName }}</b><span class="muted">{{ s.nickname || s.username }}</span><span class="spacer" /><span class="muted small">{{ fmtTime(s.createdAt) }}</span></div>
                <p class="summary-m">{{ s.summaryText || '—' }}</p>
                <div class="ops">
                  <RouterLink :to="'/share/' + s.shareToken" target="_blank" class="btn sm">查看分享</RouterLink>
                  <button type="button" class="btn sm danger" @click="askUnshare(s)">下架</button>
                </div>
              </li>
            </ul>
          </template>
          <nav v-if="shareTotal > 0" class="pager" aria-label="分享分页">
            <button type="button" class="btn" :disabled="sharePage <= 0 || sharesLoading" @click="goSharePage(sharePage - 1)">上一页</button>
            <span class="muted small">{{ sharePage + 1 }} / {{ sharePages }} · 共 {{ shareTotal }} 条</span>
            <button type="button" class="btn" :disabled="sharePage >= sharePages - 1 || sharesLoading" @click="goSharePage(sharePage + 1)">下一页</button>
          </nav>
        </section>
      </section>
    </template>

    <!-- 二次确认 -->
    <Modal :open="!!confirm" :title="confirm?.title ?? ''" variant="sheet" :width="440" @close="!confirming && (confirm = null)">
      <p class="confirm-text">{{ confirm?.text }}</p>
      <template #footer>
        <button type="button" class="btn" :disabled="confirming" @click="confirm = null">取消</button>
        <button type="button" class="btn" :class="confirm?.danger ? 'btn-primary' : 'btn-ink'" :disabled="confirming" @click="runConfirm">{{ confirming ? '处理中…' : confirm?.action }}</button>
      </template>
    </Modal>

    <!-- 重置密码 -->
    <Modal :open="!!pwTarget" title="重置密码" variant="sheet" :width="440" @close="!pwSaving && (pwTarget = null)">
      <form class="stack" @submit.prevent="pwConfirming ? submitReset() : requestReset()">
        <p class="muted">为账号「{{ pwTarget?.nickname }}（{{ pwTarget?.username }}）」设置新密码。</p>
        <div class="field">
          <label for="adm-pw">新密码</label>
          <input id="adm-pw" v-model="pwForm.next" class="input" type="password" autocomplete="new-password" maxlength="64" :placeholder="PASSWORD_HINT" :disabled="pwConfirming" aria-describedby="adm-pw-hint" />
          <p id="adm-pw-hint" class="muted small">{{ PASSWORD_HINT }}</p>
        </div>
        <div class="field">
          <label for="adm-pw2">确认新密码</label>
          <input id="adm-pw2" v-model="pwForm.again" class="input" type="password" autocomplete="new-password" maxlength="64" placeholder="再次输入新密码" :disabled="pwConfirming" />
        </div>
        <p v-if="pwError" class="notice error" role="alert">{{ pwError }}</p>
        <p v-if="pwConfirming" class="notice" role="status">请再次确认：重置后该用户需使用新密码登录。</p>
        <button type="submit" class="sr-only" tabindex="-1">提交</button>
      </form>
      <template #footer>
        <template v-if="!pwConfirming">
          <button type="button" class="btn" @click="pwTarget = null">取消</button>
          <button type="button" class="btn btn-ink" @click="requestReset">下一步</button>
        </template>
        <template v-else>
          <button type="button" class="btn" :disabled="pwSaving" @click="pwConfirming = false">返回修改</button>
          <button type="button" class="btn btn-primary" :disabled="pwSaving" @click="submitReset">{{ pwSaving ? '提交中…' : '确认重置' }}</button>
        </template>
      </template>
    </Modal>
  </div>
</template>
<style scoped>
.admin { display: flex; flex-direction: column; gap: 20px; }
.stack-lg { display: flex; flex-direction: column; gap: 16px; }
.admin-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.admin-head h1 { font-size: 28px; }
.admin-head p { margin: 4px 0 0; }
.denied { max-width: 480px; margin: 8vh auto 0; text-align: center; display: flex; flex-direction: column; align-items: center; gap: 14px; padding: 48px 28px; }
.denied p { margin: 0; }
.big-seal { width: 56px; height: 56px; font-size: 26px; }

.tabs { display: flex; gap: 8px; border-bottom: 1px solid var(--line); overflow-x: auto; scrollbar-width: none; }
.tabs::-webkit-scrollbar { display: none; }
.tab { flex: none; display: inline-flex; align-items: center; gap: 8px; min-height: 46px; padding: 0 20px; border: 1px solid transparent; border-bottom: 0; border-radius: 8px 8px 0 0;
  background: transparent; color: var(--muted); font-family: var(--serif); font-size: 16px; letter-spacing: 0.08em; position: relative; top: 1px; transition: all 0.2s; }
.tab:hover { color: var(--cinnabar); }
.tab[aria-selected="true"] { background: var(--card); border-color: var(--line); color: var(--cinnabar); box-shadow: inset 0 3px 0 var(--cinnabar); }
.tab-glyph { display: inline-grid; place-items: center; width: 22px; height: 22px; border: 1px solid currentColor; border-radius: 3px; font-size: 12px; }

.row.between { justify-content: space-between; }
.row.end { justify-content: flex-end; }
.sec-title { font-size: 19px; }
.sec-title small { font-size: 13px; font-family: var(--sans); font-weight: 400; margin-left: 6px; }

.metrics { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 14px; }
.metric { display: flex; gap: 12px; align-items: flex-start; padding: 18px 16px; }
.metric-glyph { flex: none; width: 34px; height: 34px; display: grid; place-items: center; border-radius: 6px; background: var(--cinnabar-bg); color: var(--cinnabar); font-size: 16px; }
.metric-label { margin: 0; font-size: 13px; color: var(--muted); }
.metric-value { margin: 2px 0 0; font-size: 28px; line-height: 1.2; color: var(--ink); }
.metric-sub { margin: 2px 0 0; font-size: 12px; color: var(--faint); }

.two-col { display: grid; grid-template-columns: 1.1fr 1fr; gap: 16px; }
.legend { display: flex; gap: 16px; font-size: 13px; color: var(--muted); margin-bottom: 10px; }
.legend span { display: inline-flex; align-items: center; gap: 6px; }
.dot { width: 10px; height: 10px; border-radius: 2px; display: inline-block; }
.dot.users, .bar.users { background: var(--gold); }
.dot.reads, .bar.reads { background: var(--cinnabar); }
.chart { display: flex; align-items: flex-end; gap: 8px; height: 230px; padding-top: 18px; border-bottom: 1px solid var(--line-2); }
.chart-col { flex: 1; min-width: 0; height: 100%; display: flex; flex-direction: column; align-items: center; gap: 6px; }
.bars { flex: 1; width: 100%; display: flex; align-items: flex-end; justify-content: center; gap: 4px; }
.bar { width: min(22px, 40%); border-radius: 3px 3px 0 0; position: relative; transition: height 0.4s var(--ease); opacity: 0.9; }
.bar span { position: absolute; top: -17px; left: 50%; transform: translateX(-50%); font-size: 11px; color: var(--muted); }
.chart-date { font-size: 12px; color: var(--muted); white-space: nowrap; }

.topics { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.topics li { display: grid; grid-template-columns: 24px 84px 1fr auto; align-items: center; gap: 10px; font-size: 14px; }
.rank { text-align: center; color: var(--faint); }
.rank.top { color: var(--cinnabar); font-weight: 600; }
.topic-name { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.topic-bar { height: 8px; border-radius: 4px; background: var(--paper-2); overflow: hidden; }
.topic-bar i { display: block; height: 100%; border-radius: 4px; background: linear-gradient(90deg, var(--gold-l), var(--gold)); }
.topic-count { font-variant-numeric: tabular-nums; white-space: nowrap; }
.topic-count small { color: var(--muted); }

.filters { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; padding: 16px 18px; }
.search { position: relative; flex: 1 1 260px; display: flex; align-items: center; }
.search :deep(svg) { position: absolute; left: 12px; color: var(--faint); pointer-events: none; }
.search .input { width: 100%; padding-left: 38px; }
.filters .seg button { min-height: 38px; }

.table-wrap { padding: 0; overflow-x: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 14px; }
.tbl th, .tbl td { padding: 12px 14px; text-align: left; border-bottom: 1px solid var(--line); vertical-align: middle; }
.tbl th { font-weight: 500; color: var(--muted); font-size: 13px; background: var(--paper-2); white-space: nowrap; }
.tbl tbody tr:last-child td { border-bottom: 0; }
.tbl tbody tr:hover td { background: #fdfaf3; }
.ops-h { text-align: right !important; }
.nowrap { white-space: nowrap; }
.summary { max-width: 320px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.summary-m { margin: 0; color: var(--muted); font-size: 14px; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.ops { display: flex; gap: 6px; justify-content: flex-end; align-items: center; flex-wrap: wrap; }
.ops-tip { flex-basis: 100%; text-align: right; }
.btn.sm { min-height: 34px; padding: 0 10px; font-size: 13px; }
.btn.danger { color: var(--cinnabar); border-color: rgba(166, 52, 41, 0.4); }
.btn:disabled { opacity: 0.45; cursor: not-allowed; }
.tag.self { margin-left: 6px; background: var(--gold-bg); color: #8f6a33; }
.tag.admin { background: var(--cinnabar-bg); color: var(--cinnabar); }
.status { display: inline-flex; align-items: center; gap: 5px; font-size: 13px; white-space: nowrap; }
.status::before { content: ""; width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
.status.on { color: var(--jade); }
.status.off { color: var(--cinnabar); }
.link { color: var(--cinnabar); text-decoration: underline; text-underline-offset: 3px; }
.empty { text-align: center; padding: 36px; }
.pager { display: flex; justify-content: center; align-items: center; gap: 12px; }

.cards-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 12px; }
.user-card { display: flex; flex-direction: column; gap: 10px; padding: 16px; }
.uc-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.uc-head .spacer { flex: 1; }
.uc-meta { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 4px 12px; font-size: 13px; }
.uc-meta div { display: flex; gap: 6px; min-width: 0; }
.uc-meta dt { color: var(--muted); flex: none; }
.uc-meta dd { margin: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mobile-cards { display: none; }

.cfg { display: flex; flex-direction: column; gap: 14px; }
.cfg-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 10px 0; border-bottom: 1px dashed var(--line); }
.cfg-label { display: flex; flex-direction: column; }
.cfg-label small { color: var(--muted); font-size: 12px; }
.confirm-text { margin: 0; line-height: 1.8; }

@media (max-width: 1200px) { .metrics { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@media (max-width: 960px) { .two-col { grid-template-columns: 1fr; } }
@media (max-width: 768px) {
  .desktop-table { display: none; }
  .mobile-cards { display: flex; }
  .metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .metric { padding: 14px 12px; }
  .metric-value { font-size: 24px; }
  .tabs { gap: 4px; }
  .tab { flex: 1 0 auto; justify-content: center; padding: 0 12px; font-size: 15px; min-height: 46px; }
  .admin-head h1 { font-size: 24px; }
  .filters { padding: 14px; }
  .filters .seg { flex: 1 1 100%; display: flex; }
  .filters .seg button { min-height: 44px; }
  .filters .btn { flex: 1; min-height: 44px; }
  .input, .textarea, .select { font-size: 16px; }
  .btn.sm { min-height: 44px; padding: 0 14px; font-size: 14px; }
  .pager .btn { min-height: 44px; }
  .ops { justify-content: flex-start; }
  .mobile-cards .ops .btn { flex: 1; }
  .topics li { grid-template-columns: 22px 76px 1fr auto; gap: 8px; }
  .chart { height: 200px; gap: 4px; }
  .bar span { font-size: 10px; }
}
</style>
