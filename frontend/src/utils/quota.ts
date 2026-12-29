import { toast } from '@/composables/useToast'

export const formatQuotaTime = (t: string | null | undefined) => (t ? t.slice(0, 16).replace('T', ' ') : '—')
export const signed = (n: number) => (n > 0 ? '+' + n : String(n))

const SYSTEMS: Record<string, string> = { bazi: '八字', hepan: '八字合盘', sanming: '三命通会', meihua: '梅花易数', liuyao: '六爻', xiaoliuren: '小六壬' }
export function readingSystem(ref: string | null): string {
  return SYSTEMS[(ref ?? '').split(':')[0]] ?? ''
}

export function sanitizeInvite(raw: unknown): string {
  return typeof raw === 'string' ? raw.trim().toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 16) : ''
}

export async function copyText(text: string, label: string) {
  try {
    await navigator.clipboard.writeText(text)
    toast(label + '已复制', 'success')
    return
  } catch {
    /* 非 HTTPS 环境下降级 */
  }
  const area = document.createElement('textarea')
  area.value = text
  area.style.position = 'fixed'
  area.style.opacity = '0'
  document.body.appendChild(area)
  area.select()
  let ok = false
  try { ok = document.execCommand('copy') } catch { /* ignore */ }
  area.remove()
  toast(ok ? label + '已复制' : '复制失败，请手动选择复制', ok ? 'success' : 'error')
}
