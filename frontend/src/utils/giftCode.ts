import { ApiError } from '@/api/http'

/** 后端为防枚举，对不存在、未生效、过期、停用、用完、重复兑换统一返回 40007。 */
export const GIFT_ERROR_CODES: Record<number, string> = {
  40007: '礼品码无效或不可用：可能输入有误、已过期、已用完或您已兑换过，请核对后再试',
  42901: '尝试次数过多，请稍后再试',
}

export function normalizeGiftCode(raw: string): string {
  return raw.replace(/\s+/g, '').toUpperCase()
}

export function giftErrorMessage(e: unknown): string {
  if (!(e instanceof ApiError)) return '兑换失败，请稍后再试'
  const known = GIFT_ERROR_CODES[e.code]
  if (known) return known
  if (e.status === 429) return GIFT_ERROR_CODES[42901]
  if (e.status >= 500 && e.status !== 503) return '兑换暂时失败，请稍后再试'
  return e.errors[0]?.reason || e.message || '兑换失败，请稍后再试'
}
