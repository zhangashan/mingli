<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ContactButton from '@/components/contact/ContactButton.vue'
import Modal from '@/components/ui/Modal.vue'
import { useQuotaStore } from '@/stores/quota'

const quota = useQuotaStore()
const route = useRoute()
const router = useRouter()
const guest = computed(() => quota.exhausted === 'GUEST')
const title = computed(() => (guest.value ? '今日免费次数已用完' : '免费测算次数已用完'))
const message = computed(() => {
  const s = quota.status
  if (guest.value) {
    const grant = s && s.initialQuota > 0 ? `，新注册可得 ${s.initialQuota} 次免费测算` : ''
    return `游客每天的免费测算次数有限，明天 0 点（北京时间）恢复。登录或注册后即可继续${grant}。`
  }
  return s && s.inviteReward > 0 ? `邀请好友注册本站，好友完成首次测算后，每成功邀请 1 人，您可获得 ${s.inviteReward} 次免费测算。` : '您的免费测算次数已用完，可查看邀请页面了解获取方式。'
})
function go(path: string, mode?: string) {
  quota.dismiss()
  router.push(path === '/auth' ? { path, query: { redirect: route.fullPath, ...(mode ? { mode } : {}) } } : path)
}
</script>

<template>
  <Modal :open="!!quota.exhausted" :title="title" variant="sheet" :width="440" @close="quota.dismiss()">
    <p class="quota-msg">{{ message }}</p>
    <div class="extra">
      <button v-if="!guest" type="button" class="btn" @click="go('/profile')">兑换礼品码</button>
      <ContactButton @open="quota.dismiss()" />
    </div>
    <template #footer>
      <template v-if="guest">
        <button type="button" class="btn" @click="go('/auth')">登录</button>
        <button type="button" class="btn btn-primary" @click="go('/auth', 'register')">免费注册</button>
      </template>
      <template v-else>
        <button type="button" class="btn" @click="quota.dismiss()">稍后再说</button>
        <button type="button" class="btn btn-primary" @click="go('/invite')">去邀请好友</button>
      </template>
    </template>
  </Modal>
</template>

<style scoped>
.quota-msg { line-height: 1.8; }
.extra { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 16px; }
.extra:not(:has(button)) { display: none; }
</style>
