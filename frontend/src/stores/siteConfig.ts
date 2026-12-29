import { defineStore } from 'pinia'
import { ref } from 'vue'
import { DEFAULT_SITE_CONFIG, siteApi } from '@/api/admin'
import type { SitePublicConfig } from '@/api/types'
import { useAnnouncementStore } from './announcements'
import { useSiteExtrasStore } from './siteExtras'

const CONFIG_TIMEOUT = 3000
const STALE_MS = 5 * 60_000

export const useSiteConfigStore = defineStore('siteConfig', () => {
  const config = ref<SitePublicConfig>({ ...DEFAULT_SITE_CONFIG })
  const loaded = ref(false)
  let pending: Promise<void> | null = null
  let loadedAt = 0
  const extras = useSiteExtrasStore()
  const notices = useAnnouncementStore()

  /** 静默加载公开配置：任何失败都按默认（全关 / 正常）兜底，绝不提示或阻塞页面。 */
  function load(force = false): Promise<void> {
    if (pending) return pending
    if (loaded.value && !force) return Promise.resolve()
    pending = siteApi
      .publicConfigWithExtras(CONFIG_TIMEOUT)
      .then((c) => {
        config.value = c.config
        extras.accept(c.extras)
        notices.accept(c.announcements)
      })
      .catch(() => {
        if (!loaded.value) config.value = { ...DEFAULT_SITE_CONFIG }
        extras.fallback()
        notices.accept(null)
      })
      .finally(() => {
        loadedAt = Date.now()
        loaded.value = true
        pending = null
      })
    return pending
  }

  /** 管理后台保存配置后同步，横幅即时生效。 */
  function apply(next: SitePublicConfig) {
    config.value = { ...next }
    loaded.value = true
  }

  function refreshIfStale() {
    if (loaded.value && Date.now() - loadedAt > STALE_MS) void load(true)
  }

  return { config, loaded, load, refreshIfStale, apply }
})
