import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import { setAccountDisabledHandler, setUnauthorizedHandler } from './api/http'
import { useAuthStore } from './stores/auth'
import { ElMessage } from 'element-plus'
import './styles/main.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })

function toLogin(extra: Record<string, string> = {}) {
  useAuthStore().clear()
  const current = router.currentRoute.value
  if (current.name === 'login') return
  router.replace({ path: '/login', query: { redirect: current.fullPath, ...extra } })
}

setUnauthorizedHandler(() => toLogin())
setAccountDisabledHandler(() => {
  const onLogin = router.currentRoute.value.name === 'login'
  toLogin()
  if (!onLogin) ElMessage.error('账号已被停用或封禁，请联系管理员')
})

app.mount('#app')
