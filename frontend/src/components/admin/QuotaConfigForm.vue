<script setup lang="ts">
import { onMounted, reactive, shallowRef } from 'vue'
import { adminQuotaApi, type QuotaConfig } from '@/api/quota'
import Loader from '@/components/ui/Loader.vue'
import { toast } from '@/composables/useToast'
import { useQuotaStore } from '@/stores/quota'

const FIELDS: { key: keyof QuotaConfig; label: string; hint: string; max: number }[] = [
  { key: 'initialQuota', label: '新用户初始次数', hint: '仅对新注册用户生效', max: 100000 },
  { key: 'guestDailyQuota', label: '游客每设备每日次数', hint: '按设备标识计数，立即生效，填 0 则游客不能测算', max: 1000 },
  { key: 'guestIpDailyQuota', label: '游客每 IP 每日次数', hint: '同一出口 IP（运营商、办公网）下所有游客合计，立即生效，填 0 则游客不能测算', max: 100000 },
  { key: 'inviteReward', label: '每邀请 1 人奖励次数', hint: '之后的邀请按新值发放', max: 10000 },
  { key: 'reportPdfCost', label: '每份 PDF 深度报告消耗次数', hint: '立即生效，同一份报告 24 小时内重复下载不重复扣，填 0 则免费', max: 1000 },
]
const form = reactive<Record<keyof QuotaConfig, number | string>>({ initialQuota: 0, guestDailyQuota: 0, guestIpDailyQuota: 0, inviteReward: 0, reportPdfCost: 1 })
const loaded = shallowRef(false)
const failed = shallowRef(false)
const saving = shallowRef(false)
const quota = useQuotaStore()

async function load() {
  failed.value = false
  try {
    Object.assign(form, await adminQuotaApi.config())
    loaded.value = true
  } catch { failed.value = true }
}
onMounted(load)

async function save() {
  if (saving.value) return
  const bad = FIELDS.find(({ key, max }) => !Number.isInteger(form[key]) || Number(form[key]) < 0 || Number(form[key]) > max)
  if (bad) return toast(`${bad.label}须为 0–${bad.max} 的整数`, 'error')
  saving.value = true
  try {
    Object.assign(form, await adminQuotaApi.saveConfig({ ...form } as QuotaConfig))
    toast('次数配置已保存', 'success')
    void quota.refresh()
  } catch { /* 已由请求层提示 */ } finally { saving.value = false }
}
</script>

<template>
  <form class="card stack" @submit.prevent="save">
    <h2 class="card-title">次数配置</h2>
    <button v-if="failed" type="button" class="btn" @click="load">加载失败，重试</button>
    <Loader v-else-if="!loaded" />
    <template v-else>
      <div class="cfg">
        <div v-for="fd in FIELDS" :key="fd.key" class="field">
          <label :for="'cfg-' + fd.key">{{ fd.label }}</label>
          <input :id="'cfg-' + fd.key" v-model.number="form[fd.key]" class="input" type="number" min="0" :max="fd.max" step="1" required />
          <p class="muted small">{{ fd.hint }}</p>
        </div>
      </div>
      <div><button type="submit" class="btn btn-primary" :disabled="saving">保存配置</button></div>
    </template>
  </form>
</template>

<style scoped>
.card-title { margin-bottom: 0; }
.cfg { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
@media (max-width: 860px) { .cfg { grid-template-columns: minmax(0, 1fr); } }
</style>
