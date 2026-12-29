import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { setAccountDisabledHandler, setModuleDisabledHandler, setQuotaHandlers, setUnauthorizedHandler } from './api/http'
import { useQuotaStore } from './stores/quota'
import { useSiteConfigStore } from './stores/siteConfig'
import { useSiteExtrasStore } from './stores/siteExtras'
import { MODULE_DISABLED_TEXT, modulesOfPath } from './utils/modules'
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

setAccountDisabledHandler((cancelled) => {
  useAuthStore().clear()
  const current = router.currentRoute.value
  // 已在登录页（如登录时提示账号被封禁）则由表单内错误提示即可，不再重复 toast 或跳转
  if (current.name === 'auth') return
  toast(cancelled ? '该账号已注销' : '账号已被停用或封禁，请联系管理员', 'error')
  router.replace({ path: '/auth', query: { redirect: current.fullPath } })
})

const quota = useQuotaStore()
setQuotaHandlers({ remaining: quota.setRemaining, exhausted: quota.showExhausted })

let lastModuleToast = 0
let lastModuleSync = 0
setModuleDisabledHandler(({ module, url, method, silent }) => {
  const extras = useSiteExtrasStore()
  const cur = router.currentRoute.value
  const needed = modulesOfPath(cur.path, String(cur.query.topic ?? ''))
  if (module) extras.disableLocally(module)
  if (Date.now() - lastModuleSync > 10_000) {
    lastModuleSync = Date.now()
    void useSiteConfigStore().load(true)
  }

  const background = silent && (method === 'GET' || url === '/readings' || url === '/charts/calculate')
  const onSingle = needed.length === 1 && (module === needed[0] || (!module && !background))
  if (onSingle) {
    extras.block(cur.fullPath, module ?? (needed.length === 1 ? needed[0] : null))
    document.title = MODULE_DISABLED_TEXT + ' · 知微札记'
    return
  }
  // 八字测算中附带的三命增强被关闭时，由 reading store 去掉增强自动重试
  if (module === 'SANMING' && url === '/readings') return
  if (background || Date.now() - lastModuleToast < 2000) return
  lastModuleToast = Date.now()
  toast(MODULE_DISABLED_TEXT, 'error')
})

app.mount('#app')
