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

const MODE_KEY = 'foresight.mode'

export function isMockMode(): boolean {
  const stored = readStore<'mock' | 'live' | null>(MODE_KEY, null)
  if (stored) return stored === 'mock'
  return (import.meta.env.VITE_USE_MOCK ?? 'true') !== 'false'
}

export function switchMode(mock: boolean): void {
  writeStore(MODE_KEY, mock ? 'mock' : 'live')
  window.location.assign('/')
}

/** Session data is namespaced so mock tokens never leak into the live backend. */
export function scopedKey(name: string): string {
  return `foresight.${isMockMode() ? 'mock' : 'live'}.${name}`
}
