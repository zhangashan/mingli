import { defineStore } from 'pinia'
import { computed, shallowRef } from 'vue'
import { announcementApi, type Announcement, type AnnouncementSummary } from '@/api/announcements'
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
  /** 排在最前的一条维护公告 */
  const maintenance = shallowRef<Announcement | null>(null)
  /** 最新发布的生效重要公告，不区分是否置顶 */
  const popupCandidate = shallowRef<Announcement | null>(null)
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

  const seen = (id: number) => popped.has(id) || read.has(id)

  function accept(next: AnnouncementSummary | null) {
    const mine = ++seq
    summary.value = next
    if (!next || next.activeCount <= 0) {
      maintenance.value = null
      popupCandidate.value = null
      return
    }
    announcementApi.list(1, 1, 'MAINTENANCE').then(
      (res) => { if (mine === seq) maintenance.value = res.list.find((a) => a.type === 'MAINTENANCE') ?? null },
      () => { if (mine === seq) maintenance.value = null },
    )
    const id = next.latestImportantId
    if (popupDone.value || id === null || seen(id)) {
      popupCandidate.value = null
      return
    }
    if (popupCandidate.value?.id !== id) popupCandidate.value = null
    // 公告已下线（404 / 40401）或取不到详情时不弹
    announcementApi.get(id).then(
      (a) => { if (mine === seq) popupCandidate.value = a.type === 'IMPORTANT' ? a : null },
      () => { if (mine === seq) popupCandidate.value = null },
    )
  }

  const available = computed(() => !!summary.value)
  const activeCount = computed(() => summary.value?.activeCount ?? 0)
  const recent = computed(() => summary.value?.latest ?? [])
  const isRead = (id: number) => read.has(id)
  const recentIds = computed(() => summary.value?.recentIds ?? [])
  const unreadCount = computed(() => recentIds.value.filter((id) => !read.has(id)).length)
  /** 下拉面板之外的未读条数 */
  const hiddenUnread = computed(() => recentIds.value.filter((id) => !read.has(id) && !recent.value.some((a) => a.id === id)).length)
  const inSummary = (id: string) => recent.value.some((a) => String(a.id) === id) || recentIds.value.some((x) => String(x) === id)
  const markRead = (ids: number[]) => read.add(ids)

  async function markAllRead(extra: number[] = []) {
    const known = [...recent.value.map((a) => a.id), ...recentIds.value]
    read.add([...extra, ...known])
    if (extra.length >= activeCount.value) return
    try {
      for (let page = 1; page <= KEEP / SCAN_SIZE; page++) {
        const res = await announcementApi.list(page, SCAN_SIZE)
        read.add(res.list.map((a) => a.id))
        if (page * SCAN_SIZE >= res.total) break
      }
    } catch {
      /* 已标记已知的部分 */
    }
    // 记录超出保留上限被挤掉时补回，确保红点熄灭
    read.add(known)
  }

  const popup = computed(() => {
    if (popupDone.value) return null
    const top = popupCandidate.value
    return top && !seen(top.id) ? top : null
  })
  function closePopup(id: number) {
    popupDone.value = true
    popped.add([id])
    read.add([id])
  }

  // 只提示排在最前的一条，关闭后不接连换出更早的
  const banner = computed(() => {
    const top = maintenance.value
    return top && !closed.has(top.id) ? top : null
  })
  const closeBanner = (id: number) => closed.add([id])

  return { available, activeCount, recent, unreadCount, hiddenUnread, inSummary, popup, banner, accept, isRead, markRead, markAllRead, closePopup, closeBanner }
})
