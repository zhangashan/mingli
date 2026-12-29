<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { userApi } from '@/api'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Icon from '@/components/ui/Icon.vue'
import Modal from '@/components/ui/Modal.vue'
import MorphButton from '@/components/ui/MorphButton.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useReadingStore } from '@/stores/reading'
import { useUiStore } from '@/stores/ui'
import { PASSWORD_HINT, validatePassword } from '@/utils/password'
import CancelAccount from './CancelAccount.vue'

const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const reading = useReadingStore()
const pwOpen = ref(false)
const oldPw = ref('')
const newPw = ref('')
const leaving = ref(false)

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
  if (leaving.value) return
  leaving.value = true
  await auth.logout()
  reading.reset()
  ui.bump()
  router.push('/')
}
</script>

<template>
  <section class="account-actions" aria-label="账号操作">
    <CloudDivider class="divider" />
    <div class="pair">
      <button type="button" class="btn act pw" @click="pwOpen = true"><Icon name="edit" :size="16" />修改密码</button>
      <button type="button" class="btn act out" :disabled="leaving" @click="logout"><Icon name="logout" :size="16" />退出登录</button>
    </div>
    <CancelAccount v-if="auth.user && auth.user.role !== 'ADMIN'" />

    <Modal :open="pwOpen" title="修改密码" :width="420" @close="pwOpen = false">
      <form class="stack" @submit.prevent>
        <div class="field"><label for="pw-old">原密码</label><input id="pw-old" v-model="oldPw" type="password" class="input" autocomplete="current-password" /></div>
        <div class="field"><label for="pw-new">新密码</label><input id="pw-new" v-model="newPw" type="password" class="input" autocomplete="new-password" maxlength="64" :placeholder="PASSWORD_HINT" aria-describedby="pw-new-hint" /><p id="pw-new-hint" class="hint muted small">{{ PASSWORD_HINT }}</p></div>
      </form>
      <template #footer><MorphButton label="确认修改" :action="changePw" /></template>
    </Modal>
  </section>
</template>

<style scoped>
.account-actions { display: flex; flex-direction: column; align-items: center; gap: 16px; margin-top: 12px; }
.divider { width: min(440px, 100%); }
.pair { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; width: min(360px, 100%); }
.act { min-height: 44px; padding: 0 12px; font-family: var(--serif); font-size: 15px; letter-spacing: 0.08em; }
.pw { border-color: var(--gold-l); background: rgba(243, 234, 216, 0.7); color: var(--ink-3); }
.pw:hover:not(:disabled) { border-color: var(--gold); background: var(--gold-bg); }
.out { border-color: rgba(166, 52, 41, 0.38); background: transparent; color: var(--cinnabar); }
.out:hover:not(:disabled) { border-color: var(--cinnabar); background: var(--cinnabar-bg); }
@media (max-width: 860px) {
  /* 右侧留出悬浮按钮的位置，滚动途中也不会被遮挡 */
  .account-actions { gap: 12px; margin-top: 8px; padding: 0 56px; }
  .divider { width: 100%; }
  .pair { grid-template-columns: minmax(0, 1fr); gap: 10px; width: 100%; max-width: 280px; }
  .pw:hover:not(:disabled) { border-color: var(--gold-l); background: rgba(243, 234, 216, 0.7); }
  .out:hover:not(:disabled) { border-color: rgba(166, 52, 41, 0.38); background: transparent; }
}
</style>
