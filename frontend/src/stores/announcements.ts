import { defineStore } from 'pinia'
import { computed, shallowRef } from 'vue'
import { announcementApi, type Announcement, type AnnouncementSummary } from '@/api/announcements'
import { newest } from '@/utils/announcement'
import { readStore, scopedKey, writeStore } from '@/utils/storage'

const READ_KEY = scopedKey('noticeRead')
const POPPED_KEY = scopedKey('noticePopped')
const BANNER_KEY = scopedKey('noticeBannerClosed')
/** 后端单页上限 */
const SCAN_SIZE = 100
const KEEP = 500

function idSet(key: string) {
  const load = () => {
    const v = readStore<unknown>(key, [])
    return new Set(Array.isArray(v) ? v.filter((x): x is number => typeof x === 'number') : [])
  }
  const ids = shallowRef(load())
  return {
    has: (id: number) => ids.value.has(id),
    add(list: number[]) {
      if (list.every((id) => ids.value.has(id))) return
      const merged = [...new Set([...load(), ...ids.value, ...list])].slice(-KEEP)
      ids.value = new Set(merged)
      writeStore(key, merged)
    },
    sync: () => (ids.value = load()),
  }
}

export const useAnnouncementStore = defineStore('announcements', () => {
  /** 铃铛与下拉面板：来自 public-config.announcements */
  const summary = shallowRef<AnnouncementSummary | null>(null)
  /** 弹窗与横幅：来自列表接口，避免被前 3 条挤掉，同时拿到正文 */
  const items = shallowRef<Announcement[]>([])
  const read = idSet(READ_KEY)
  const popped = idSet(POPPED_KEY)
  const closed = idSet(BANNER_KEY)
  /** 每次访问最多弹一次 */
  const popupDone = shallowRef(false)
  let seq = 0

  window.addEventListener('storage', (e) => {
    if (e.key === READ_KEY) read.sync()
    if (e.key === POPPED_KEY) popped.sync()
    if (e.key === BANNER_KEY) closed.sync()
  })

  function accept(next: AnnouncementSummary | null) {
    const mine = ++seq
    summary.value = next
    if (!next || next.activeCount <= 0) {
      items.value = []
      return
    }
    announcementApi.list(1, SCAN_SIZE).then(
      (res) => { if (mine === seq) items.value = res.list },
      () => { if (mine === seq) items.value = [] },
    )
  }

  const available = computed(() => !!summary.value)
  const activeCount = computed(() => summary.value?.activeCount ?? 0)
  const recent = computed(() => summary.value?.latest ?? [])
  const isRead = (id: number) => read.has(id)
  const unreadCount = computed(() => recent.value.filter((a) => !read.has(a.id)).length)
  const markRead = (ids: number[]) => read.add(ids)

  async function markAllRead(extra: number[] = []) {
    read.add([...recent.value.map((a) => a.id), ...items.value.map((a) => a.id), ...extra])
    if (items.value.length && items.value.length >= activeCount.value) return
    try {
      for (let page = 1; page <= KEEP / SCAN_SIZE; page++) {
        const res = await announcementApi.list(page, SCAN_SIZE)
        read.add(res.list.map((a) => a.id))
        if (page * SCAN_SIZE >= res.total) break
      }
    } catch {
      /* 已标记已知的部分 */
    }
  }

  const popup = computed(() => {
    if (popupDone.value) return null
    const top = newest(items.value.filter((a) => a.type === 'IMPORTANT' && a.pinned))
    return top && !popped.has(top.id) && !read.has(top.id) ? top : null
  })
  function closePopup(id: number) {
    popupDone.value = true
    popped.add([id])
    read.add([id])
  }

  // 只提示排在最前的一条，关闭后不接连换出更早的
  const banner = computed(() => {
    const top = items.value.find((a) => a.type === 'MAINTENANCE')
    return top && !closed.has(top.id) ? top : null
  })
  const closeBanner = (id: number) => closed.add([id])

  return { available, activeCount, recent, unreadCount, popup, banner, accept, isRead, markRead, markAllRead, closePopup, closeBanner }
})
