<script setup lang="ts">
import { computed, onMounted, shallowRef, watch } from 'vue'
import { quotaApi } from '@/api/quota'
import { useQuotaStore } from '@/stores/quota'

const code = defineModel<string>({ required: true })
const quota = useQuotaStore()
const state = shallowRef<'idle' | 'checking' | 'valid' | 'invalid'>('idle')
let checked = ''

const reward = computed(() => quota.status?.inviteReward ?? 0)
const hint = computed(() => {
  if (state.value === 'checking') return '正在校验邀请码…'
  if (state.value === 'valid') return '邀请码有效。'
  if (state.value === 'invalid') return '邀请码无效，请检查或清空后继续注册。'
  return reward.value > 0 ? `注册后也可邀请好友：每成功邀请 1 人，可得 ${reward.value} 次免费测算。` : '没有邀请码可留空。'
})

watch(code, (v) => { if (v.trim().toUpperCase() !== checked) { state.value = 'idle'; checked = '' } })

async function check() {
  const v = (code.value = code.value.trim().toUpperCase())
  if (!v || v === checked) return
  checked = v
  state.value = 'checking'
  const next = await quotaApi.check(v).then((r) => (r.valid ? 'valid' : 'invalid') as 'valid' | 'invalid').catch(() => null)
  if (checked !== v) return
  // 预检失败（如限流）时交给提交时的后端校验
  if (!next) checked = ''
  state.value = next ?? 'idle'
}
onMounted(check)
</script>

<template>
  <div class="field">
    <label for="au-invite">邀请码（可选）</label>
    <input id="au-invite" v-model="code" class="input" maxlength="16" autocomplete="off" autocapitalize="characters" spellcheck="false" placeholder="好友的邀请码" aria-describedby="au-invite-hint" :aria-invalid="state === 'invalid'" @blur="check" />
    <p id="au-invite-hint" class="invite-hint" :class="state" aria-live="polite">{{ hint }}</p>
  </div>
</template>

<style scoped>
.invite-hint { font-size: 12px; color: var(--muted); }
.valid { color: var(--jade); }
.invalid { color: var(--cinnabar); }
</style>
