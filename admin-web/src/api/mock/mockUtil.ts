/** mock 公共工具：模拟网络延迟、分页、本地持久化（仅 mock 数据，不含任何凭证）。 */
import type { PageData } from '../quota'

export const delay = (ms = 200) => new Promise<void>((resolve) => setTimeout(resolve, ms))

export function paginate<T>(all: T[], page: number, size: number): PageData<T> {
  const p = Math.max(0, page || 0)
  const s = Math.max(1, size || 20)
  return { list: all.slice(p * s, p * s + s), page: p, size: s, total: all.length }
}

export function loadJson<T>(key: string, fallback: () => T): T {
  try {
    const raw = localStorage.getItem(key)
    if (raw) return JSON.parse(raw) as T
  } catch {
    /* ignore */
  }
  return fallback()
}

export function saveJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch {
    /* ignore */
  }
}

export function nowIso(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}+08:00`
}

export function dateStr(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** 简单可复现伪随机 */
export function seeded(seed: number): () => number {
  let s = seed >>> 0
  return () => {
    s = (s * 1664525 + 1013904223) >>> 0
    return s / 0x100000000
  }
}
