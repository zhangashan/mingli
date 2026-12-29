import { ref, shallowRef, watch } from 'vue'
import type { AdminList, AdminQuery } from '@/api/quota'

/** 后台可搜索列表：对外页码从 1 开始（配合 Pager），请求时换成 0 起始。 */
export function useAdminList<T>(fetcher: (q: AdminQuery) => Promise<AdminList<T>>, size = 10) {
  const keyword = shallowRef('')
  const applied = shallowRef('')
  const page = ref(1)
  const items = shallowRef<T[]>([])
  const total = shallowRef(0)
  const loading = shallowRef(true)
  let seq = 0

  async function load() {
    const id = ++seq
    loading.value = true
    try {
      const res = await fetcher({ keyword: applied.value, page: page.value - 1, size })
      if (id === seq) { items.value = res.items; total.value = res.total }
    } catch {
      if (id === seq) { items.value = []; total.value = 0 }
    } finally {
      if (id === seq) loading.value = false
    }
  }
  function search() {
    applied.value = keyword.value.trim()
    if (page.value === 1) void load()
    else page.value = 1
  }
  watch(page, load, { immediate: true })
  return { keyword, page, items, total, loading, size, search, load }
}
