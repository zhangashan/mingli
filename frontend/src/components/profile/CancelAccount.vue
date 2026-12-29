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

const CONSEQUENCES = '注销后账号无法再登录，剩余次数作废，原手机号和本设备不能再次注册。注销后账号标记为已注销，相关数据继续保存，管理人员可查看，保存期限为长期保存。'

const open = shallowRef(false)
const password = shallowRef('')
const reason = shallowRef('')
const error = shallowRef('')
const busy = shallowRef(false)
const pwInput = useTemplateRef<HTMLInputElement>('pwInput')

function reset() {
  password.value = reason.value = error.value = ''
}
function start() {
  reset()
  open.value = true
}
function close() {
  if (busy.value) return
  open.value = false
  reset()
}
watch(password, () => (error.value = ''))

function describe(e: unknown): string {
  if (!(e instanceof ApiError)) return '注销失败，请稍后再试'
  const detail = e.errors.map((x) => x.reason).filter(Boolean).join('；')
  if (e.code === 40102 || /密码/.test(detail || e.message)) return '密码不正确，请重新输入'
  if (e.status === 429) return '尝试次数过多，请稍后再试'
  if (e.status === 404) return '注销功能暂未开放，请联系作者处理'
  return detail || e.message || '注销失败，请稍后再试'
}

async function submit() {
  if (busy.value) return
  error.value = validateCurrentPassword(password.value)
  if (error.value) return pwInput.value?.focus()
  busy.value = true
  try {
    await userApi.cancel({ password: password.value, reason: reason.value.trim() || undefined })
  } catch (e) {
    busy.value = false
    error.value = describe(e)
    return
  }
  // 后端已吊销 token，这里只清理本地登录态
  open.value = false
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
  <button type="button" class="cancel-entry" aria-haspopup="dialog" @click="start">注销账号</button>

  <Modal :open="open" title="注销账号" variant="sheet" :width="460" @close="close">
    <form id="cancel-form" class="stack" novalidate @submit.prevent="submit">
      <p class="warn">{{ CONSEQUENCES }}</p>
      <div class="field">
        <label for="cancel-pw">当前密码</label>
        <input id="cancel-pw" ref="pwInput" v-model="password" type="password" class="input" maxlength="64" autocomplete="current-password" placeholder="请输入密码以验证身份" />
      </div>
      <div class="field">
        <label for="cancel-reason">注销原因（选填）</label>
        <textarea id="cancel-reason" v-model="reason" class="textarea" maxlength="200" rows="2" />
      </div>
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    </form>
    <template #footer>
      <button type="button" class="btn" :disabled="busy" @click="close">取消</button>
      <button type="submit" form="cancel-form" class="btn danger-fill" :disabled="busy">{{ busy ? '注销中…' : '确认注销' }}</button>
    </template>
  </Modal>
</template>

<style scoped>
.cancel-entry { min-height: 32px; padding: 0 10px; border: 0; background: none; color: var(--muted); opacity: 0.8; font-size: 12px; letter-spacing: 0.06em; text-decoration: underline; text-underline-offset: 3px; text-decoration-color: var(--line-2); transition: color 0.2s, opacity 0.2s; }
.cancel-entry:hover, .cancel-entry:focus-visible { color: var(--cinnabar); opacity: 1; text-decoration-color: currentColor; }
.danger-fill { border-color: #b3261e; background: #b3261e; color: #fff; font-weight: 600; }
.danger-fill:hover:not(:disabled) { border-color: #8f1d17; background: #8f1d17; }
.warn { margin: 0; padding: 12px 16px; border-radius: var(--r-s); background: var(--cinnabar-bg); border: 1px solid #d9a79f; color: var(--cinnabar-d); font-size: 14px; line-height: 1.8; overflow-wrap: anywhere; }
@media (max-width: 860px) { .cancel-entry { min-height: 40px; } }
</style>
