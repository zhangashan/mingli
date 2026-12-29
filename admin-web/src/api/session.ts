// 后台独立的登录态存储键，避免与同域下的用户站登录态互相覆盖
const JWT = 'zhiwei.admin.accessToken'

export const session = {
  get accessToken(): string | null {
    try {
      const raw = localStorage.getItem(JWT)
      return raw ? (JSON.parse(raw) as string) : null
    } catch {
      return null
    }
  },
  set accessToken(value: string | null) {
    try {
      if (value) localStorage.setItem(JWT, JSON.stringify(value))
      else localStorage.removeItem(JWT)
    } catch {
      /* storage unavailable */
    }
  },
}
