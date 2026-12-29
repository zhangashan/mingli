<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { favoriteApi, formatTime, type FavoriteItem, type FavoriteKind } from '@/api/retention'
import { toast } from '@/composables/useToast'

const kind = ref<FavoriteKind | ''>('')
const page = ref(1)
const size = 10
const total = ref(0)
const list = ref<FavoriteItem[]>([])
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const r = await favoriteApi.list({ kind: kind.value || undefined, page: page.value, size })
    list.value = r.list
    total.value = r.total
  } catch { list.value = [] } finally { loading.value = false }
}
watch(kind, () => { page.value = 1 })
watch([kind, page], load)
onMounted(load)
async function remove(id: number) {
  try {
    await favoriteApi.remove(id)
    toast('已取消收藏', 'success')
    if (list.value.length === 1 && page.value > 1) page.value--
    else await load()
  } catch { /* handled */ }
}
const pages = () => Math.max(1, Math.ceil(total.value / size))
</script>

<template>
  <section class="card favs">
    <div class="filters">
      <button type="button" class="chip" :class="{ on: kind === '' }" @click="kind = ''">全部</button>
      <button type="button" class="chip" :class="{ on: kind === 'CONCLUSION' }" @click="kind = 'CONCLUSION'">结论</button>
      <button type="button" class="chip" :class="{ on: kind === 'CLASSIC' }" @click="kind = 'CLASSIC'">古籍原文</button>
    </div>
    <p class="muted small">在报告的结论或典籍依据旁点「收藏」，即可在这里查看。</p>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="!list.length" class="empty">暂无收藏</p>
    <ul v-else class="items">
      <li v-for="f in list" :key="f.id" class="item" :class="{ classic: f.kind === 'CLASSIC' }">
        <div class="head">
          <span class="kind">{{ f.kind === 'CLASSIC' ? '古籍原文' : '结论' }}</span>
          <b v-if="f.title">{{ f.title }}</b>
          <span class="spacer" />
          <button type="button" class="btn btn-sm" @click="remove(f.id)">取消收藏</button>
        </div>
        <p class="content">{{ f.content }}</p>
        <p class="muted small"><span v-if="f.sourceLabel">{{ f.sourceLabel }} · </span>{{ formatTime(f.createdAt) }}</p>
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
.favs { display: flex; flex-direction: column; gap: 12px; }
.filters { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { min-height: 34px; padding: 0 12px; border: 1px solid var(--line-2); border-radius: 17px; background: var(--card); font-size: 14px; }
.chip.on { background: var(--cinnabar); border-color: var(--cinnabar); color: #fbf3e6; }
.items { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.item { padding: 12px 14px; border: 1px solid var(--line); border-radius: var(--r-s); display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.item.classic { background: #f8f2e4; border-color: #dccdb0; }
.head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.head .spacer { flex: 1; }
.kind { font-size: 12px; padding: 1px 8px; border-radius: 10px; background: var(--paper-2); color: var(--cinnabar); }
.content { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; }
.classic .content { font-family: var(--serif); font-size: 16px; }
.btn-sm { min-height: 32px; padding: 0 10px; font-size: 13px; }
.pager { display: flex; align-items: center; justify-content: center; gap: 12px; }
</style>
