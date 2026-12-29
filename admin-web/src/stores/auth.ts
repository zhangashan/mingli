import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { authApi, type AdminMe } from '@/api/auth'
import { session } from '@/api/session'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(session.accessToken)
  const user = ref<AdminMe | null>(null)
  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => isLoggedIn.value && user.value?.role === 'ADMIN')

  async function fetchMe(): Promise<AdminMe | null> {
    if (!token.value) return null
    user.value = await authApi.me()
    return user.value
  }

  /** 登录并校验管理员角色；非管理员不保留登录态。 */
  async function login(username: string, password: string): Promise<AdminMe> {
    const result = await authApi.login({ username, password })
    session.accessToken = result.accessToken
    token.value = result.accessToken
    try {
      const me = await fetchMe()
      if (!me || me.role !== 'ADMIN') {
        await authApi.logout().catch(() => null)
        clear()
        throw new Error('该账号不是管理员，无法登录管理后台')
      }
      return me
    } catch (e) {
      clear()
      throw e
    }
  }

  function clear() {
    session.accessToken = null
    token.value = null
    user.value = null
  }

  async function logout() {
    try {
      if (session.accessToken || token.value) await authApi.logout().catch(() => null)
    } finally {
      clear()
    }
  }

  return { token, user, isLoggedIn, isAdmin, fetchMe, login, logout, clear }
})
