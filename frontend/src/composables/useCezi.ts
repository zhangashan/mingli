import { shallowRef } from 'vue'
import { ceziApi, type CeziMeta, type CeziRequest, type CeziResult } from '@/api/cezi'
import { ApiError } from '@/api/http'

const message = (e: unknown) => {
  if (!(e instanceof ApiError)) return '网络异常，请稍后重试'
  const detail = e.errors.map((x) => x.reason).filter(Boolean).join('；')
  return detail && !e.message.includes(detail) ? detail : e.message
}

/** 测字会话：新提交扣次，同一结果内切换专题凭续看凭证免扣。 */
export function useCezi() {
  const meta = shallowRef<CeziMeta | null>(null)
  const metaError = shallowRef('')
  const result = shallowRef<CeziResult | null>(null)
  const busy = shallowRef(false)
  const error = shallowRef('')
  let last: CeziRequest | null = null
  let pass: string | null = null

  async function loadMeta() {
    metaError.value = ''
    try { meta.value = await ceziApi.meta() } catch (e) { metaError.value = message(e) }
  }

  async function run(req: CeziRequest, reuse: boolean) {
    if (busy.value) return false
    busy.value = true
    error.value = ''
    let next: string | null = null
    try {
      const r = await ceziApi.divine(req, reuse ? pass : null, (p) => (next = p))
      last = { ...req, datetime: r.castTime }
      pass = next
      result.value = r
      return true
    } catch (e) {
      error.value = message(e)
      return false
    } finally {
      busy.value = false
    }
  }

  return {
    meta: meta, metaError: metaError, result: result, busy: busy, error: error,
    loadMeta,
    submit: (req: CeziRequest) => run(req, false),
    switchTopic: (topic: string) => (last && topic !== result.value?.topic ? run({ ...last, topic }, true) : Promise.resolve(false)),
  }
}
