<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { adminApi, type AdminShare, type SitePublicConfig } from '@/api/admin'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')
// 后台部署在独立二级域名，分享链接指向用户站
const SITE_ORIGIN = (import.meta.env.VITE_SITE_ORIGIN || 'https://zhiweizj.site').replace(/\/+$/, '')
const shareUrl = (token: string) => SITE_ORIGIN + '/share/' + encodeURIComponent(token)

const cfg = reactive<SitePublicConfig>({ announcementEnabled: false, announcementText: '', maintenanceMode: false, maintenanceMessage: '', registrationEnabled: true })
const cfgLoading = ref(false)
const cfgSaving = ref(false)
const cfgError = ref('')

async function loadConfig() {
  cfgLoading.value = true
  cfgError.value = ''
  try {
    Object.assign(cfg, await adminApi.getSiteConfig())
  } catch (e) {
    cfgError.value = errText(e)
  } finally {
    cfgLoading.value = false
  }
}
async function saveConfig() {
  if (cfg.announcementEnabled && !cfg.announcementText.trim()) {
    ElMessage.error('开启全站公告时请填写公告文案')
    return
  }
  cfgSaving.value = true
  try {
    const saved = await adminApi.saveSiteConfig({
      announcementEnabled: cfg.announcementEnabled,
      announcementText: cfg.announcementText.trim(),
      maintenanceMode: cfg.maintenanceMode,
      maintenanceMessage: cfg.maintenanceMessage.trim(),
      registrationEnabled: cfg.registrationEnabled,
    })
    Object.assign(cfg, saved)
    ElMessage.success('站点配置已保存')
  } catch {
    /* 已提示 */
  } finally {
    cfgSaving.value = false
  }
}

const sharePage = ref(0)
const shares = ref<AdminShare[]>([])
const shareTotal = ref(0)
const sharesLoading = ref(false)
const sharesError = ref('')

async function loadShares() {
  sharesLoading.value = true
  sharesError.value = ''
  try {
    const res = await adminApi.shares({ page: sharePage.value, size: SIZE })
    shares.value = res.list
    shareTotal.value = res.total
    if (!res.list.length && sharePage.value > 0) {
      sharePage.value -= 1
      return loadShares()
    }
  } catch (e) {
    sharesError.value = errText(e)
  } finally {
    sharesLoading.value = false
  }
}
const currentSharePage = computed({
  get: () => sharePage.value + 1,
  set: (p: number) => {
    sharePage.value = Math.max(0, p - 1)
    loadShares()
  },
})

const unshareTarget = ref<AdminShare | null>(null)
const unsharing = ref(false)
async function doUnshare() {
  if (!unshareTarget.value) return
  unsharing.value = true
  try {
    await adminApi.removeShare(unshareTarget.value.shareToken)
    ElMessage.success('已下架该分享')
    unshareTarget.value = null
    await loadShares()
  } catch {
    /* 已提示 */
  } finally {
    unsharing.value = false
  }
}

onMounted(() => {
  loadConfig()
  loadShares()
})
</script>

<template>
  <div>
    <el-card shadow="never" v-loading="cfgLoading">
      <template #header><b>站点配置</b></template>
      <el-alert v-if="cfgError" :title="cfgError" type="error" show-icon :closable="false" class="mb" />
      <el-form label-width="120px" label-position="left" @submit.prevent="saveConfig">
        <el-form-item label="全站公告">
          <el-switch v-model="cfg.announcementEnabled" inline-prompt active-text="开" inactive-text="关" aria-label="全站公告开关" />
          <span class="muted small ml">开启后在页面顶部展示可关闭的公告条</span>
        </el-form-item>
        <el-form-item label="公告文案">
          <el-input v-model="cfg.announcementText" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="例如：本周六 02:00–04:00 系统升级，期间可能短暂无法访问。" />
        </el-form-item>
        <el-form-item label="维护模式">
          <el-switch v-model="cfg.maintenanceMode" inline-prompt active-text="开" inactive-text="关" aria-label="维护模式开关" />
          <span class="muted small ml">开启后在用户站除登录页以外的页面顶部展示维护提示</span>
        </el-form-item>
        <el-form-item label="维护提示文案">
          <el-input v-model="cfg.maintenanceMessage" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="留空则显示默认维护提示" />
        </el-form-item>
        <el-form-item label="开放注册">
          <el-switch v-model="cfg.registrationEnabled" inline-prompt active-text="开" inactive-text="关" aria-label="开放注册开关" />
          <span class="muted small ml">关闭后新用户无法注册账号</span>
        </el-form-item>
        <el-form-item>
          <el-button :disabled="cfgSaving" @click="loadConfig">重新读取</el-button>
          <el-button type="primary" native-type="submit" :loading="cfgSaving">保存配置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="mt">
      <template #header>
        <div class="card-head">
          <b>公开分享 <small class="muted">共 {{ shareTotal }} 条</small></b>
          <el-button :icon="Refresh" :loading="sharesLoading" @click="loadShares">刷新</el-button>
        </div>
      </template>
      <el-alert v-if="sharesError" :title="sharesError" type="error" show-icon :closable="false" class="mb" />
      <el-table v-loading="sharesLoading" :data="shares" row-key="shareToken" empty-text="暂无公开分享" stripe>
        <el-table-column prop="topicName" label="专题" width="120" />
        <el-table-column label="分享者" min-width="140">
          <template #default="{ row }">{{ row.nickname || '—' }}<small v-if="row.username && row.username !== row.nickname" class="muted"> @{{ row.username }}</small></template>
        </el-table-column>
        <el-table-column label="摘要" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">{{ row.summaryText || '—' }}</template>
        </el-table-column>
        <el-table-column label="分享时间" width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="链接" width="80">
          <template #default="{ row }"><el-link type="primary" :href="shareUrl(row.shareToken)" target="_blank" rel="noopener">查看</el-link></template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }"><el-button size="small" type="danger" plain @click="unshareTarget = row as AdminShare">下架</el-button></template>
        </el-table-column>
      </el-table>
      <div v-if="shareTotal > 0" class="pager">
        <el-pagination v-model:current-page="currentSharePage" :page-size="SIZE" :total="shareTotal" :disabled="sharesLoading" layout="total, prev, pager, next" background />
      </div>
    </el-card>

    <el-dialog :model-value="!!unshareTarget" title="下架分享" width="440px" :close-on-click-modal="!unsharing" @close="!unsharing && (unshareTarget = null)">
      <p class="confirm-text">确定下架分享「{{ unshareTarget?.topicName }}{{ unshareTarget?.nickname ? ' · ' + unshareTarget.nickname : '' }}」吗？下架后原链接将无法访问。</p>
      <template #footer>
        <el-button :disabled="unsharing" @click="unshareTarget = null">取消</el-button>
        <el-button type="danger" :loading="unsharing" @click="doUnshare">确认下架</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.mt { margin-top: 16px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 10px; }
.card-head { display: flex; justify-content: space-between; align-items: center; }
.confirm-text { margin: 0; line-height: 1.8; }
</style>
