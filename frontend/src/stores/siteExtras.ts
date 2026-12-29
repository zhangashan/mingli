import { defineStore } from 'pinia'
import { computed, shallowRef } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import { normalizeExtras, type SiteExtras } from '@/api/site'
import type { Topic, TopicMeta } from '@/api/types'
import { allModulesOn, moduleOfTopic, modulesOfRoute, type ModuleFlags, type ModuleKey } from '@/utils/modules'
import { readStore, removeStore, scopedKey, writeStore } from '@/utils/storage'

const CACHE_KEY = scopedKey('siteExtras')
const CACHE_TTL = 24 * 3600_000
const defaults = (): SiteExtras => ({ contactQrUrl: '', modules: allModulesOn() })

function readCache(): SiteExtras {
  const c = readStore<{ at?: number; value?: unknown } | null>(CACHE_KEY, null)
  return c?.at && Date.now() - c.at < CACHE_TTL ? normalizeExtras(c.value) : defaults()
}

/** 板块开关与联系作者二维码，由 siteConfig store 随 public-config 一并写入。 */
export const useSiteExtrasStore = defineStore('siteExtras', () => {
  const extras = shallowRef<SiteExtras>(readCache())
  /** 当前页面在请求中收到 40306 时临时封闭，离开该页面即清除 */
  const blocked = shallowRef<{ fullPath: string; module: ModuleKey | null } | null>(null)
  const contactOpen = shallowRef(false)

  const modules = computed<ModuleFlags>(() => extras.value.modules)
  const contactQrUrl = computed(() => extras.value.contactQrUrl)

  function accept(next: SiteExtras) {
    extras.value = next
    writeStore(CACHE_KEY, { at: Date.now(), value: next })
  }
  /** 配置获取失败：全部板块开启，不显示联系作者 */
  function fallback() {
    extras.value = defaults()
    removeStore(CACHE_KEY)
  }
  function disableLocally(key: ModuleKey) {
    if (extras.value.modules[key]) extras.value = { ...extras.value, modules: { ...extras.value.modules, [key]: false } }
  }

  const isOn = (key: ModuleKey) => extras.value.modules[key] !== false
  const canVisit = (keys: ModuleKey[]) => !keys.length || keys.some(isOn)
  const canOpen = (to: RouteLocationRaw) => canVisit(modulesOfRoute(to))
  const topicOn = (topic: Topic | string) => isOn(moduleOfTopic(topic))
  const filterTopics = (list: TopicMeta[]) => list.filter((t) => topicOn(t.topic))

  function block(fullPath: string, module: ModuleKey | null) {
    blocked.value = { fullPath, module }
  }
  function unblock() {
    blocked.value = null
  }
  /** 返回使该页面不可用的信息；可用时为 null */
  function closedFor(fullPath: string, keys: ModuleKey[]): { module: ModuleKey | null } | null {
    if (!canVisit(keys)) return { module: keys.length === 1 ? keys[0] : null }
    if (blocked.value?.fullPath === fullPath) return { module: blocked.value.module }
    return null
  }

  /** 首页、档案等通用「去排盘」入口：优先八字，其次穷通、三命 */
  function chartEntry(query: Record<string, string> = {}): RouteLocationRaw | null {
    if (isOn('BAZI')) return { path: '/bazi', query }
    if (isOn('QIONGTONG')) return { path: '/bazi', query: { ...query, topic: 'TIAO_HOU' } }
    if (isOn('SANMING')) return { path: '/bazi', query: { ...query, topic: 'SANMING' } }
    return null
  }

  const openContact = () => { if (contactQrUrl.value) contactOpen.value = true }
  const closeContact = () => { contactOpen.value = false }

  return { modules, contactQrUrl, contactOpen, accept, fallback, disableLocally, isOn, canVisit, canOpen, topicOn, filterTopics, block, unblock, closedFor, chartEntry, openContact, closeContact }
})
