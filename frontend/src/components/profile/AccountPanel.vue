<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { profileApi, userApi, type ChartOptions, type Profile } from '@/api'
import OptionsFields from '@/components/form/OptionsFields.vue'
import Icon from '@/components/ui/Icon.vue'
import Modal from '@/components/ui/Modal.vue'
import MorphButton from '@/components/ui/MorphButton.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useReadingStore } from '@/stores/reading'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useUiStore } from '@/stores/ui'
import { PASSWORD_HINT, validatePassword } from '@/utils/password'
import { GENDER_TEXT, defaultOptions, formatDateTime, normalizeOptions, profilePillarsText, validateOptions } from '@/utils/bazi'
import PillarsText from './PillarsText.vue'

const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const reading = useReadingStore()
const extras = useSiteExtrasStore()
const nickname = ref('')
const prefs = ref<ChartOptions>(defaultOptions())
const picker = ref(false)
const choices = ref<Profile[]>([])
const pwOpen = ref(false)
const defaultFallback = ref('')
const defaultPillars = computed(() => {
  const d = auth.user?.defaultProfile
  if (!d) return ''
  return (d.pillarsText ?? '').trim() || defaultFallback.value
})
watch(() => auth.user?.defaultProfile, async (d) => {
  defaultFallback.value = ''
  if (!d || (d.pillarsText ?? '').trim()) return
  try {
    const detail = await profileApi.get(d.id)
    defaultFallback.value = profilePillarsText(detail) || [detail.chart?.pillars.year, detail.chart?.pillars.month, detail.chart?.pillars.day, detail.chart?.pillars.hour].filter(Boolean).map((x) => x!.ganZhi).join(' ')
  } catch { /* keep placeholder */ }
}, { immediate: true })
const oldPw = ref('')
const newPw = ref('')

watch(() => auth.user, (u) => {
  if (!u) return
  nickname.value = u.nickname
  const p = { ...defaultOptions(), ...u.preferences }
  // 历史偏好若为手填经度（code 为空），默认出生地不再支持，清空后请重新选择省市
  if (p.birthplace && !p.birthplace.code) p.birthplace = null
  prefs.value = p
}, { immediate: true })

async function save() {
  const o = normalizeOptions(prefs.value)
  let err = !nickname.value.trim() ? '请填写昵称' : validateOptions(o)
  if (!err && o.birthplace && !o.birthplace.code) err = '默认出生地请从省市列表中选择'
  if (err) {
    toast(err, 'error')
    return false
  }
  auth.user = await userApi.update({ nickname: nickname.value.trim(), preferences: o })
  toast('个人设置已保存', 'success')
  return true
}
async function openPicker() {
  choices.value = (await profileApi.list({ size: 100 })).list
  picker.value = true
}
async function pick(p: Profile) {
  await profileApi.setDefault(p.id)
  await auth.fetchMe()
  picker.value = false
  ui.bump()
  toast('已更新本人默认命盘', 'success')
}
function createSelf() {
  picker.value = false
  ui.openProfileEditor()
}
async function viewDefault() {
  const d = auth.user?.defaultProfile
  if (!d) return
  const p = await profileApi.get(d.id)
  const r = await reading.start({ profileId: p.id, profileName: p.name, birth: p.birth, options: p.options })
  router.push(r.recordId ? `/report/${r.recordId}` : '/reading/overall')
}
async function changePw() {
  if (!oldPw.value) {
    toast('请填写原密码', 'error')
    return false
  }
  const pwProblem = validatePassword(newPw.value, '新密码')
  if (pwProblem) {
    toast(pwProblem, 'error')
    return false
  }
  await userApi.password({ oldPassword: oldPw.value, newPassword: newPw.value })
  toast('密码已修改', 'success')
  oldPw.value = newPw.value = ''
  window.setTimeout(() => (pwOpen.value = false), 600)
  return true
}
async function logout() {
  await auth.logout()
  reading.reset()
  ui.bump()
  router.push('/')
}
</script>

<template>
  <div class="stack">
    <section v-if="!auth.isLoggedIn" class="card guest">
      <span class="seal gold">游客</span>
      <h2>您正在以游客身份使用</h2>
      <p class="muted">登录或注册后，游客期间的命盘档案与测算记录会自动归档，并可设置本人默认八字、收藏和分享报告。</p>
      <div class="row">
        <RouterLink to="/auth" class="btn btn-primary">登录</RouterLink>
        <RouterLink :to="{ path: '/auth', query: { mode: 'register' } }" class="btn">注册</RouterLink>
      </div>
    </section>
    <template v-else-if="auth.user">
      <p v-if="auth.lastClaim && (auth.lastClaim.claimedProfiles || auth.lastClaim.claimedRecords)" class="notice ok">
        已归档游客数据：{{ auth.lastClaim.claimedProfiles }} 份档案、{{ auth.lastClaim.claimedRecords }} 条记录。
      </p>
      <div class="cols">
        <section class="card me">
          <div class="row">
            <span class="avatar serif">{{ auth.user.nickname.slice(0, 1) }}</span>
            <div><h2>{{ auth.user.nickname }}</h2><p class="muted small">@{{ auth.user.username }} · 注册于 {{ formatDateTime(auth.user.createdAt).slice(0, 10) }}</p></div>
          </div>
          <div class="default">
            <div class="row"><span class="label">本人默认八字</span><span class="spacer" />
              <span v-if="auth.user.defaultProfile" class="seal solid">{{ GENDER_TEXT[auth.user.defaultProfile.gender] }}</span></div>
            <template v-if="auth.user.defaultProfile">
              <PillarsText :text="defaultPillars" large />
              <p class="muted small">{{ auth.user.defaultProfile.name }} · {{ auth.user.defaultProfile.birthText }}</p>
            </template>
            <p v-else class="muted">尚未设置本人默认命盘。</p>
            <div class="row">
              <button v-if="auth.user.defaultProfile && extras.isOn('BAZI')" type="button" class="btn btn-primary" @click="viewDefault">查看命盘</button>
              <button type="button" class="btn" @click="openPicker">{{ auth.user.defaultProfile ? '更换' : '设置默认命盘' }}</button>
            </div>
          </div>
          <div class="row">
            <RouterLink v-if="auth.user.role === 'ADMIN'" to="/admin" class="btn btn-ghost"><Icon name="settings" :size="17" />管理后台</RouterLink>
            <button type="button" class="btn btn-ghost" @click="pwOpen = true">修改密码</button>
            <button type="button" class="btn btn-ghost" @click="logout"><Icon name="logout" :size="17" />退出登录</button>
          </div>
        </section>
        <form class="card stack" @submit.prevent>
          <h2 class="card-title">资料与偏好</h2>
          <div class="field"><label for="me-nick">昵称</label><input id="me-nick" v-model="nickname" class="input" maxlength="32" /></div>
          <OptionsFields v-model="prefs" dictionary-only />
          <MorphButton label="保存设置" :action="save" />
        </form>
      </div>
    </template>

    <Modal :open="picker" title="选择本人默认命盘" variant="sheet" :width="480" @close="picker = false">
      <div class="stack">
        <button v-for="p in choices" :key="p.id" type="button" class="choice" :class="{ on: p.isDefault }" @click="pick(p)">
          <b>{{ p.name }}</b><PillarsText :text="profilePillarsText(p)" />
        </button>
        <p v-if="!choices.length" class="muted">还没有命盘档案。</p>
        <button type="button" class="btn" @click="createSelf"><Icon name="plus" :size="17" />新建命盘</button>
      </div>
    </Modal>
    <Modal :open="pwOpen" title="修改密码" :width="420" @close="pwOpen = false">
      <form class="stack" @submit.prevent>
        <div class="field"><label for="pw-old">原密码</label><input id="pw-old" v-model="oldPw" type="password" class="input" autocomplete="current-password" /></div>
        <div class="field"><label for="pw-new">新密码</label><input id="pw-new" v-model="newPw" type="password" class="input" autocomplete="new-password" maxlength="64" :placeholder="PASSWORD_HINT" aria-describedby="pw-new-hint" /><p id="pw-new-hint" class="hint muted small">{{ PASSWORD_HINT }}</p></div>
      </form>
      <template #footer><MorphButton label="确认修改" :action="changePw" /></template>
    </Modal>
  </div>
</template>

<style scoped>
.guest { display: flex; flex-direction: column; align-items: flex-start; gap: 12px; }
.cols { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; align-items: start; }
.me { display: flex; flex-direction: column; gap: 18px; }
.avatar { width: 52px; height: 52px; display: grid; place-items: center; border-radius: 50%; background: var(--ink-2); color: var(--gold-l); font-size: 22px; }
h2 { font-size: 20px; }
.card-title { margin-bottom: 0; font-size: 18px; }
.default { display: flex; flex-direction: column; gap: 12px; padding: 16px; border: 1px solid var(--line); border-radius: 8px; background: #fbf7ee; }
.choice { display: flex; justify-content: space-between; gap: 12px; min-height: 48px; align-items: center; padding: 8px 14px; border: 1px solid var(--line); border-radius: 8px; background: #fffdf8; }
.choice.on { border-color: var(--cinnabar); }
@media (max-width: 1000px) { .cols { grid-template-columns: minmax(0, 1fr); } }
</style>
