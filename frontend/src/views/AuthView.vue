<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { profileApi, readingApi, type AuthResult } from '@/api'
import { session } from '@/api/session'
import MorphButton from '@/components/ui/MorphButton.vue'
import Taiji from '@/components/ui/Taiji.vue'
import { useAuthStore } from '@/stores/auth'
import { useUiStore } from '@/stores/ui'
import { isMockMode } from '@/utils/storage'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const mode = ref<'login' | 'register'>(route.query.mode === 'register' ? 'register' : 'login')
const username = ref('')
const password = ref('')
const nickname = ref('')
const error = ref('')
const result = ref<AuthResult | null>(null)
const guest = ref<{ profiles: number; records: number } | null>(null)
const btn = ref<InstanceType<typeof MorphButton>>()
const mock = isMockMode()
const next = computed(() => (typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/') ? route.query.redirect : '/profile'))

onMounted(async () => {
  if (auth.isLoggedIn) return router.replace(next.value)
  if (!session.guestToken) return
  try {
    const [p, r] = await Promise.all([profileApi.list({ size: 1 }), readingApi.list({ size: 1 })])
    guest.value = { profiles: p.total, records: r.total }
  } catch {
    guest.value = null
  }
})

async function submit() {
  const u = username.value.trim()
  if (mode.value === 'register' && !/^[A-Za-z0-9_]{4,32}$/.test(u)) error.value = '用户名需为 4–32 位字母、数字或下划线'
  else if (!u) error.value = '请输入用户名'
  else if (password.value.length < 6 || password.value.length > 64) error.value = '密码需为 6–64 位'
  else error.value = ''
  if (error.value) return false
  const res = mode.value === 'login' ? await auth.login(u, password.value) : await auth.register(u, password.value, nickname.value.trim())
  ui.bump()
  window.setTimeout(() => (result.value = res), 500)
  return true
}
function fillDemo() {
  username.value = 'demo'
  password.value = '123456'
}
</script>

<template>
  <div class="auth">
    <div class="art" aria-hidden="true">
      <Taiji :size="420" bagua class="bg" />
      <div class="quote serif">
        <p>能知衰旺之真机</p>
        <p>其于三命之奥</p>
        <p>思过半矣</p>
      </div>
      <span class="seal solid">滴天髓</span>
    </div>
    <main class="pane">
      <RouterLink to="/" class="back">← 返回首页</RouterLink>
      <div class="box">
        <template v-if="result">
          <span class="seal jade">归档</span>
          <h1>欢迎，{{ result.user.nickname }}</h1>
          <div v-if="result.claimed" class="notice ok" role="status">
            游客数据已归档：{{ result.claimed.claimedProfiles }} 份命盘档案、{{ result.claimed.claimedRecords }} 条测算记录已转入您的账号。
          </div>
          <div v-else class="notice" role="status">本次没有需要归档的游客数据。</div>
          <button type="button" class="btn btn-primary" @click="router.replace(next)">继续</button>
        </template>
        <form v-else class="stack" @submit.prevent="btn?.run()">
          <h1>{{ mode === 'login' ? '登录观象' : '注册账号' }}</h1>
          <div class="notice">
            <span v-if="guest">当前为游客身份，已有 {{ guest.profiles }} 份档案、{{ guest.records }} 条测算记录。登录或注册后将自动归档到账号。</span>
            <span v-else>当前为游客身份。登录后可长期保存命盘档案，并使用收藏与分享。</span>
          </div>
          <div class="seg block" role="tablist">
            <button type="button" role="tab" :aria-selected="mode === 'login'" @click="mode = 'login'; error = ''">登录</button>
            <button type="button" role="tab" :aria-selected="mode === 'register'" @click="mode = 'register'; error = ''">注册</button>
          </div>
          <div class="field">
            <label for="au-user">用户名</label>
            <input id="au-user" v-model="username" class="input" autocomplete="username" maxlength="32" placeholder="4–32 位字母、数字或下划线" />
          </div>
          <div v-if="mode === 'register'" class="field">
            <label for="au-nick">昵称（可选）</label>
            <input id="au-nick" v-model="nickname" class="input" maxlength="32" placeholder="默认同用户名" />
          </div>
          <div class="field">
            <label for="au-pass">密码</label>
            <input id="au-pass" v-model="password" class="input" type="password" maxlength="64" :autocomplete="mode === 'login' ? 'current-password' : 'new-password'" placeholder="6–64 位" />
          </div>
          <p v-if="error" class="notice error" role="alert">{{ error }}</p>
          <MorphButton ref="btn" :label="mode === 'login' ? '登录' : '注册并登录'" :action="submit" block />
          <button type="submit" class="sr-only" tabindex="-1">提交</button>
          <RouterLink to="/" class="btn btn-ghost">先以游客身份体验</RouterLink>
          <button v-if="mock && mode === 'login'" type="button" class="demo" @click="fillDemo">Mock 演示账号：demo / 123456（点击填入）</button>
        </form>
      </div>
    </main>
  </div>
</template>

<style scoped>
.auth { min-height: 100dvh; display: grid; grid-template-columns: 1fr 1fr; }
.art { position: relative; overflow: hidden; background: radial-gradient(circle at 30% 40%, #2a251f, var(--ink) 70%); display: flex; flex-direction: column; justify-content: flex-end; align-items: flex-start; gap: 20px; padding: 60px; }
.bg { position: absolute; top: 50%; left: 50%; margin: -210px 0 0 -210px; color: var(--gold); opacity: 0.12; animation: spin 140s linear infinite; }
.quote { position: relative; color: #e9d8b4; font-size: 26px; line-height: 1.9; letter-spacing: 0.2em; }
.pane { position: relative; display: grid; place-items: center; padding: 40px 24px; }
.back { position: absolute; top: 20px; left: 24px; color: var(--muted); font-size: 14px; padding: 10px 0; }
.box { width: min(400px, 100%); display: flex; flex-direction: column; gap: 16px; }
.box > .seal { align-self: flex-start; }
h1 { font-size: 28px; }
.demo { border: 0; background: none; color: var(--muted); font-size: 13px; min-height: 36px; }
@media (max-width: 860px) {
  .auth { grid-template-columns: 1fr; }
  .art { display: none; }
  .pane { place-items: start center; padding: 76px 20px 40px; }
  .demo { min-height: 44px; }
}
</style>
