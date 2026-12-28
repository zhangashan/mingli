import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { DEFAULT_SITE_CONFIG, siteApi } from '@/api/admin'
import type { SitePublicConfig } from '@/api/types'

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

  /** 静默加载公开配置：任何失败都按默认（全关 / 正常）兜底，绝不提示或阻塞页面。 */
  function load(force = false): Promise<void> {
    if (pending) return pending
    if (loaded.value && !force) return Promise.resolve()
    pending = siteApi
      .publicConfig()
      .then((c) => {
        config.value = c
      })
      .catch(() => {
        if (!loaded.value) config.value = { ...DEFAULT_SITE_CONFIG }
      })
      .finally(() => {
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

  return { config, loaded, load, apply, announcementVisible, dismissAnnouncement }
})
