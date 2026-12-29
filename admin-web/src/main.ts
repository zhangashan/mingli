import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElMessage } from 'element-plus'
// 函数式组件的样式（模板组件样式由按需引入插件自动附带）
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/loading/style/css'
import App from './App.vue'
import router from './router'
import { setAccountDisabledHandler, setUnauthorizedHandler } from './api/http'
import { useAuthStore } from './stores/auth'
import './styles/main.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)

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
