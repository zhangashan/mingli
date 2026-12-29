<script setup lang="ts">
import { shallowRef, useTemplateRef, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError, userApi } from '@/api'
import Modal from '@/components/ui/Modal.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useReadingStore } from '@/stores/reading'
import { useUiStore } from '@/stores/ui'
import { validateCurrentPassword } from '@/utils/password'
import { safeRedirect } from '@/utils/redirect'

const router = useRouter()
const auth = useAuthStore()
const reading = useReadingStore()
const ui = useUiStore()

const CONSEQUENCES = ['账号将被立即停用，无法再次登录，您也无法查看其中的档案与记录。', '剩余使用次数全部作废。', '原手机号和本设备不能再次注册新账号。', '注销后账号标记为已注销，相关数据继续保存，管理人员可查看，保存期限为长期保存。']
const CONFIRM_WORD = '确认注销'

const step = shallowRef<'closed' | 'verify' | 'confirm'>('closed')
const password = shallowRef('')
const reason = shallowRef('')
const typed = shallowRef('')
const error = shallowRef('')
const busy = shallowRef(false)
const pwInput = useTemplateRef<HTMLInputElement>('pwInput')

function reset() {
  password.value = reason.value = typed.value = error.value = ''
}
function start() {
  reset()
  step.value = 'verify'
}
function close() {
  if (busy.value) return
  step.value = 'closed'
  reset()
}
watch([password, typed], () => (error.value = ''))

function next() {
  error.value = validateCurrentPassword(password.value)
  if (error.value) return pwInput.value?.focus()
  typed.value = ''
  step.value = 'confirm'
}

function describe(e: unknown): string {
  if (!(e instanceof ApiError)) return '注销失败，请稍后再试'
  const detail = e.errors.map((x) => x.reason).filter(Boolean).join('；')
  if (e.code === 40102 || /密码/.test(detail || e.message)) return '密码不正确，请重新输入'
  if (e.status === 429) return '尝试次数过多，请稍后再试'
  if (e.status === 404) return '注销功能暂未开放，请联系作者处理'
  return detail || e.message || '注销失败，请稍后再试'
}

async function submit() {
  if (busy.value || typed.value.trim() !== CONFIRM_WORD) return
  busy.value = true
  error.value = ''
  try {
    await userApi.cancel({ password: password.value, reason: reason.value.trim() || undefined })
  } catch (e) {
    busy.value = false
    const msg = describe(e)
    step.value = 'verify'
    error.value = msg
    return
  }
  // 后端已吊销 token，这里只清理本地登录态
  step.value = 'closed'
  reset()
  busy.value = false
  auth.clear()
  reading.purge()
  ui.bump()
  await router.replace(safeRedirect('/'))
  toast('账号已注销', 'success')
}
</script>

<template>
  <section class="card danger-zone">
    <div class="intro">
      <h2 class="card-title"><span class="seal">危险操作</span>注销账号</h2>
      <p class="muted small">注销后账号无法再登录，剩余次数作废，原手机号和本设备不能再次注册。注销后账号标记为已注销，相关数据继续保存，管理人员可查看，保存期限为长期保存。</p>
    </div>
    <button type="button" class="btn danger-line" @click="start">注销账号</button>

    <Modal :open="step !== 'closed'" :title="step === 'confirm' ? '再次确认注销' : '注销账号'" :width="460" @close="close">
      <form id="cancel-form" class="stack" novalidate @submit.prevent="step === 'verify' ? next() : submit()">
        <div class="warn">
          <p class="warn-title">{{ step === 'confirm' ? '请最后确认：即将注销账号 ' + (auth.user?.username ?? '') : '注销前请了解以下后果' }}</p>
          <ul><li v-for="c in CONSEQUENCES" :key="c">{{ c }}</li></ul>
        </div>
        <template v-if="step === 'verify'">
          <div class="field">
            <label for="cancel-pw">当前密码</label>
            <input id="cancel-pw" ref="pwInput" v-model="password" type="password" class="input" maxlength="64" autocomplete="current-password" placeholder="请输入密码以验证身份" />
          </div>
          <div class="field">
            <label for="cancel-reason">注销原因（选填）</label>
            <textarea id="cancel-reason" v-model="reason" class="textarea" maxlength="200" rows="2" />
          </div>
        </template>
        <div v-else class="field">
          <label for="cancel-word">请输入「{{ CONFIRM_WORD }}」四个字</label>
          <input id="cancel-word" v-model="typed" class="input" maxlength="10" autocomplete="off" :placeholder="CONFIRM_WORD" />
        </div>
        <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      </form>
      <template #footer>
        <button v-if="step === 'confirm'" type="button" class="btn" :disabled="busy" @click="step = 'verify'">上一步</button>
        <button v-else type="button" class="btn" @click="close">暂不注销</button>
        <button v-if="step === 'verify'" type="submit" form="cancel-form" class="btn danger-fill">下一步</button>
        <button v-else type="submit" form="cancel-form" class="btn danger-fill" :disabled="busy || typed.trim() !== CONFIRM_WORD">{{ busy ? '注销中…' : '注销账号' }}</button>
      </template>
    </Modal>
  </section>
</template>

<style scoped>
.danger-zone { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; border-color: #d9a79f; border-left: 4px solid var(--cinnabar); background: #fcf4f1; }
.danger-zone .card-title { margin-bottom: 8px; color: var(--cinnabar-d); }
.danger-zone .card-title::before { display: none; }
.intro { flex: 1 1 280px; }
.danger-line { border-color: #b3261e; color: #b3261e; background: transparent; font-weight: 600; }
.danger-line:hover:not(:disabled) { border-color: #8f1d17; background: #b3261e; color: #fff; }
.danger-fill { border-color: #b3261e; background: #b3261e; color: #fff; font-weight: 600; }
.danger-fill:hover:not(:disabled) { border-color: #8f1d17; background: #8f1d17; }
.warn { padding: 12px 16px; border-radius: var(--r-s); background: var(--cinnabar-bg); border: 1px solid #d9a79f; color: var(--cinnabar-d); font-size: 14px; overflow-wrap: anywhere; }
.warn-title { font-weight: 600; }
.warn ul { margin: 6px 0 0; padding-left: 1.3em; }
@media (max-width: 860px) { .danger-zone > .btn { flex: 1 1 100%; } }
</style>
