<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { AdminUser } from '@/api/admin'
import { quotaApi, type UserInvites, type UserQuota } from '@/api/quota'
import { LEDGER_SOURCE_NAMES, userExtrasApi, type QuotaLedgerItem, type UserCancellation } from '@/api/userExtras'
import MockTag from './MockTag.vue'

const props = defineProps<{ user: AdminUser | null }>()
const emit = defineEmits<{ close: [] }>()

const open = computed(() => !!props.user)
const loading = ref(false)
const quota = ref<UserQuota | null>(null)
const invites = ref<UserInvites | null>(null)
const cancellation = ref<UserCancellation | null>(null)
const ledger = ref<QuotaLedgerItem[]>([])
const ledgerTotal = ref(0)
const ledgerPage = ref(0)
const LEDGER_SIZE = 10
const error = ref('')
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

async function loadLedger() {
  if (!props.user) return
  const res = await userExtrasApi.ledger(props.user.id, { page: ledgerPage.value, size: LEDGER_SIZE })
  ledger.value = res.list
  ledgerTotal.value = res.total
}
const ledgerCurrent = computed({
  get: () => ledgerPage.value + 1,
  set: (p: number) => {
    ledgerPage.value = Math.max(0, p - 1)
    loadLedger().catch((e) => (error.value = errText(e)))
  },
})

async function loadAll() {
  if (!props.user) return
  const id = props.user.id
  loading.value = true
  error.value = ''
  ledgerPage.value = 0
  try {
    const [q, inv, c] = await Promise.all([quotaApi.getUserQuota(id), quotaApi.getUserInvites(id), userExtrasApi.getCancellation(id)])
    quota.value = q
    invites.value = inv
    cancellation.value = c
    await loadLedger()
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

watch(() => props.user?.id, (id) => {
  if (id != null) loadAll()
})

/* 调整次数：必须填写原因 */
const adjust = reactive({ delta: 1, reason: '' })
const adjusting = ref(false)
async function submitAdjust() {
  if (!props.user) return
  if (!Number.isInteger(adjust.delta) || adjust.delta === 0) {
    ElMessage.error('调整次数须为非 0 整数，正数增加、负数扣减')
    return
  }
  if (!adjust.reason.trim()) {
    ElMessage.error('请填写调整原因')
    return
  }
  const verb = adjust.delta > 0 ? '增加' : '扣减'
  try {
    await ElMessageBox.confirm(
      `确定为「${props.user.nickname}（${props.user.username}）」${verb} ${Math.abs(adjust.delta)} 次吗？原因：${adjust.reason.trim()}`,
      '确认调整次数',
      { type: 'warning', confirmButtonText: '确认调整', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  adjusting.value = true
  try {
    quota.value = await quotaApi.adjustUserQuota(props.user.id, { delta: adjust.delta, reason: adjust.reason.trim() })
    ElMessage.success('次数已调整')
    adjust.delta = 1
    adjust.reason = ''
    ledgerPage.value = 0
    await loadLedger()
  } catch (e) {
    if (e instanceof Error && !(e as { code?: number }).code) ElMessage.error(e.message)
  } finally {
    adjusting.value = false
  }
}

/* 注销标记 */
const cancelReason = ref('')
const cancelling = ref(false)
async function toggleCancellation() {
  if (!props.user || !cancellation.value) return
  const mark = !cancellation.value.cancelled
  if (!cancelReason.value.trim()) {
    ElMessage.error(mark ? '请填写注销标记原因' : '请填写取消注销标记的原因')
    return
  }
  try {
    await ElMessageBox.confirm(
      mark
        ? `确定将「${props.user.nickname}（${props.user.username}）」标记为已注销吗？`
        : `确定取消「${props.user.nickname}（${props.user.username}）」的注销标记吗？`,
      mark ? '标记注销' : '取消注销标记',
      { type: 'warning', confirmButtonText: '确认', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  cancelling.value = true
  try {
    cancellation.value = await userExtrasApi.setCancellation(props.user.id, { cancelled: mark, reason: cancelReason.value.trim() })
    cancelReason.value = ''
    ElMessage.success(mark ? '已标记为注销' : '已取消注销标记')
  } catch (e) {
    if (e instanceof Error && !(e as { code?: number }).code) ElMessage.error(e.message)
  } finally {
    cancelling.value = false
  }
}
</script>

<template>
  <el-drawer :model-value="open" size="640px" :title="user ? '用户详情 · ' + user.nickname + '（' + user.username + '）' : '用户详情'" @close="emit('close')">
    <div v-loading="loading">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
      <template v-if="user">
        <el-descriptions :column="2" border size="small" class="mb">
          <el-descriptions-item label="ID">{{ user.id }}</el-descriptions-item>
          <el-descriptions-item label="账号">{{ user.username }}</el-descriptions-item>
          <el-descriptions-item label="昵称">{{ user.nickname }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ user.status === 'DISABLED' ? '已封禁' : '正常' }}</el-descriptions-item>
          <el-descriptions-item label="注册时间">{{ fmtTime(user.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="注销标记">
            <el-tag :type="cancellation?.cancelled ? 'danger' : 'info'" size="small">{{ cancellation?.cancelled ? '已注销' : '未注销' }}</el-tag>
            <MockTag class="ml" />
          </el-descriptions-item>
        </el-descriptions>

        <el-card shadow="never" class="mb">
          <template #header><div class="card-head"><b>剩余次数</b><MockTag /></div></template>
          <div class="quota-row">
            <el-statistic title="剩余次数" :value="quota?.remaining ?? 0" />
            <el-statistic title="累计获得" :value="quota?.totalGranted ?? 0" />
            <el-statistic title="累计消耗" :value="quota?.totalUsed ?? 0" />
          </div>
          <el-divider content-position="left">调整次数</el-divider>
          <el-form inline @submit.prevent="submitAdjust">
            <el-form-item label="调整">
              <el-input-number v-model="adjust.delta" :step="1" :precision="0" :min="-99999" :max="99999" />
            </el-form-item>
            <el-form-item label="原因" required>
              <el-input v-model="adjust.reason" maxlength="200" placeholder="必填，例如：客服补偿" style="width: 240px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" native-type="submit" :loading="adjusting">提交调整</el-button>
            </el-form-item>
          </el-form>
          <div class="muted small">正数增加、负数扣减；每次调整都会写入次数流水。</div>
        </el-card>

        <el-card shadow="never" class="mb">
          <template #header><div class="card-head"><b>次数流水</b><MockTag /></div></template>
          <el-table :data="ledger" size="small" empty-text="暂无流水" stripe>
            <el-table-column label="时间" width="140"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="变动" width="80">
              <template #default="{ row }"><span :class="row.change >= 0 ? 'plus' : 'minus'">{{ row.change > 0 ? '+' + row.change : row.change }}</span></template>
            </el-table-column>
            <el-table-column prop="balanceAfter" label="余额" width="70" />
            <el-table-column label="来源" width="100"><template #default="{ row }">{{ LEDGER_SOURCE_NAMES[row.source as keyof typeof LEDGER_SOURCE_NAMES] ?? row.source }}</template></el-table-column>
            <el-table-column prop="reason" label="原因 / 说明" min-width="140" show-overflow-tooltip />
            <el-table-column label="操作人" width="80"><template #default="{ row }">{{ row.operator || '—' }}</template></el-table-column>
          </el-table>
          <div v-if="ledgerTotal > LEDGER_SIZE" class="pager">
            <el-pagination v-model:current-page="ledgerCurrent" :page-size="LEDGER_SIZE" :total="ledgerTotal" layout="total, prev, pager, next" small background />
          </div>
        </el-card>

        <el-card shadow="never" class="mb">
          <template #header><div class="card-head"><b>邀请关系</b><MockTag /></div></template>
          <p>
            被谁邀请：
            <template v-if="invites?.invitedBy">{{ invites.invitedBy.nickname }}（{{ invites.invitedBy.username }}，ID {{ invites.invitedBy.userId }}） · {{ fmtTime(invites.invitedBy.invitedAt) }}</template>
            <span v-else class="muted">无邀请人</span>
          </p>
          <p>邀请了谁：共 {{ invites?.inviteeCount ?? 0 }} 人</p>
          <el-table :data="invites?.invitees ?? []" size="small" empty-text="尚未邀请任何人" stripe>
            <el-table-column label="ID" width="70"><template #default="{ row }">{{ row.invitee.userId }}</template></el-table-column>
            <el-table-column label="账号"><template #default="{ row }">{{ row.invitee.username }}</template></el-table-column>
            <el-table-column label="昵称"><template #default="{ row }">{{ row.invitee.nickname }}</template></el-table-column>
            <el-table-column prop="rewardQuota" label="奖励次数" width="90" />
            <el-table-column label="注册时间" width="140"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never">
          <template #header><div class="card-head"><b>注销标记</b><MockTag /></div></template>
          <p v-if="cancellation?.cancelled">
            已于 {{ fmtTime(cancellation.cancelledAt) }} 由 {{ cancellation.operator || '—' }} 标记注销<span v-if="cancellation.reason">，原因：{{ cancellation.reason }}</span>
          </p>
          <p v-else class="muted">当前未标记注销。<span v-if="cancellation?.reason">上次操作原因：{{ cancellation.reason }}</span></p>
          <el-form inline @submit.prevent="toggleCancellation">
            <el-form-item label="原因" required>
              <el-input v-model="cancelReason" maxlength="200" placeholder="必填" style="width: 260px" />
            </el-form-item>
            <el-form-item>
              <el-button :type="cancellation?.cancelled ? 'primary' : 'danger'" plain native-type="submit" :loading="cancelling">
                {{ cancellation?.cancelled ? '取消注销标记' : '标记为已注销' }}
              </el-button>
            </el-form-item>
          </el-form>
          <div class="muted small">注销标记仅作运营记录，不会删除用户数据，也不等同于封禁。</div>
        </el-card>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
.mb { margin-bottom: 16px; }
.ml { margin-left: 6px; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.quota-row { display: flex; gap: 40px; flex-wrap: wrap; }
.plus { color: #2e7d32; }
.minus { color: #c62828; }
p { margin: 0 0 8px; }
</style>
