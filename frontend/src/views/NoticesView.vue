<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { announcementApi, type Announcement } from '@/api/announcements'
import { ApiError } from '@/api/http'
import NoticeBody from '@/components/notice/NoticeBody.vue'
import NoticePin from '@/components/notice/NoticePin.vue'
import NoticeSeal from '@/components/notice/NoticeSeal.vue'
import Pager from '@/components/profile/Pager.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Icon from '@/components/ui/Icon.vue'
import Loader from '@/components/ui/Loader.vue'
import { useAnnouncementStore } from '@/stores/announcements'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { NOTICE_TYPES, noticeDate, noticeTime, oneLine } from '@/utils/announcement'

const SIZE = 6
const route = useRoute()
const router = useRouter()
const store = useAnnouncementStore()
const site = useSiteConfigStore()

const id = computed(() => (typeof route.params.id === 'string' ? route.params.id : ''))
const page = computed({
  get: () => Math.min(100000, Math.max(1, Math.floor(Number(route.query.page)) || 1)),
  set: (p: number) => void router.push({ path: '/notices', query: p > 1 ? { page: p } : {} }),
})
const backTo = computed(() => ({ path: '/notices', query: page.value > 1 ? { page: page.value } : {} }))

const list = shallowRef<Announcement[]>([])
const total = ref(0)
const detail = shallowRef<Announcement | null>(null)
const loading = ref(true)
const error = ref('')
const missing = ref(false)
const hasUnread = computed(() => store.unreadCount > 0 || list.value.some((n) => !store.isRead(n.id)))

let seq = 0
async function load() {
  const mine = ++seq
  loading.value = true
  error.value = ''
  missing.value = false
  detail.value = null
  try {
    if (id.value) {
      if (!/^\d{1,15}$/.test(id.value)) throw new ApiError(40401, '公告不存在')
      const n = await announcementApi.get(Number(id.value))
      if (mine !== seq) return
      detail.value = n
      store.markRead([n.id])
    } else {
      const res = await announcementApi.list(page.value, SIZE)
      if (mine !== seq) return
      const last = Math.max(1, Math.ceil(res.total / SIZE))
      if (page.value > last) {
        void router.replace({ path: '/notices', query: last > 1 ? { page: last } : {} })
        return
      }
      list.value = res.list
      total.value = res.total
      if (!store.available) void site.load(true)
    }
  } catch (e) {
    if (mine !== seq) return
    const err = e instanceof ApiError ? e : null
    missing.value = !!id.value && !!err && (err.code === 40401 || err.code === 40001 || err.status === 404)
    // 摘要里还留着已下线的公告时，顺手刷新
    if (missing.value && store.recent.some((n) => String(n.id) === id.value)) void site.load(true)
    error.value = missing.value ? '该公告已下线' : err?.code === 50301 ? '站点维护中，公告暂时无法查看' : '公告暂时无法加载，请稍后再试'
  } finally {
    if (mine === seq) loading.value = false
  }
}
watch([id, page], () => { if (route.path.startsWith('/notices')) void load() }, { immediate: true })
</script>

<template>
  <div class="page notices">
    <template v-if="id">
      <RouterLink :to="backTo" class="back"><Icon name="chevron" :size="16" class="flip" />返回公告中心</RouterLink>
      <Loader v-if="loading" />
      <section v-else-if="missing" class="card gone">
        <span class="gone-seal" aria-hidden="true">佚</span>
        <h1>{{ error }}</h1>
        <CloudDivider class="gone-line" />
        <p class="muted">此则公告或已撤下、过期，或查无此条。<br />不妨回公告中心，看看其他消息。</p>
        <RouterLink :to="backTo" class="btn btn-primary">返回公告中心</RouterLink>
      </section>
      <div v-else-if="error" class="card empty" role="alert">
        <p>{{ error }}</p>
        <button type="button" class="btn" @click="load">重新加载</button>
      </div>
      <article v-else-if="detail" class="card detail" :class="detail.type">
        <header class="dhead">
          <NoticeSeal :type="detail.type" large />
          <h1>{{ detail.title }}</h1>
          <p class="meta"><NoticePin v-if="detail.pinned" /><span>{{ NOTICE_TYPES[detail.type].label }}</span><span aria-hidden="true">·</span><time :datetime="detail.publishedAt">{{ noticeTime(detail.publishedAt) }}</time></p>
        </header>
        <CloudDivider />
        <NoticeBody :text="detail.content" class="dbody" />
      </article>
    </template>

    <template v-else>
      <header class="lhead">
        <div>
          <h1>公告中心</h1>
          <p class="muted small">{{ total ? '站内消息与维护安排 · 共 ' + total + ' 条' : '站内消息与维护安排' }}</p>
        </div>
        <button v-if="!loading && !error && list.length" type="button" class="btn" :disabled="!hasUnread" @click="store.markAllRead(list.map((n) => n.id))">
          <Icon name="check" :size="16" />全部标为已读
        </button>
      </header>
      <Loader v-if="loading" />
      <div v-else-if="error" class="card empty" role="alert">
        <p>{{ error }}</p>
        <button type="button" class="btn" @click="load">重新加载</button>
      </div>
      <div v-else-if="!list.length" class="card empty"><p>暂无公告</p></div>
      <template v-else>
        <ul class="card rows">
          <li v-for="n in list" :key="n.id">
            <RouterLink :to="{ path: '/notices/' + n.id, query: backTo.query }" class="nrow" :class="{ read: store.isRead(n.id) }">
              <NoticeSeal :type="n.type" />
              <div class="main">
                <div class="line">
                  <NoticePin v-if="n.pinned" />
                  <h2>{{ n.title }}</h2>
                  <i v-if="!store.isRead(n.id)" class="dot" role="img" aria-label="未读" />
                </div>
                <p class="sum">{{ oneLine(n.content).slice(0, 160) }}</p>
              </div>
              <time :datetime="n.publishedAt">{{ noticeDate(n.publishedAt) }}</time>
            </RouterLink>
          </li>
        </ul>
        <Pager v-model="page" :total="total" :size="SIZE" />
      </template>
    </template>
  </div>
</template>

<style scoped>
.notices { max-width: 860px; }
.lhead { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; flex-wrap: wrap; padding-bottom: 14px; border-bottom: 1px solid var(--line-2); }
.lhead h1 { font-size: 24px; letter-spacing: 0.12em; }
.rows { list-style: none; margin: 0; padding: 4px 24px; }
li + li { border-top: 1px dashed var(--line-2); }
.nrow { display: flex; align-items: flex-start; gap: 16px; padding: 18px 0; }
.main { flex: 1; min-width: 0; }
.line { display: flex; align-items: center; gap: 8px; min-height: 26px; }
h2 { font-size: 17px; min-width: 0; overflow-wrap: anywhere; transition: color 0.15s; }
.nrow:hover h2 { color: var(--cinnabar); }
.read h2 { color: var(--muted); font-weight: 500; }
.dot { flex: none; width: 7px; height: 7px; border-radius: 50%; background: #c0392b; }
.sum { margin-top: 4px; color: var(--muted); font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.nrow time { flex: none; line-height: 26px; font-size: 13px; color: var(--muted); font-variant-numeric: tabular-nums; }
.back { align-self: flex-start; display: inline-flex; align-items: center; gap: 4px; min-height: 32px; color: var(--muted); font-size: 14px; }
.back:hover { color: var(--cinnabar); }
.flip { transform: rotate(180deg); }
.gone { display: flex; flex-direction: column; align-items: center; gap: 16px; padding: 64px 24px; text-align: center; }
.gone-seal { display: grid; place-items: center; width: 56px; height: 56px; border: 2px solid var(--gold); border-radius: 4px; color: #9a6f33; font: 600 28px/1 var(--serif); transform: rotate(-4deg); box-shadow: inset 0 0 0 3px var(--card), inset 0 0 0 4px rgba(184, 139, 74, 0.5); }
.gone h1 { font-size: 24px; letter-spacing: 0.12em; }
.gone-line { width: min(260px, 100%); }
.gone p { line-height: 1.9; }
.detail { padding: 40px 56px 48px; border-top: 3px solid var(--jade); }
.detail.IMPORTANT { border-top-color: var(--cinnabar); }
.detail.MAINTENANCE { border-top-color: var(--gold); }
.dhead { display: flex; flex-direction: column; align-items: center; gap: 12px; text-align: center; margin-bottom: 18px; }
.dhead h1 { font-size: 26px; line-height: 1.45; letter-spacing: 0.06em; overflow-wrap: anywhere; }
.meta { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; justify-content: center; font-size: 13px; color: var(--muted); }
.dbody { margin-top: 24px; font-size: 16px; }
@media (max-width: 860px) {
  .lhead h1 { font-size: 20px; }
  .rows { padding: 2px 14px; }
  .nrow { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: 4px 12px; padding: 14px 0; }
  h2 { font-size: 16px; }
  .nrow time { grid-column: 2; font-size: 12px; line-height: 1.5; }
  .back { min-height: 44px; }
  .gone { padding: 44px 18px; }
  .detail { padding: 24px 18px 28px; }
  .dhead h1 { font-size: 21px; }
  .dbody { font-size: 15px; margin-top: 18px; }
}
</style>
