import { computed, onMounted, shallowRef } from 'vue'
import { liuyaoApi, type LiuyaoVersion } from '@/api'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { useSiteExtrasStore } from '@/stores/siteExtras'

export const fmtCount = (n: number) => n.toLocaleString('en-US')

/** 首页与典籍页共用的六爻规则库统计，取自 /meta/liuyao/version；未取到时为 null */
export function useLiuyaoStats() {
  const version = shallowRef<LiuyaoVersion | null>(null)
  const site = useSiteConfigStore()
  const extras = useSiteExtrasStore()
  onMounted(async () => {
    await site.load()
    if (!extras.isOn('LIUYAO')) return
    liuyaoApi.version().then((v) => { version.value = v }).catch(() => { version.value = null })
  })
  const stats = computed(() => {
    const v = version.value
    if (!v) return null
    const mods = Object.values(v.moduleStats ?? {})
    const sum = (k: 'evaluable' | 'reference') => mods.reduce((s, m) => s + m[k], 0)
    return {
      version: v.ruleSetVersion,
      rules: v.ruleCount,
      citations: v.citationCount,
      documents: v.documentCount,
      hexagrams: v.hexagramCount,
      topics: v.topicCount,
      evaluable: mods.length ? sum('evaluable') : v.evaluatedRuleCount,
      reference: mods.length ? sum('reference') : v.descriptiveRuleCount,
    }
  })
  return { stats }
}
