import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { authApi, guestApi, userApi, type AuthResult, type ClaimResult, type UserMe } from '@/api'
import { ApiError } from '@/api/http'
import { session } from '@/api/session'
import { getOrCreateDeviceId } from '@/utils/device'

/** 认领遇到 5xx 或网络错误时重试一次；游客令牌失效等 4xx 不重试。 */
async function claimWithRetry(): Promise<ClaimResult | null> {
  try {
    return await guestApi.claim()
  } catch (e) {
    if (e instanceof ApiError && e.status >= 400 && e.status < 500) return null
    await new Promise((r) => setTimeout(r, 200 + Math.random() * 300))
    return guestApi.claim().catch(() => null)
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(session.accessToken)
  const user = ref<UserMe | null>(null)
  const lastClaim = ref<ClaimResult | null>(null)
  const isLoggedIn = computed(() => !!token.value)

  async function fetchMe(): Promise<UserMe | null> {
    if (!token.value) return null
    user.value = await userApi.me()
    return user.value
  }

  async function finishAuth(result: AuthResult, hadGuest: boolean): Promise<AuthResult> {
    session.accessToken = result.accessToken
    token.value = result.accessToken
    let claimed = result.claimed
    if (hadGuest && !claimed) {
      claimed = await claimWithRetry()
    }
    session.guestToken = null
    lastClaim.value = claimed
    await fetchMe().catch(() => null)
    return { ...result, claimed }
  }

  async function login(username: string, password: string) {
    const hadGuest = !!session.guestToken
    return finishAuth(await authApi.login({ username, password }), hadGuest)
  }

  async function register(username: string, password: string, nickname: string | undefined, phone: string, captchaToken?: string, inviteCode?: string) {
    const hadGuest = !!session.guestToken
    const data = { username, password, nickname: nickname || undefined, phone, deviceId: getOrCreateDeviceId(), captchaToken: captchaToken || undefined, inviteCode: inviteCode || undefined }
    return finishAuth(await authApi.register(data), hadGuest)
  }

  function clear() {
    session.accessToken = null
    token.value = null
    user.value = null
    lastClaim.value = null
  }

  async function logout() {
    // 有本地登录态时先请求后端吊销令牌；接口报错或超时也照常清理本地登录态
    try {
      if (session.accessToken || token.value) await authApi.logout().catch(() => null)
    } finally {
      clear()
    }
  }

  return { token, user, lastClaim, isLoggedIn, fetchMe, login, register, logout, clear }
})
