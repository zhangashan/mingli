<script setup lang="ts">
import { shallowRef, watch } from 'vue'
import { giftApi } from '@/api/site'
import ContactButton from '@/components/contact/ContactButton.vue'
import { useQuotaStore } from '@/stores/quota'
import { giftErrorMessage, normalizeGiftCode } from '@/utils/giftCode'

const quota = useQuotaStore()
const code = shallowRef('')
const busy = shallowRef(false)
const error = shallowRef('')
const success = shallowRef('')

watch(code, (v) => {
  if (!v) return
  error.value = ''
  success.value = ''
})

async function redeem() {
  if (busy.value) return
  const value = normalizeGiftCode(code.value)
  success.value = ''
  if (!value) {
    error.value = '请先输入礼品码'
    return
  }
  busy.value = true
  error.value = ''
  try {
    const res = await giftApi.redeem(value)
    code.value = ''
    if (Number.isFinite(res?.remaining)) quota.setRemaining(res.remaining)
    await quota.refresh()
    const left = quota.status?.remaining ?? res?.remaining
    success.value = '兑换成功' + (res?.grantQuota ? '，获得 ' + res.grantQuota + ' 次' : '') + (left != null ? '，当前剩余 ' + left + ' 次' : '')
  } catch (e) {
    error.value = giftErrorMessage(e)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="card stack gift">
    <h2 class="card-title"><label for="gift-code">兑换礼品码</label></h2>
    <p class="muted small">输入礼品码兑换免费使用次数，兑换成功后立即到账。</p>
    <form class="line" novalidate @submit.prevent="redeem">
      <input id="gift-code" v-model="code" class="input" maxlength="32" autocomplete="off" autocapitalize="characters" spellcheck="false" placeholder="请输入礼品码" :aria-invalid="!!error || undefined" aria-describedby="gift-feedback" />
      <button type="submit" class="btn btn-primary" :disabled="busy">{{ busy ? '兑换中…' : '立即兑换' }}</button>
    </form>
    <div id="gift-feedback" class="feedback" aria-live="polite">
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      <p v-else-if="success" class="notice ok" role="status">{{ success }}</p>
    </div>
    <ContactButton class="ask" label="联系作者获取礼品码" />
  </section>
</template>

<style scoped>
.card-title { margin-bottom: 0; }
.line { display: flex; gap: 10px; max-width: 560px; }
.line .input { flex: 1; letter-spacing: 0.06em; }
.feedback { max-width: 560px; }
.feedback:empty { display: none; }
.ask { align-self: flex-start; }
</style>
