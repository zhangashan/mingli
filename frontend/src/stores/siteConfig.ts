import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { DEFAULT_SITE_CONFIG, siteApi } from '@/api/admin'
import type { SitePublicConfig } from '@/api/types'
import { useSiteExtrasStore } from './siteExtras'

const CONFIG_TIMEOUT = 3000
const STALE_MS = 5 * 60_000

function textHash(text: string): string {
  let h = 5381
  for (let i = 0; i < text.length; i++) h = ((h << 5) + h + text.charCodeAt(i)) | 0
  return (h >>> 0).toString(36)
}

const DISMISS_KEY = 'foresight.announcement.dismissed'

function readDismissed(): string {
  try {
    return sessionStorage.getItem(DISMISS_KEY) ?? ''
  } catch {
    return ''
  }
}

export const useSiteConfigStore = defineStore('siteConfig', () => {
  const config = ref<SitePublicConfig>({ ...DEFAULT_SITE_CONFIG })
  const loaded = ref(false)
  const dismissedHash = ref(readDismissed())
  let pending: Promise<void> | null = null
  let loadedAt = 0
  const extras = useSiteExtrasStore()

  /** 静默加载公开配置：任何失败都按默认（全关 / 正常）兜底，绝不提示或阻塞页面。 */
  function load(force = false): Promise<void> {
    if (pending) return pending
    if (loaded.value && !force) return Promise.resolve()
    pending = siteApi
      .publicConfigWithExtras(CONFIG_TIMEOUT)
      .then((c) => {
        config.value = c.config
        extras.accept(c.extras)
      })
      .catch(() => {
        if (!loaded.value) config.value = { ...DEFAULT_SITE_CONFIG }
        extras.fallback()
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

  const announcementVisible = computed(
    () =>
      config.value.announcementEnabled &&
      !!config.value.announcementText.trim() &&
      dismissedHash.value !== textHash(config.value.announcementText),
  )

  function dismissAnnouncement() {
    dismissedHash.value = textHash(config.value.announcementText)
    try {
      sessionStorage.setItem(DISMISS_KEY, dismissedHash.value)
    } catch {
      /* ignore */
    }
  }

  function refreshIfStale() {
    if (loaded.value && Date.now() - loadedAt > STALE_MS) void load(true)
  }

  return { config, loaded, load, refreshIfStale, apply, announcementVisible, dismissAnnouncement }
})
