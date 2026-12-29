<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type UploadFile, type UploadRawFile } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { DEFAULT_QUOTA_CONFIG, quotaApi, type QuotaConfig } from '@/api/quota'
import CheckinConfigCard from '@/components/CheckinConfigCard.vue'
import { QR_ALLOWED_TYPES, QR_MAX_BYTES, contactQrApi, type ContactQr } from '@/api/contactQr'

const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

const cfg = reactive<QuotaConfig & { reportPdfCost: number }>({ ...DEFAULT_QUOTA_CONFIG, reportPdfCost: 1 })
const cfgLoading = ref(false)
const cfgSaving = ref(false)
const cfgError = ref('')
/** 后端响应是否包含 reportPdfCost；当前联调后端（7d24573）尚未包含 */
const pdfCostSupported = ref(true)

async function loadConfig() {
  cfgLoading.value = true
  cfgError.value = ''
  try {
    const data = await quotaApi.getConfig()
    Object.assign(cfg, data)
    // 兼容：响应里没有 reportPdfCost 时显示默认值 1
    pdfCostSupported.value = typeof data.reportPdfCost === 'number'
    if (!pdfCostSupported.value) cfg.reportPdfCost = DEFAULT_QUOTA_CONFIG.reportPdfCost ?? 1
  } catch (e) {
    cfgError.value = errText(e)
  } finally {
    cfgLoading.value = false
  }
}
async function saveConfig() {
  const fields: [keyof QuotaConfig, string][] = [
    ['initialQuota', '注册初始免费次数'],
    ['guestDailyQuota', '游客每日次数（每设备）'],
    ['guestIpDailyQuota', '游客每 IP 每日次数'],
    ['inviteReward', '邀请奖励次数'],
  ]
  for (const [k, label] of fields) {
    if (!Number.isInteger(cfg[k]) || cfg[k] < 0) {
      ElMessage.error(label + '须为不小于 0 的整数')
      return
    }
  }
  const ranges: [keyof QuotaConfig, string, number][] = [
    ['initialQuota', '注册初始免费次数', 100000],
    ['guestDailyQuota', '游客每日次数（每设备）', 1000],
    ['guestIpDailyQuota', '游客每 IP 每日次数', 100000],
    ['inviteReward', '邀请奖励次数', 10000],
    ['inviteDailyCap', '邀请人每日奖励上限', 1000],
    ['invitePendingCap', '待发放邀请奖励累计上限', 10000],
    ['inviteTotalCap', '邀请人累计奖励上限', 100000],
    ['reportPdfCost', '导出 PDF 扣次', 1000],
  ]
  for (const [k, label, max] of ranges) {
    if (!Number.isInteger(cfg[k]) || cfg[k] < 0 || cfg[k] > max) {
      ElMessage.error(label + '须为 0–' + max + ' 的整数')
      return
    }
  }
  cfgSaving.value = true
  try {
    // PUT 照常带上 reportPdfCost；7d24573 会忽略未知字段并返回成功（已实测）
    const saved = await quotaApi.saveConfig({ ...cfg })
    Object.assign(cfg, saved)
    pdfCostSupported.value = typeof saved.reportPdfCost === 'number'
    // 后端未返回该字段说明尚未保存，回到默认值 1，避免误以为已生效
    if (!pdfCostSupported.value) cfg.reportPdfCost = DEFAULT_QUOTA_CONFIG.reportPdfCost ?? 1
    ElMessage.success('次数配置已保存')
  } catch {
    /* 已提示 */
  } finally {
    cfgSaving.value = false
  }
}

/* 微信二维码 */
const qr = ref<ContactQr>({ url: null, updatedAt: null })
const qrLoading = ref(false)
const qrUploading = ref(false)
const pendingFile = ref<File | null>(null)
const previewUrl = ref('')

async function loadQr() {
  qrLoading.value = true
  try {
    qr.value = await contactQrApi.get()
  } catch {
    /* 已提示 */
  } finally {
    qrLoading.value = false
  }
}

function validateQr(file: UploadRawFile | File): boolean {
  if (!QR_ALLOWED_TYPES.includes(file.type)) {
    ElMessage.error('二维码仅支持 PNG、JPG、WebP 格式')
    return false
  }
  if (file.size > QR_MAX_BYTES) {
    ElMessage.error('二维码图片不能超过 2 MB')
    return false
  }
  return true
}

function onQrChange(uploadFile: UploadFile) {
  const raw = uploadFile.raw
  if (!raw) return
  if (!validateQr(raw)) {
    clearPending()
    return
  }
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  pendingFile.value = raw
  previewUrl.value = URL.createObjectURL(raw)
}

function clearPending() {
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
  pendingFile.value = null
}

async function uploadQr() {
  if (!pendingFile.value || !validateQr(pendingFile.value)) return
  qrUploading.value = true
  try {
    qr.value = await contactQrApi.upload(pendingFile.value)
    clearPending()
    ElMessage.success('二维码已上传')
  } catch {
    /* 已提示 */
  } finally {
    qrUploading.value = false
  }
}

async function removeQr() {
  try {
    await ElMessageBox.confirm('确定删除当前的联系作者微信二维码吗？', '删除二维码', { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    qr.value = await contactQrApi.remove()
    ElMessage.success('二维码已删除')
  } catch {
    /* 已提示 */
  }
}

onMounted(() => {
  loadConfig()
  loadQr()
})
</script>

<template>
  <div>
    <el-card shadow="never" v-loading="cfgLoading">
      <template #header><div class="card-head"><b>次数配置</b></div></template>
      <el-alert v-if="cfgError" :title="cfgError" type="error" show-icon :closable="false" class="mb" />
      <el-form label-width="190px" label-position="left" @submit.prevent="saveConfig" style="max-width: 640px">
        <el-form-item label="注册初始免费次数">
          <el-input-number v-model="cfg.initialQuota" :min="0" :max="100000" :precision="0" />
          <span class="muted small ml">新用户注册时赠送，默认 99</span>
        </el-form-item>
        <el-form-item label="游客每日次数">
          <el-input-number v-model="cfg.guestDailyQuota" :min="0" :max="1000" :precision="0" />
          <span class="muted small ml">游客每个设备每天可用次数，默认 3；0 表示游客不能测算</span>
        </el-form-item>
        <el-form-item label="游客每 IP 每日次数">
          <el-input-number v-model="cfg.guestIpDailyQuota" :min="0" :max="100000" :precision="0" />
          <span class="muted small ml">游客每个出口 IP（IPv6 按 /64）每天可用次数，默认 30；同一出口下的游客共用</span>
        </el-form-item>
        <el-form-item label="邀请奖励次数">
          <el-input-number v-model="cfg.inviteReward" :min="0" :max="100000" :precision="0" />
          <span class="muted small ml">每成功邀请一位新用户，邀请人获得的次数，默认 10</span>
        </el-form-item>
        <el-form-item label="邀请人每日奖励上限">
          <el-input-number v-model="cfg.inviteDailyCap" :min="0" :max="1000" :precision="0" />
          <span class="muted small ml">每个邀请人每天最多获得的邀请奖励次数，默认 5，范围 0–1000；0 表示暂停发放</span>
        </el-form-item>
        <el-form-item label="待发放邀请奖励累计上限">
          <el-input-number v-model="cfg.invitePendingCap" :min="0" :max="10000" :precision="0" />
          <span class="muted small ml">每个邀请人累计可顺延的待发放奖励上限，默认 30，范围 0–10000；达到后新邀请记为不发放</span>
        </el-form-item>
        <el-form-item label="邀请人累计奖励上限">
          <el-input-number v-model="cfg.inviteTotalCap" :min="0" :max="100000" :precision="0" />
          <span class="muted small ml">每个邀请人累计最多获得的邀请奖励次数，默认 100，范围 0–100000；达到后不再发放</span>
        </el-form-item>
        <el-form-item label="导出 PDF 扣次">
          <el-input-number v-model="cfg.reportPdfCost" :min="0" :max="1000" :precision="0" />
          <span class="muted small ml">每生成一份八字深度报告 PDF 消耗的次数，默认 1，范围 0–1000；0 表示免费</span>
          <el-tag v-if="!pdfCostSupported" type="warning" size="small" class="ml">需 PDF 报告后端合并后生效</el-tag>
        </el-form-item>
        <el-form-item>
          <el-button :disabled="cfgSaving" @click="loadConfig">重新读取</el-button>
          <el-button type="primary" native-type="submit" :loading="cfgSaving">保存配置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="mt" v-loading="qrLoading">
      <template #header><div class="card-head"><b>联系作者微信二维码</b></div></template>
      <div class="qr-wrap">
        <div class="qr-box">
          <div class="muted small mb">当前二维码</div>
          <el-image v-if="qr.url" :src="qr.url" :preview-src-list="[qr.url]" fit="contain" class="qr-img" />
          <el-empty v-else description="尚未上传" :image-size="60" class="qr-img" />
          <div class="muted small">更新时间：{{ fmtTime(qr.updatedAt) }}</div>
          <el-button v-if="qr.url" type="danger" link @click="removeQr">删除二维码</el-button>
        </div>
        <div class="qr-box">
          <div class="muted small mb">上传新二维码</div>
          <el-upload class="qr-upload" drag :auto-upload="false" :show-file-list="false" accept="image/png,image/jpeg,image/webp" :on-change="onQrChange">
            <img v-if="previewUrl" :src="previewUrl" class="qr-img" alt="待上传二维码预览" />
            <template v-else>
              <el-icon class="el-icon--upload"><Plus /></el-icon>
              <div class="el-upload__text">将图片拖到此处，或<em>点击选择</em></div>
            </template>
            <template #tip><div class="el-upload__tip">支持 PNG / JPG / WebP，大小不超过 2 MB；选择后可预览，确认后上传。</div></template>
          </el-upload>
          <div class="mt">
            <el-button :disabled="!pendingFile || qrUploading" @click="clearPending">取消</el-button>
            <el-button type="primary" :disabled="!pendingFile" :loading="qrUploading" @click="uploadQr">确认上传</el-button>
          </div>
        </div>
      </div>
    </el-card>
    <CheckinConfigCard />
  </div>
</template>

<style scoped>
.mt { margin-top: 16px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 10px; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.qr-wrap { display: flex; gap: 32px; flex-wrap: wrap; }
.qr-box { width: 300px; }
.qr-img { width: 200px; height: 200px; object-fit: contain; display: block; }
</style>
