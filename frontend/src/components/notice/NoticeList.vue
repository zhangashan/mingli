<script setup lang="ts">
import type { AnnouncementBrief } from '@/api/announcements'
import { useAnnouncementStore } from '@/stores/announcements'
import { noticeDate } from '@/utils/announcement'
import NoticePin from './NoticePin.vue'
import NoticeSeal from './NoticeSeal.vue'

defineProps<{ items: AnnouncementBrief[] }>()
const emit = defineEmits<{ pick: [] }>()
const store = useAnnouncementStore()
</script>

<template>
  <p v-if="!items.length" class="none muted small">暂无公告</p>
  <ul v-else class="nlist">
    <li v-for="n in items" :key="n.id">
      <RouterLink :to="'/notices/' + n.id" class="nitem" :class="{ read: store.isRead(n.id) }" @click="emit('pick')">
        <NoticeSeal :type="n.type" />
        <span class="main">
          <span class="title">{{ n.title }}</span>
          <span class="meta"><NoticePin v-if="n.pinned" /><time :datetime="n.publishedAt">{{ noticeDate(n.publishedAt) }}</time></span>
        </span>
        <i v-if="!store.isRead(n.id)" class="dot" role="img" aria-label="未读" />
      </RouterLink>
    </li>
  </ul>
</template>

<style scoped>
.none { padding: 32px 0; text-align: center; }
.nlist { list-style: none; margin: 0; padding: 0; }
li + li { border-top: 1px dashed var(--line); }
.nitem { display: flex; align-items: center; gap: 12px; padding: 11px 16px; transition: background 0.15s; }
.nitem:hover, .nitem:focus-visible { background: rgba(184, 139, 74, 0.1); }
.nitem:focus-visible { outline-offset: -2px; }
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.title { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 14px; font-weight: 500; }
.read .title { color: var(--muted); font-weight: 400; }
.meta { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--muted); }
.dot { flex: none; width: 7px; height: 7px; border-radius: 50%; background: #c0392b; }
</style>
