<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { profileApi, readingApi, type Profile, type ReadingListItem, type Topic } from '@/api'
import HoldButton from '@/components/ui/HoldButton.vue'
import Icon from '@/components/ui/Icon.vue'
import Loader from '@/components/ui/Loader.vue'
import Modal from '@/components/ui/Modal.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useReadingStore } from '@/stores/reading'
import { useUiStore } from '@/stores/ui'
import { SCHOOL_TEXT, TOPIC_GLYPH, formatDateTime } from '@/utils/bazi'
import FilterBar from './FilterBar.vue'
import Pager from './Pager.vue'
import PillarsText from './PillarsText.vue'

const props = defineProps<{ favoritesOnly?: boolean }>()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()
const ui = useUiStore()
const store = useReadingStore()

const keyword = ref('')
const topic = ref<Topic | ''>('')
const profileId = ref<number | ''>(Number(route.query.profileId) || '')
const from = ref('')
const to = ref('')
const page = ref(1)
const size = 12
const list = ref<ReadingListItem[]>([])
let loadSeq = 0
const total = ref(0)
const loading = ref(true)
const profiles = ref<Profile[]>([])
const more = ref<ReadingListItem | null>(null)

onMounted(() => profileApi.list({ size: 100 }).then((r) => (profiles.value = r.list)).catch(() => undefined))

async function load() {
  if (props.favoritesOnly && !auth.isLoggedIn) {
    loading.value = false
    return
  }
  loading.value = true
  const id = ++loadSeq
  try {
    const res = await readingApi.list({
      topic: topic.value || undefined,
      keyword: search.value || undefined,
      profileId: profileId.value || undefined,
      favorite: props.favoritesOnly ? true : undefined,
      from: from.value || undefined,
      to: to.value || undefined,
      page: page.value,
      size,
    })
    if (id !== loadSeq) return
    list.value = res.list
    total.value = res.total
  } catch {
    if (id === loadSeq) list.value = []
  } finally {
    if (id === loadSeq) loading.value = false
  }
}
// 关键词交给 GET /readings?keyword= 做服务端搜索（跨分页），输入时防抖 350ms
const search = ref('')
let kwTimer: ReturnType<typeof setTimeout> | undefined
watch(keyword, (v) => {
  clearTimeout(kwTimer)
  kwTimer = setTimeout(() => (search.value = v.trim()), 350)
})
onBeforeUnmount(() => clearTimeout(kwTimer))

watch([topic, profileId, from, to, search], () => (page.value = 1))
watch([topic, profileId, from, to, search, page, () => ui.dataVersion], load, { immediate: true })

const chips = computed(() => [
  topic.value && { key: 'topic', label: meta.topicOf(topic.value).name },
  profileId.value && { key: 'profile', label: profiles.value.find((p) => p.id === profileId.value)?.name ?? '指定档案' },
  from.value && { key: 'from', label: '自 ' + from.value },
  to.value && { key: 'to', label: '至 ' + to.value },
].filter(Boolean) as { key: string; label: string }[])
function removeChip(k: string) {
  if (k === 'topic') topic.value = ''
  if (k === 'profile') profileId.value = ''
  if (k === 'from') from.value = ''
  if (k === 'to') to.value = ''
}
function reset() {
  topic.value = ''
  profileId.value = ''
  from.value = ''
  to.value = ''
}
async function toggleFav(r: ReadingListItem) {
  more.value = null
  if (!auth.isLoggedIn) return router.push({ path: '/auth', query: { redirect: route.fullPath } })
  await store.toggleFavorite(r.id, !r.favorite)
  r.favorite = !r.favorite
  if (props.favoritesOnly) load()
}
async function remove(r: ReadingListItem) {
  await readingApi.remove(r.id)
  more.value = null
  if (store.current?.recordId === r.id) store.current = null
  if (store.context) {
    for (const [k, v] of Object.entries(store.context.records)) if (v === r.id) delete store.context.records[k]
  }
  toast('记录已删除')
  load()
}
const chartEntry = computed(() => useSiteExtrasStore().chartEntry())
</script>

<template>
  <div class="stack">
    <div v-if="favoritesOnly && !auth.isLoggedIn" class="card empty">
      <p>登录后可收藏测算报告。</p>
      <RouterLink :to="{ path: '/auth', query: { redirect: '/profile?tab=favorites' } }" class="btn btn-primary">去登录</RouterLink>
    </div>
    <template v-else>
      <FilterBar v-model="keyword" placeholder="搜索专项、档案、八字或摘要" :chips="chips" @remove="removeChip" @reset="reset">
        <div class="field"><label for="rf-topic">专项</label>
          <select id="rf-topic" v-model="topic" class="select"><option value="">全部专项</option>
            <option v-for="t in meta.topics" :key="t.topic" :value="t.topic">{{ t.name }}</option></select></div>
        <div class="field"><label for="rf-profile">命盘档案</label>
          <select id="rf-profile" v-model="profileId" class="select"><option value="">全部档案</option>
            <option v-for="p in profiles" :key="p.id" :value="p.id">{{ p.name }}</option></select></div>
        <div class="grid-2">
          <div class="field"><label for="rf-from">开始日期</label><input id="rf-from" v-model="from" type="date" class="input" /></div>
          <div class="field"><label for="rf-to">结束日期</label><input id="rf-to" v-model="to" type="date" class="input" /></div>
        </div>
      </FilterBar>
      <Loader v-if="loading && !list.length" />
      <div v-else-if="!list.length" class="card empty">
        <p>{{ search || chips.length ? '没有符合条件的记录' : favoritesOnly ? '暂无收藏的报告' : '暂无测算记录' }}</p>
        <RouterLink v-if="chartEntry" :to="chartEntry" class="btn btn-primary">去排盘</RouterLink>
      </div>
      <ul v-else class="cards">
        <li v-for="r in list" :key="r.id" class="card item">
          <RouterLink :to="'/report/' + r.id" class="body">
            <div class="row">
              <span class="glyph serif">{{ TOPIC_GLYPH[r.topic] }}</span>
              <h3>{{ r.topicName }}<template v-if="r.targetYear"> · {{ r.targetYear }}</template></h3>
              <span v-if="r.topic === 'CHILDREN'" class="seal gold">{{ SCHOOL_TEXT[r.childrenSchool] }}</span>
              <span class="spacer" />
              <Icon v-if="r.favorite" name="star" :size="16" filled class="fav" />
            </div>
            <div class="row">
              <PillarsText :text="r.pillarsText" />
              <span class="muted small">{{ r.profileName ?? '临时排盘' }}</span>
            </div>
            <p v-if="r.summaryText" class="sum">{{ r.summaryText }}</p>
          </RouterLink>
          <div class="row foot">
            <span class="muted small">{{ formatDateTime(r.createdAt) }}</span>
            <span class="spacer" />
            <RouterLink :to="'/report/' + r.id" class="btn">查看</RouterLink>
            <button type="button" class="icon-btn" aria-label="更多操作" @click="more = r"><Icon name="more" /></button>
          </div>
        </li>
      </ul>
      <Pager v-model="page" :total="total" :size="size" />
    </template>
    <Modal :open="!!more" :title="more?.topicName ?? ''" variant="sheet" :width="420" @close="more = null">
      <div v-if="more" class="stack">
        <button type="button" class="btn" @click="toggleFav(more)"><Icon name="star" :size="17" />{{ more.favorite ? '取消收藏' : '收藏' }}</button>
        <HoldButton label="长按 1.5 秒删除记录" @confirm="remove(more)" />
      </div>
    </Modal>
  </div>
</template>

<style scoped>
.cards { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 16px; }
.item { display: flex; flex-direction: column; gap: 10px; padding: 18px 20px; }
.body { display: flex; flex-direction: column; gap: 10px; flex: 1; }
.glyph { width: 28px; height: 28px; display: grid; place-items: center; background: var(--ink-2); color: var(--gold-l); border-radius: 4px; font-size: 14px; }
h3 { font-size: 17px; }
.fav { color: var(--gold); }
.sum { color: #5f5548; font-size: 14px; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.foot { border-top: 1px dashed var(--line); padding-top: 10px; }
@media (max-width: 860px) { .cards { grid-template-columns: minmax(0, 1fr); gap: 12px; } .item { padding: 16px; } }
</style>
