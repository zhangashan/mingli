import { onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { ApiError, chartApi, type BirthInput, type Chart, type ChartOptions } from '@/api'
import { normalizeBirth, normalizeOptions, validateBirth, validateOptions } from '@/utils/bazi'

export type PreviewStatus = 'idle' | 'loading' | 'ready' | 'error'

const DEBOUNCE_MS = 350

/**
 * 公历 / 农历出生信息填写完整后，防抖调用 POST /charts/calculate 自动换算四柱。
 * 竞态保护：新输入会取消尚未发出的防抖与进行中的请求，并用序号丢弃过期返回。
 * 「直接输入八字」模式不换算（status 保持 idle）。
 */
export function usePillarPreview(birth: Ref<BirthInput>, options: Ref<ChartOptions>) {
  const status = ref<PreviewStatus>('idle')
  const chart = ref<Chart | null>(null)
  const message = ref('')
  /** 参数尚未填全时的温和提示（不是错误） */
  const hint = ref('')

  let seq = 0
  let timer: number | undefined
  let controller: AbortController | null = null

  function cancel() {
    seq++
    window.clearTimeout(timer)
    controller?.abort()
    controller = null
  }

  function incompleteHint(b: BirthInput, o: ChartOptions): string | null {
    if (b.calendarType === 'PILLARS') return null
    if (b.calendarType === 'SOLAR' && !b.solarDate) return '选择公历出生日期后，将自动换算生辰八字'
    if (b.calendarType === 'LUNAR' && !(b.lunarYear && b.lunarMonth && b.lunarDay)) return '选完整农历年、月、日后，将自动换算生辰八字'
    if (!b.hourUnknown && !b.birthTime) return '填写出生时间，或勾选“时辰不详”后，将自动换算生辰八字'
    if (validateBirth(b)) return '填写完整出生信息后，将自动换算生辰八字'
    if (o.trueSolarTime && validateOptions(o)) return '已开启真太阳时，选择出生地后将自动换算生辰八字'
    return null
  }

  function key(): string {
    const b = birth.value
    const o = options.value
    return JSON.stringify([
      b.calendarType, b.gender, b.solarDate, b.lunarYear, b.lunarMonth, b.lunarDay, !!b.lunarLeapMonth,
      b.hourUnknown ? null : b.birthTime, !!b.hourUnknown,
      !!o.trueSolarTime, o.trueSolarTime ? [o.birthplace?.code ?? null, o.birthplace?.longitude ?? null] : null,
    ])
  }

  watch(key, () => {
    cancel()
    const b = normalizeBirth(birth.value)
    const o = normalizeOptions(options.value)
    if (b.calendarType === 'PILLARS') {
      status.value = 'idle'
      chart.value = null
      message.value = ''
      hint.value = ''
      return
    }
    const pending = incompleteHint(b, o)
    if (pending) {
      status.value = 'idle'
      chart.value = null
      message.value = ''
      hint.value = pending
      return
    }
    hint.value = ''
    message.value = ''
    status.value = 'loading'
    chart.value = null
    const mine = seq
    timer = window.setTimeout(async () => {
      if (mine !== seq) return
      controller = new AbortController()
      try {
        const result = await chartApi.calculate({ birth: b, options: o }, { signal: controller.signal, silent: true })
        if (mine !== seq) return
        chart.value = result
        status.value = 'ready'
      } catch (e) {
        if (mine !== seq) return
        if (e instanceof ApiError) message.value = e.errors.length ? e.errors.map((x) => x.reason).join('；') : e.message
        else message.value = '暂时无法换算生辰八字，请稍后再试'
        status.value = 'error'
      }
    }, DEBOUNCE_MS)
  }, { immediate: true })

  onBeforeUnmount(cancel)

  return { status, chart, message, hint }
}
