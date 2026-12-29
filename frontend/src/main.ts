import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { setAccountDisabledHandler, setQuotaHandlers, setUnauthorizedHandler } from './api/http'
import { useQuotaStore } from './stores/quota'
import { toast } from './composables/useToast'
import { useAuthStore } from './stores/auth'
import './styles/main.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)

setUnauthorizedHandler(() => {
  useAuthStore().clear()
  const current = router.currentRoute.value
  if (current.name !== 'auth') router.push({ path: '/auth', query: { redirect: current.fullPath } })
})

setAccountDisabledHandler(() => {
  useAuthStore().clear()
  const current = router.currentRoute.value
  // 已在登录页（如登录时提示账号被封禁）则由表单内错误提示即可，不再重复 toast 或跳转
  if (current.name === 'auth') return
  toast('账号已被停用或封禁，请联系管理员', 'error')
  router.replace({ path: '/auth', query: { redirect: current.fullPath } })
})

const quota = useQuotaStore()
setQuotaHandlers({ remaining: quota.setRemaining, exhausted: quota.showExhausted })

app.mount('#app')
