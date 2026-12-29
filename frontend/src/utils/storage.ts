export function readStore<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key)
    return raw === null ? fallback : (JSON.parse(raw) as T)
  } catch {
    return fallback
  }
}

export function writeStore(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch {
    /* storage unavailable or full */
  }
}

export function removeStore(key: string): void {
  try {
    localStorage.removeItem(key)
  } catch {
    /* ignore */
  }
}

/** 仅开发环境显式设置 VITE_USE_MOCK=true 时启用；生产构建恒为 false。 */
const MOCK_ENABLED = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK === 'true'

export function isMockMode(): boolean {
  return MOCK_ENABLED
}

/** Session data is namespaced so mock tokens never leak into the live backend. */
export function scopedKey(name: string): string {
  return import.meta.env.DEV && MOCK_ENABLED ? `foresight.mock.${name}` : `foresight.live.${name}`
}
