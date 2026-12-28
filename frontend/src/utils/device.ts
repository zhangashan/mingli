const DEVICE_KEY = 'foresight_device_id'
const COOKIE_MAX_AGE = 315360000 // 10 年

function newId(): string {
  try {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  } catch {
    /* fall through */
  }
  const bytes = new Uint8Array(16)
  try {
    crypto.getRandomValues(bytes)
  } catch {
    for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256)
  }
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
  return hex.slice(0, 8) + '-' + hex.slice(8, 12) + '-' + hex.slice(12, 16) + '-' + hex.slice(16, 20) + '-' + hex.slice(20)
}

function readLocal(): string | null {
  try {
    return localStorage.getItem(DEVICE_KEY)
  } catch {
    return null
  }
}

function writeLocal(id: string): void {
  try {
    localStorage.setItem(DEVICE_KEY, id)
  } catch {
    /* storage unavailable */
  }
}

function readCookie(): string | null {
  try {
    for (const part of document.cookie.split(';')) {
      const idx = part.indexOf('=')
      if (idx < 0) continue
      if (part.slice(0, idx).trim() === DEVICE_KEY) return decodeURIComponent(part.slice(idx + 1).trim())
    }
  } catch {
    /* ignore */
  }
  return null
}

function writeCookie(id: string): void {
  try {
    const secure = typeof location !== 'undefined' && location.protocol === 'https:' ? '; Secure' : ''
    document.cookie = DEVICE_KEY + '=' + encodeURIComponent(id) + '; max-age=' + COOKIE_MAX_AGE + '; path=/; SameSite=Lax' + secure
  } catch {
    /* ignore */
  }
}

const valid = (v: string | null): v is string => !!v && v.length >= 16 && v.length <= 128

/**
 * 返回本设备持久化的设备标识。同时保存在 localStorage 和长期 Cookie 中，
 * 其中一处被清除时从另一处恢复，并回写两处。
 */
export function getOrCreateDeviceId(): string {
  const local = readLocal()
  const cookie = readCookie()
  let id = valid(local) ? local : valid(cookie) ? cookie : null
  if (!id) id = newId()
  if (local !== id) writeLocal(id)
  if (cookie !== id) writeCookie(id)
  return id
}
