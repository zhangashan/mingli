import { computed, inject, provide, shallowRef, watch, type InjectionKey, type Ref } from 'vue'
import type { LiuyaoBoardSide, LiuyaoConclusion, LiuyaoReference, LiuyaoResult, LiuyaoSystemConflict } from '@/api'
import { boardSideOf } from './liuyao'

export interface BoardFocus { ruleId: string; title: string; side: LiuyaoBoardSide; positions: number[]; anchor: HTMLElement | null }

interface ReadingFocus {
  focus: Readonly<Ref<BoardFocus | null>>
  hasChanged: Readonly<Ref<boolean>>
  ruleTitles: Readonly<Ref<Map<string, string>>>
  conflicts: Readonly<Ref<Map<string, LiuyaoSystemConflict>>>
  changedLines: Readonly<Ref<number[]>>
  locate: (c: LiuyaoConclusion, anchor: HTMLElement | null) => void
  clear: (back?: boolean) => void
}
const KEY: InjectionKey<ReadingFocus> = Symbol('liuyaoReadingFocus')

/** 条文与排盘之间的爻位定位，以及同一结果内的条文索引 */
export function provideReadingFocus(result: Ref<LiuyaoResult | null>, reference: Ref<LiuyaoReference | null>) {
  const focus = shallowRef<BoardFocus | null>(null)
  watch(result, () => { focus.value = null })
  const ruleTitles = computed(() => {
    const m = new Map<string, string>()
    for (const c of reference.value?.methodNotes ?? []) m.set(c.ruleId, c.title)
    for (const list of Object.values(result.value?.sections ?? {})) for (const c of list as LiuyaoConclusion[]) m.set(c.ruleId, c.title)
    return m
  })
  const api: ReadingFocus = {
    focus,
    hasChanged: computed(() => Boolean(result.value?.bianGua)),
    changedLines: computed(() => [...(result.value?.bianGua?.yaos ?? [])].sort((a, b) => b.position - a.position).map((y) => y.yinYangValue)),
    ruleTitles,
    conflicts: computed(() => new Map((reference.value?.conflicts ?? []).map((x) => [x.point, x]))),
    locate(c, anchor) {
      focus.value = { ruleId: c.ruleId, title: c.title, side: boardSideOf(c), positions: c.positions, anchor }
    },
    clear(back) {
      const anchor = focus.value?.anchor
      focus.value = null
      if (back && anchor?.isConnected) {
        anchor.scrollIntoView({ block: 'center' })
        anchor.focus({ preventScroll: true })
      }
    },
  }
  provide(KEY, api)
  return api
}

export const useReadingFocus = () => inject(KEY, null)
