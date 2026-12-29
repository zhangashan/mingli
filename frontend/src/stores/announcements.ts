import { defineStore } from 'pinia'
import { computed, shallowRef } from 'vue'
import { announcementApi, type Announcement, type AnnouncementBrief, type AnnouncementSummary } from '@/api/announcements'
import { newest } from '@/utils/announcement'
import { readStore, scopedKey, writeStore } from '@/utils/storage'

const READ_KEY = scopedKey('noticeRead')
const POPPED_KEY = scopedKey('noticePopped')
const BANNER_KEY = scopedKey('noticeBannerClosed')
/** 后端单页上限 */
const SCAN_SIZE = 100
/** 与公告中心一致的首页条数 */
const FIRST_PAGE_SIZE = 6
/** 公开列表不支持按 type 筛选，弹窗最多向后查到 500 条 */
const MAX_SCAN_PAGES = 5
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
  /** 横幅：来自列表接口，避免被前 3 条挤掉 */
  const items = shallowRef<Announcement[]>([])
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

  async function loadPopup(next: AnnouncementSummary, mine: number, bannerReq: Promise<{ list: Announcement[]; total: number }>) {
    const full = new Map<number, Announcement>()
    let best: AnnouncementBrief | null = null
    let seen: AnnouncementBrief[] = []

    // 列表先置顶、再按发布时间倒序。进入非置顶部分后，若最后一条已不比当前候选新，后面不可能有更新的重要公告
    function settled(list: AnnouncementBrief[], complete: boolean) {
      for (const a of list) {
        if ('content' in a) full.set(a.id, a as Announcement)
        if (a.type === 'IMPORTANT') best = best ? newest<AnnouncementBrief>([best, a]) : a
      }
      seen = list
      if (complete) return true
      const last = seen[seen.length - 1]
      if (!last || last.pinned || !best) return false
      return newest<AnnouncementBrief>([best, last]) === best
    }

    try {
      // 1. public-config；2. 列表第一页；3. 继续向后翻页，直到确定最新的一条或达到上限
      let done = settled(next.latest, next.latest.length >= next.activeCount)
      if (!done) {
        const first = await announcementApi.list(1, FIRST_PAGE_SIZE)
        if (mine !== seq || popupDone.value) return
        done = settled(first.list, !first.list.length || FIRST_PAGE_SIZE >= first.total)
      }
      for (let page = 1; !done && page <= MAX_SCAN_PAGES; page++) {
        const res = page === 1 ? await bannerReq : await announcementApi.list(page, SCAN_SIZE)
        if (mine !== seq || popupDone.value) return
        done = settled(res.list, !res.list.length || page * SCAN_SIZE >= res.total)
      }
      if (mine !== seq || popupDone.value) return
      const top = best as AnnouncementBrief | null
      if (!top || popped.has(top.id) || read.has(top.id)) {
        popupCandidate.value = top ? full.get(top.id) ?? null : null
        return
      }
      const detail = full.get(top.id) ?? (await announcementApi.get(top.id))
      if (mine === seq) popupCandidate.value = detail.type === 'IMPORTANT' ? detail : null
    } catch {
      if (mine === seq) popupCandidate.value = null
    }
  }

  function accept(next: AnnouncementSummary | null) {
    const mine = ++seq
    summary.value = next
    if (!next || next.activeCount <= 0) {
      items.value = []
      popupCandidate.value = null
      return
    }
    const bannerReq = announcementApi.list(1, SCAN_SIZE)
    bannerReq.then(
      (res) => { if (mine === seq) items.value = res.list },
      () => { if (mine === seq) items.value = [] },
    )
    if (!popupDone.value) void loadPopup(next, mine, bannerReq)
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
    const top = popupCandidate.value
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
