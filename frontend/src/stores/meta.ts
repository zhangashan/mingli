import { defineStore } from 'pinia'
import { ref } from 'vue'
import { metaApi, type Province, type RulesVersion, type Topic, type TopicMeta } from '@/api'
import { TOPICS } from '@/utils/bazi'
import { useSiteConfigStore } from './siteConfig'
import { useSiteExtrasStore } from './siteExtras'

export const useMetaStore = defineStore('meta', () => {
  const topics = ref<TopicMeta[]>(TOPICS)
  const birthplaces = ref<Province[]>([])
  const rules = ref<RulesVersion | null>(null)
  let placesPending: Promise<void> | null = null

  async function loadTopics() {
    try {
      const list = await metaApi.topics()
      const supported = list.filter((t) => TOPICS.some((x) => x.topic === t.topic))
      if (supported.length) {
        // 后端元数据尚未包含的本地专项（如新增的「十年大运」）按本地顺序补入，避免入口缺失
        const merged = [...supported]
        TOPICS.forEach((t, i) => {
          if (merged.some((x) => x.topic === t.topic)) return
          const prev = TOPICS.slice(0, i).map((x) => x.topic).reverse().find((p) => merged.some((x) => x.topic === p))
          const at = prev ? merged.findIndex((x) => x.topic === prev) + 1 : 0
          merged.splice(at, 0, t)
        })
        topics.value = merged
      }
    } catch {
      /* keep defaults */
    }
  }

  function loadBirthplaces() {
    if (birthplaces.value.length) return Promise.resolve()
    placesPending ??= metaApi
      .birthplaces()
      .then((list) => {
        birthplaces.value = list
      })
      .catch(() => undefined)
      .finally(() => {
        placesPending = null
      })
    return placesPending
  }

  async function loadRules() {
    // /meta/rules/version 受八字板块开关控制
    await useSiteConfigStore().load()
    rules.value = useSiteExtrasStore().isOn('BAZI') ? await metaApi.rulesVersion().catch(() => null) : null
  }

  const topicOf = (topic: Topic) => topics.value.find((t) => t.topic === topic) ?? TOPICS.find((t) => t.topic === topic)!

  return { topics, birthplaces, rules, loadTopics, loadBirthplaces, loadRules, topicOf }
})
