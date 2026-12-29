import { defineStore } from 'pinia'
import { computed, shallowRef } from 'vue'
import type { QuotaOwner } from '@/api/http'
import { quotaApi, type QuotaStatus } from '@/api/quota'

export const useQuotaStore = defineStore('quota', () => {
  const status = shallowRef<QuotaStatus | null>(null)
  const exhausted = shallowRef<QuotaOwner | null>(null)
  const visible = computed(() => !!status.value?.enabled)
  let seq = 0
  let loadedAt = 0

  async function refresh() {
    const id = ++seq
    loadedAt = Date.now()
    try {
      const next = await quotaApi.status()
      if (id === seq) status.value = next
    } catch {
      // 维护中或后端不可用时保留原值，不影响其他功能
      if (id === seq) loadedAt = 0
    }
  }
  /** 登录身份变化时清空并重新获取 */
  function reload() {
    status.value = null
    exhausted.value = null
    return refresh()
  }
  function refreshIfStale(maxAgeMs = 60_000) {
    if (Date.now() - loadedAt > maxAgeMs) void refresh()
  }
  function setRemaining(remaining: number) {
    if (!status.value) {
      void refresh()
      return
    }
    seq++
    status.value = { ...status.value, remaining }
  }
  function showExhausted(owner: QuotaOwner) {
    if (status.value?.kind === owner) setRemaining(0)
    exhausted.value = owner
  }
  const dismiss = () => (exhausted.value = null)

  return { status, exhausted, visible, refresh, reload, refreshIfStale, setRemaining, showExhausted, dismiss }
})
