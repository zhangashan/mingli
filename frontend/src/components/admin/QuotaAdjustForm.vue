<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import { adminQuotaApi, type AdminQuotaDetail } from '@/api/quota'
import { toast } from '@/composables/useToast'
import { signed } from '@/utils/quota'

const { userId, remaining } = defineProps<{ userId: number; remaining: number }>()
const emit = defineEmits<{ adjusted: [detail: AdminQuotaDetail] }>()
const delta = shallowRef<number | string>('')
const reason = shallowRef('')
const saving = shallowRef(false)
const after = computed(() => (Number.isInteger(delta.value) && delta.value !== 0 ? remaining + Number(delta.value) : null))
const valid = computed(() => after.value !== null && after.value >= 0 && Math.abs(Number(delta.value)) <= 100000 && !!reason.value.trim())

async function submit() {
  if (!valid.value || saving.value) return
  saving.value = true
  try {
    const d = Number(delta.value)
    const res = await adminQuotaApi.adjust(userId, d, reason.value.trim())
    delta.value = ''
    reason.value = ''
    toast(`已调整 ${signed(d)} 次，当前剩余 ${res.user.remaining} 次`, 'success')
    emit('adjusted', res)
  } catch { /* 已由请求层提示 */ } finally { saving.value = false }
}
</script>

<template>
  <form class="stack" @submit.prevent="submit">
    <div class="grid-adj">
      <div class="field">
        <label for="adj-delta">调整数量（正数增加，负数扣减）</label>
        <input id="adj-delta" v-model.number="delta" class="input" type="number" step="1" min="-100000" max="100000" placeholder="如 10 或 -5" />
      </div>
      <div class="field">
        <label for="adj-reason">调整原因（必填，仅后台可见）</label>
        <input id="adj-reason" v-model="reason" class="input" maxlength="200" />
      </div>
    </div>
    <div class="row">
      <button type="submit" class="btn btn-primary" :disabled="!valid || saving">确认调整</button>
      <span v-if="after !== null" class="muted small">{{ after < 0 ? '扣减后不能小于 0' : `调整后剩余 ${after} 次` }}</span>
    </div>
  </form>
</template>

<style scoped>
.grid-adj { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.5fr); gap: 12px; }
@media (max-width: 860px) { .grid-adj { grid-template-columns: minmax(0, 1fr); } }
</style>
