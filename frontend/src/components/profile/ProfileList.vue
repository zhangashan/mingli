<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { profileApi, type CalendarType, type Gender, type Profile, type Relation } from '@/api'
import HoldButton from '@/components/ui/HoldButton.vue'
import Icon from '@/components/ui/Icon.vue'
import Loader from '@/components/ui/Loader.vue'
import Modal from '@/components/ui/Modal.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useReadingStore } from '@/stores/reading'
import { useUiStore } from '@/stores/ui'
import { GENDER_TEXT, RELATION_TEXT, profilePillarsText } from '@/utils/bazi'
import FilterBar from './FilterBar.vue'
import NoteEditor from '@/components/retention/NoteEditor.vue'
import Pager from './Pager.vue'
import PillarsText from './PillarsText.vue'

const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const reading = useReadingStore()
const extras = useSiteExtrasStore()
const CAL: Record<CalendarType, string> = { SOLAR: '公历', LUNAR: '农历', PILLARS: '八字直输' }

const keyword = ref('')
const query = ref('')
const relation = ref<Relation | ''>('')
const gender = ref<Gender | ''>('')
const calendar = ref<CalendarType | ''>('')
const page = ref(1)
const size = 12
const list = ref<Profile[]>([])
const total = ref(0)
const loading = ref(true)
const more = ref<Profile | null>(null)
const busy = ref<number | null>(null)

let t = 0
watch(keyword, (v) => {
  clearTimeout(t)
  t = window.setTimeout(() => {
    query.value = v.trim()
    page.value = 1
  }, 300)
})
onBeforeUnmount(() => clearTimeout(t))

const filtered = computed(() => !!(relation.value || gender.value || calendar.value))
async function load() {
  loading.value = true
  try {
    // The contract only offers keyword search, so extra filters run client-side over up to 100 profiles.
    const res = await profileApi.list({ keyword: query.value || undefined, page: filtered.value ? 1 : page.value, size: filtered.value ? 100 : size })
    list.value = res.list
    total.value = res.total
  } catch {
    list.value = []
  } finally {
    loading.value = false
  }
}
watch([query, page, filtered, () => ui.dataVersion], load, { immediate: true })

const shown = computed(() => list.value.filter((p) => (!relation.value || p.relation === relation.value) && (!gender.value || p.gender === gender.value) && (!calendar.value || p.birth.calendarType === calendar.value)))
const chips = computed(() => [
  relation.value && { key: 'relation', label: RELATION_TEXT[relation.value] },
  gender.value && { key: 'gender', label: GENDER_TEXT[gender.value] },
  calendar.value && { key: 'calendar', label: CAL[calendar.value] },
].filter(Boolean) as { key: string; label: string }[])
function removeChip(k: string) {
  if (k === 'relation') relation.value = ''
  if (k === 'gender') gender.value = ''
  if (k === 'calendar') calendar.value = ''
}
function reset() {
  relation.value = ''
  gender.value = ''
  calendar.value = ''
}

async function run(p: Profile) {
  busy.value = p.id
  try {
    const r = await reading.start({ profileId: p.id, profileName: p.name, birth: p.birth, options: p.options })
    router.push(r.recordId ? `/report/${r.recordId}` : '/reading/overall')
  } finally {
    busy.value = null
  }
}
async function setDefault(p: Profile) {
  more.value = null
  if (!auth.isLoggedIn) return router.push({ path: '/auth', query: { redirect: '/profile?tab=profiles' } })
  await profileApi.setDefault(p.id)
  await auth.fetchMe()
  ui.bump()
  toast('已设为本人默认命盘', 'success')
}
async function remove(p: Profile) {
  await profileApi.remove(p.id)
  more.value = null
  if (p.isDefault) auth.fetchMe().catch(() => null)
  ui.bump()
  toast('档案已删除')
}
function edit(p: Profile) {
  more.value = null
  ui.openProfileEditor({ profile: p })
}
</script>

<template>
  <div class="stack">
    <FilterBar v-model="keyword" placeholder="搜索档案名称或八字" :chips="chips" @remove="removeChip" @reset="reset">
      <div class="field"><span class="label">关系</span>
        <div class="seg block"><button type="button" :aria-pressed="!relation" @click="relation = ''">全部</button>
          <button v-for="(v, k) in RELATION_TEXT" :key="k" type="button" :aria-pressed="relation === k" @click="relation = k">{{ v }}</button></div></div>
      <div class="field"><span class="label">性别</span>
        <div class="seg block"><button type="button" :aria-pressed="!gender" @click="gender = ''">全部</button>
          <button v-for="(v, k) in GENDER_TEXT" :key="k" type="button" :aria-pressed="gender === k" @click="gender = k">{{ v }}</button></div></div>
      <div class="field"><span class="label">输入方式</span>
        <div class="seg block"><button type="button" :aria-pressed="!calendar" @click="calendar = ''">全部</button>
          <button v-for="(v, k) in CAL" :key="k" type="button" :aria-pressed="calendar === k" @click="calendar = k">{{ v }}</button></div></div>
    </FilterBar>

    <Loader v-if="loading && !list.length" />
    <div v-else-if="!shown.length" class="card empty">
      <p>{{ query || filtered ? '没有符合条件的命盘档案' : '还没有命盘档案' }}</p>
      <button type="button" class="btn btn-primary" @click="ui.openProfileEditor()">新建命盘</button>
    </div>
    <ul v-else class="cards">
      <li v-for="p in shown" :key="p.id" class="card item">
        <div class="row">
          <h3>{{ p.name }}</h3>
          <span class="tag">{{ RELATION_TEXT[p.relation] }}</span>
          <span class="tag">{{ GENDER_TEXT[p.gender] }}</span>
          <span class="spacer" />
          <span v-if="p.isDefault" class="seal solid">默认</span>
        </div>
        <PillarsText :text="profilePillarsText(p)" />
        <p class="muted small">{{ p.birthText }}</p>
        <p v-if="p.remark" class="remark small">{{ p.remark }}</p>
        <div class="row ops">
          <button v-if="extras.isOn('BAZI')" type="button" class="btn btn-primary" :disabled="busy === p.id" @click="run(p)">{{ busy === p.id ? '推算中…' : '推算' }}</button>
          <button type="button" class="btn" @click="edit(p)"><Icon name="edit" :size="16" />编辑</button>
          <span class="spacer" />
          <button type="button" class="icon-btn" :aria-label="p.name + ' 更多操作'" @click="more = p"><Icon name="more" /></button>
        </div>
      </li>
    </ul>
    <Pager v-if="!filtered" v-model="page" :total="total" :size="size" />

    <Modal :open="!!more" :title="more?.name ?? ''" variant="sheet" :width="420" @close="more = null">
      <div v-if="more" class="stack">
        <button v-if="!more.isDefault" type="button" class="btn" @click="setDefault(more)">设为本人默认命盘</button>
        <RouterLink :to="{ path: '/profile', query: { tab: 'history', profileId: String(more.id) } }" class="btn" @click="more = null">查看该命盘的测算记录</RouterLink>
        <NoteEditor target-type="PROFILE" :target-id="more.id" compact />
        <HoldButton label="长按 1.5 秒删除档案" @confirm="remove(more)" />
        <p class="muted small">删除档案不会删除已有的测算记录。</p>
      </div>
    </Modal>
  </div>
</template>

<style scoped>
.cards { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 16px; }
.item { display: flex; flex-direction: column; gap: 10px; padding: 18px 20px; }
h3 { font-size: 18px; }
.remark { color: #6b5d4b; background: var(--paper); padding: 6px 10px; border-radius: 6px; }
.ops { margin-top: auto; padding-top: 6px; }
@media (max-width: 860px) { .cards { grid-template-columns: minmax(0, 1fr); gap: 12px; } .item { padding: 16px; } }
</style>
