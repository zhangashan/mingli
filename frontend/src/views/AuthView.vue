<script setup lang="ts">
import { computed, defineAsyncComponent, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, profileApi, readingApi, type AuthResult } from '@/api'
import { session } from '@/api/session'
import ConsentCheck from '@/components/legal/ConsentCheck.vue'
import FooterLinks from '@/components/layout/FooterLinks.vue'
import InviteCodeField from '@/components/quota/InviteCodeField.vue'
import { useQuotaStore } from '@/stores/quota'
import { sanitizeInvite } from '@/utils/quota'
import { toast } from '@/composables/useToast'
import MorphButton from '@/components/ui/MorphButton.vue'
import Taiji from '@/components/ui/Taiji.vue'
import { useAuthStore } from '@/stores/auth'
import { useSiteConfigStore } from '@/stores/siteConfig'
import { useUiStore } from '@/stores/ui'
import { PASSWORD_HINT, validatePassword } from '@/utils/password'
import { safeRedirect } from '@/utils/redirect'
import { isMockMode } from '@/utils/storage'

// 演示账号一键填入仅在开发环境加载，生产构建不包含该组件及其文案
const DemoFill = import.meta.env.DEV ? defineAsyncComponent(() => import('@/components/auth/DemoFill.vue')) : null

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const site = useSiteConfigStore()
const registrationClosed = computed(() => site.loaded && !site.config.registrationEnabled)
const quota = useQuotaStore()
const invitedBy = sanitizeInvite(route.query.invite)
const inviteCode = ref(invitedBy)
const mode = ref<'login' | 'register'>(route.query.mode === 'register' || invitedBy ? 'register' : 'login')
watch(registrationClosed, (closed) => {
  if (closed && mode.value === 'register') mode.value = 'login'
})
const username = ref('')
const password = ref('')
const nickname = ref('')
const phone = ref('')
const PHONE_RE = /^1[3-9]\d{9}$/
const error = ref('')
const agreed = ref(false)
const CONSENT_HINT = '请先阅读并勾选同意《用户协议》和《隐私政策》，再完成注册'
const consent = ref<InstanceType<typeof ConsentCheck>>()
watch(agreed, (v) => { if (v && error.value === CONSENT_HINT) error.value = '' })
const result = ref<AuthResult | null>(null)
const guest = ref<{ profiles: number; records: number } | null>(null)
const btn = ref<InstanceType<typeof MorphButton>>()
const mock = isMockMode()
const next = computed(() => safeRedirect(route.query.redirect, '/profile'))

onMounted(async () => {
  site.load()
  if (auth.isLoggedIn) {
    if (invitedBy) toast('您已登录，邀请链接仅用于新用户注册')
    return router.replace(next.value)
  }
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
  else if (mode.value === 'register' && !phone.value.trim()) error.value = '请填写手机号'
  else if (mode.value === 'register' && !PHONE_RE.test(phone.value.trim())) error.value = '请输入有效的 11 位中国大陆手机号'
  else if (mode.value === 'register' && registrationClosed.value) error.value = '站点暂未开放注册'
  else if (mode.value === 'login' && !password.value) error.value = '请输入密码'
  else if (mode.value === 'register' && validatePassword(password.value)) error.value = validatePassword(password.value)
  else if (mode.value === 'register' && !agreed.value) error.value = CONSENT_HINT
  else error.value = ''
  if (error.value === CONSENT_HINT) consent.value?.focus()
  if (error.value) return false
  try {
    const res = mode.value === 'login' ? await auth.login(u, password.value) : await auth.register(u, password.value, nickname.value.trim(), phone.value.trim(), undefined, inviteCode.value.trim())
    ui.bump()
    window.setTimeout(() => (result.value = res), 500)
    return true
  } catch (e) {
    // 后端返回的错误（如手机号已注册、当前设备已注册过账号）同时显示在表单内
    if (e instanceof ApiError) {
      const detail = e.errors.map((x) => x.reason).filter((x) => x && x !== e.message).join('；')
      error.value = detail ? e.message + '：' + detail : e.message
    } else {
      error.value = '请求失败，请稍后再试'
    }
    return false
  }
}
function fillDemo(account: { username: string; password: string }) {
  if (!import.meta.env.DEV) return
  username.value = account.username
  password.value = account.password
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
          <div v-if="result.inviteApplied === false" class="notice" role="status">账号已注册成功，但本次注册不满足邀请奖励条件（如设备重复），邀请人不会获得奖励次数。</div>
          <div v-if="mode === 'register' && quota.visible && quota.status?.kind === 'USER'" class="notice ok" role="status">您当前有 {{ quota.status.remaining }} 次免费测算。<template v-if="quota.status.inviteReward > 0">邀请好友注册，每人再得 {{ quota.status.inviteReward }} 次。</template></div>
          <button type="button" class="btn btn-primary" @click="router.replace(next)">继续</button>
        </template>
        <form v-else class="stack" @submit.prevent="btn?.run()">
          <h1>{{ mode === 'login' ? '登录知微札记' : '注册账号' }}</h1>
          <div class="notice">
            <span v-if="guest">当前为游客身份，已有 {{ guest.profiles }} 份档案、{{ guest.records }} 条测算记录。登录或注册后将自动归档到账号。</span>
            <span v-else>当前为游客身份。登录后可长期保存命盘档案，并使用收藏与分享。</span>
          </div>
          <p v-if="registrationClosed" class="notice" role="status">站点暂未开放注册，已有账号可直接登录。</p>
          <div class="seg block" role="tablist">
            <button type="button" role="tab" :aria-selected="mode === 'login'" @click="mode = 'login'; error = ''">登录</button>
            <button type="button" role="tab" :aria-selected="mode === 'register'" :disabled="registrationClosed" :title="registrationClosed ? '站点暂未开放注册' : undefined" @click="mode = 'register'; error = ''">注册</button>
          </div>
          <div class="field">
            <label for="au-user">用户名</label>
            <input id="au-user" v-model="username" class="input" autocomplete="username" maxlength="32" placeholder="4–32 位字母、数字或下划线" />
          </div>
          <div v-if="mode === 'register'" class="field">
            <label for="au-nick">昵称（可选）</label>
            <input id="au-nick" v-model="nickname" class="input" maxlength="32" placeholder="默认同用户名" />
          </div>
          <div v-if="mode === 'register'" class="field">
            <label for="au-phone">手机号</label>
            <input id="au-phone" v-model="phone" class="input" type="tel" inputmode="numeric" maxlength="11" autocomplete="tel" placeholder="请输入11位手机号" aria-describedby="au-phone-hint" required />
            <p id="au-phone-hint" class="hint">用于找回密码，请填写本人常用手机号</p>
          </div>
          <div class="field">
            <label for="au-pass">密码</label>
            <input id="au-pass" v-model="password" class="input" type="password" maxlength="64" :autocomplete="mode === 'login' ? 'current-password' : 'new-password'" :placeholder="mode === 'login' ? '请输入密码' : PASSWORD_HINT" :aria-describedby="mode === 'register' ? 'au-pass-hint' : undefined" />
            <p v-if="mode === 'register'" id="au-pass-hint" class="hint">{{ PASSWORD_HINT }}</p>
          </div>
          <InviteCodeField v-if="mode === 'register' && !mock" v-model="inviteCode" />
          <p v-if="mode === 'register' && quota.visible && quota.status?.initialQuota" class="notice ok"><span>注册即得 {{ quota.status.initialQuota }} 次免费测算</span></p>
          <ConsentCheck v-if="mode === 'register'" ref="consent" v-model="agreed" :invalid="error === CONSENT_HINT" />
          <p v-if="error" class="notice error" role="alert">{{ error }}</p>
          <MorphButton ref="btn" :label="mode === 'login' ? '登录' : '注册并登录'" :action="submit" block />
          <button type="submit" class="sr-only" tabindex="-1">提交</button>
          <RouterLink to="/" class="btn btn-ghost">先以游客身份体验</RouterLink>
          <DemoFill v-if="DemoFill && mock && mode === 'login'" @fill="fillDemo" />
        </form>
      </div>
      <footer class="auth-foot muted small"><p>知微札记 · zhiweizj.site · 传统历法与古籍研习笔记</p><FooterLinks new-tab /></footer>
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
.hint { margin: 0; font-size: 12px; color: var(--muted); }
.demo { border: 0; background: none; color: var(--muted); font-size: 13px; min-height: 36px; }
.auth-foot { margin-top: 28px; text-align: center; letter-spacing: 0.06em; }
@media (max-width: 860px) {
  .auth { grid-template-columns: 1fr; }
  .art { display: none; }
  .pane { place-items: start center; padding: 76px 20px 40px; }
  .demo { min-height: 44px; }
}
</style>
