<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { noteApi, formatTime, type NoteItem } from '@/api/retention'
import { toast } from '@/composables/useToast'
import NoteEditor from './NoteEditor.vue'

const router = useRouter()
const type = ref<'' | 'HISTORY' | 'PROFILE'>('')
const page = ref(1)
const size = 10
const total = ref(0)
const list = ref<NoteItem[]>([])
const loading = ref(true)
const editing = ref<number | null>(null)

async function load() {
  loading.value = true
  try {
    const r = await noteApi.list({ targetType: type.value || undefined, page: page.value, size })
    list.value = r.list
    total.value = r.total
  } catch { list.value = [] } finally { loading.value = false }
}
watch(type, () => { page.value = 1 })
watch([type, page], load)
onMounted(load)
async function remove(id: number) {
  try { await noteApi.remove(id); toast('笔记已删除', 'success'); await load() } catch { /* handled */ }
}
function open(n: NoteItem) {
  if (n.targetType === 'HISTORY' && n.targetExists) router.push('/history/' + n.targetId)
  else if (n.targetType === 'PROFILE') router.push({ path: '/profile', query: { tab: 'profiles' } })
}
const pages = () => Math.max(1, Math.ceil(total.value / size))
</script>

<template>
  <section class="card notes">
    <div class="filters">
      <button type="button" class="chip" :class="{ on: type === '' }" @click="type = ''">全部</button>
      <button type="button" class="chip" :class="{ on: type === 'HISTORY' }" @click="type = 'HISTORY'">测算历史</button>
      <button type="button" class="chip" :class="{ on: type === 'PROFILE' }" @click="type = 'PROFILE'">命盘档案</button>
    </div>
    <p class="muted small">笔记为纯文本，仅自己可见。可在测算历史详情或命盘档案中添加。</p>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="!list.length" class="empty">暂无笔记</p>
    <ul v-else class="items">
      <li v-for="n in list" :key="n.id" class="item">
        <div class="head">
          <span class="kind">{{ n.targetType === 'HISTORY' ? '测算历史' : '命盘档案' }}</span>
          <button type="button" class="link" @click="open(n)">{{ n.targetTitle ?? '（对象已删除）' }}</button>
          <span class="spacer" />
          <span class="muted small">{{ formatTime(n.updatedAt) }}</span>
        </div>
        <NoteEditor v-if="editing === n.id" :target-type="n.targetType" :target-id="n.targetId" compact @saved="editing = null; load()" />
        <p v-else class="content">{{ n.content }}</p>
        <div class="acts">
          <button type="button" class="btn btn-sm" @click="editing = editing === n.id ? null : n.id">{{ editing === n.id ? '收起' : '编辑' }}</button>
          <button type="button" class="btn btn-sm danger" @click="remove(n.id)">删除</button>
        </div>
      </li>
    </ul>
    <div v-if="total > size" class="pager">
      <button type="button" class="btn btn-sm" :disabled="page <= 1" @click="page--">上一页</button>
      <span>{{ page }} / {{ pages() }}</span>
      <button type="button" class="btn btn-sm" :disabled="page >= pages()" @click="page++">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.notes { display: flex; flex-direction: column; gap: 12px; }
.filters { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { min-height: 34px; padding: 0 12px; border: 1px solid var(--line-2); border-radius: 17px; background: var(--card); font-size: 14px; }
.chip.on { background: var(--cinnabar); border-color: var(--cinnabar); color: #fbf3e6; }
.items { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.item { padding: 12px 14px; border: 1px solid var(--line); border-radius: var(--r-s); display: flex; flex-direction: column; gap: 8px; min-width: 0; }
.head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; min-width: 0; }
.head .spacer { flex: 1; }
.kind { font-size: 12px; padding: 1px 8px; border-radius: 10px; background: var(--paper-2); color: var(--cinnabar); }
.link { border: 0; background: none; padding: 0; color: inherit; font: inherit; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
.content { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; }
.acts { display: flex; gap: 8px; justify-content: flex-end; }
.btn-sm { min-height: 32px; padding: 0 10px; font-size: 13px; }
.danger { color: var(--cinnabar); }
.pager { display: flex; align-items: center; justify-content: center; gap: 12px; }
</style>
