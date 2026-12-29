<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { AdminUser } from '@/api/admin'
import { inviteStatusLabel, inviteStatusTagType, LEDGER_SOURCE_NAMES, listUserLedger, quotaApi, type AdminInvite, type AdminLedgerItem, type AdminUserQuotaDetail } from '@/api/quota'
import { userExtrasApi, type UserCancellation } from '@/api/userExtras'
import { ApiError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const props = defineProps<{ user: AdminUser | null }>()
const emit = defineEmits<{ close: [] }>()

const open = computed(() => !!props.user)
const loading = ref(false)
const detail = ref<AdminUserQuotaDetail | null>(null)
const invitees = ref<AdminInvite[]>([])
const inviteeTotal = ref(0)
const cancellation = ref<UserCancellation | null>(null)
const error = ref('')
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

/* 次数流水：服务端分页 GET /admin/users/{id}/quota/ledger，page 从 0 开始 */
const ledger = ref<AdminLedgerItem[]>([])
const ledgerTotal = ref(0)
const ledgerPage = ref(1)
const ledgerLoading = ref(false)
const LEDGER_SIZE = 10

async function loadLedger() {
  if (!props.user) return
  ledgerLoading.value = true
  try {
    const res = await listUserLedger(props.user.id, { page: ledgerPage.value - 1, size: LEDGER_SIZE })
    ledger.value = res.list
    ledgerTotal.value = res.total
  } catch (e) {
    error.value = errText(e)
  } finally {
    ledgerLoading.value = false
  }
}

watch(ledgerPage, () => loadLedger())

async function loadAll() {
  if (!props.user) return
  const id = props.user.id
  loading.value = true
  error.value = ''
  ledgerPage.value = 1
  try {
    const [d, inv, c] = await Promise.all([
      quotaApi.getUserQuota(id),
      quotaApi.listUserInvites(id, { page: 0, size: 100 }),
      userExtrasApi.getCancellation(id),
    ])
    detail.value = d
    await loadLedger()
    invitees.value = inv.items
    inviteeTotal.value = inv.total
    cancellation.value = c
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
const auth = useAuthStore()
const isSelf = computed(() => !!props.user && !!auth.user && props.user.id === auth.user.id)
/**
 * 本次调整的 requestId：每次打开确认对话框时确定；提交失败后若调整内容未变，重试沿用同一个，
 * 后端据此保证同一 requestId 不会重复入账。成功或内容变化后重新生成。
 */
let pendingRequest: { key: string; requestId: string } | null = null
function requestIdFor(key: string): string {
  if (pendingRequest && pendingRequest.key === key) return pendingRequest.requestId
  pendingRequest = { key, requestId: crypto.randomUUID() }
  return pendingRequest.requestId
}
async function submitAdjust() {
  if (!props.user) return
  if (isSelf.value) {
    ElMessage.warning('不能调整自己账号的次数')
    return
  }
  if (!Number.isInteger(adjust.delta) || adjust.delta === 0 || Math.abs(adjust.delta) > 100000) {
    ElMessage.error('调整次数须为 ±100000 内的非 0 整数，正数增加、负数扣减')
    return
  }
  if (!adjust.reason.trim()) {
    ElMessage.error('请填写调整原因')
    return
  }
  if (adjusting.value) return
  const verb = adjust.delta > 0 ? '增加' : '扣减'
  const delta = adjust.delta
  const reason = adjust.reason.trim()
  const userId = props.user.id
  // 每次打开确认对话框时确定 requestId；同一内容失败后重试沿用
  const requestId = requestIdFor(userId + '|' + delta + '|' + reason)
  try {
    await ElMessageBox.confirm(
      '确定为「' + props.user.nickname + '（' + props.user.username + '）」' + verb + ' ' + Math.abs(delta) + ' 次吗？原因：' + reason,
      '确认调整次数',
      { type: 'warning', confirmButtonText: '确认调整', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  if (adjusting.value) return
  adjusting.value = true
  try {
    detail.value = await quotaApi.adjustUserQuota(userId, { delta, reason, requestId })
    pendingRequest = null
    ElMessage.success('次数已调整')
    adjust.delta = 1
    adjust.reason = ''
    if (ledgerPage.value === 1) await loadLedger()
    else ledgerPage.value = 1
  } catch (e) {
    if (e instanceof ApiError && e.code === 40904) {
      // 40904：命盘档案数量已达上限（契约第 8 节）。调整接口正常不会返回，这里兜底提示并刷新
      ElMessage.warning('操作冲突：' + (e.message || '数据已达上限') + '，已刷新数据')
      await loadAll()
    } else if (e instanceof ApiError && e.code === 40309) {
      // 40309 QUOTA_SELF_ADJUST：管理员调整自己账号的次数（2d41a5d）
      ElMessage.warning('不能调整自己账号的次数')
    }
    /* 其他错误已由请求层提示；保留 requestId 供重试沿用 */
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

const sourceName = (r: string) => LEDGER_SOURCE_NAMES[r as keyof typeof LEDGER_SOURCE_NAMES] ?? r
</script>

<template>
  <el-drawer :model-value="open" size="680px" :title="user ? '用户详情 · ' + user.nickname + '（' + user.username + '）' : '用户详情'" @close="emit('close')">
    <div v-loading="loading">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
      <template v-if="user">
        <el-descriptions :column="2" border size="small" class="mb">
          <el-descriptions-item label="ID">{{ user.id }}</el-descriptions-item>
          <el-descriptions-item label="账号">{{ detail?.user.username || user.username }}</el-descriptions-item>
          <el-descriptions-item label="昵称">{{ detail?.user.nickname || user.nickname }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ (detail?.user.status || user.status) === 'DISABLED' ? '已封禁' : '正常' }}</el-descriptions-item>
          <el-descriptions-item label="注册时间">{{ fmtTime(detail?.user.createdAt || user.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="邀请码">{{ detail?.user.inviteCode || '—' }}</el-descriptions-item>
          <el-descriptions-item label="注销标记">
            <el-tag :type="cancellation?.cancelled ? 'danger' : 'info'" size="small">{{ cancellation?.cancelled ? '已注销' : '未注销' }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>

        <el-card shadow="never" class="mb">
          <template #header><div class="card-head"><b>剩余次数</b></div></template>
          <div class="quota-row">
            <el-statistic title="剩余次数" :value="detail?.user.remaining ?? 0" />
            <el-statistic title="邀请奖励累计" :value="detail?.rewardsEarned ?? 0" />
            <el-statistic title="邀请人数" :value="detail?.user.invitedCount ?? 0" />
          </div>
          <el-divider content-position="left">调整次数</el-divider>
          <el-form inline @submit.prevent="submitAdjust">
            <el-form-item label="调整">
              <el-input-number v-model="adjust.delta" :step="1" :precision="0" :min="-100000" :max="100000" />
            </el-form-item>
            <el-form-item label="原因" required>
              <el-input v-model="adjust.reason" maxlength="200" placeholder="必填，例如：客服补偿" style="width: 240px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" native-type="submit" :loading="adjusting" :disabled="adjusting || isSelf">提交调整</el-button>
            </el-form-item>
          </el-form>
          <div v-if="isSelf" class="muted small">不能调整自己账号的次数。</div>
          <div class="muted small">正数增加、负数扣减；调整后剩余次数不能小于 0；每次调整都会写入次数流水。</div>
        </el-card>

        <el-card shadow="never" class="mb">
          <template #header><div class="card-head"><b>次数流水</b><small class="muted">共 {{ ledgerTotal }} 条</small></div></template>
          <el-table v-loading="ledgerLoading" :data="ledger" size="small" empty-text="暂无流水" stripe>
            <el-table-column label="时间" width="140"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="变动" width="80">
              <template #default="{ row }"><span :class="row.change >= 0 ? 'plus' : 'minus'">{{ row.change > 0 ? '+' + row.change : row.change }}</span></template>
            </el-table-column>
            <el-table-column prop="balanceAfter" label="余额" width="70" />
            <el-table-column label="类型" width="100"><template #default="{ row }">{{ sourceName(row.source) }}</template></el-table-column>
            <el-table-column label="备注" min-width="140" show-overflow-tooltip><template #default="{ row }">{{ row.reason || '—' }}</template></el-table-column>
            <el-table-column label="操作人" width="90"><template #default="{ row }">{{ row.operator ?? '—' }}</template></el-table-column>
          </el-table>
          <div v-if="ledgerTotal > LEDGER_SIZE" class="pager">
            <el-pagination v-model:current-page="ledgerPage" :page-size="LEDGER_SIZE" :total="ledgerTotal" layout="total, prev, pager, next" small background />
          </div>
        </el-card>

        <el-card shadow="never" class="mb">
          <template #header><div class="card-head"><b>邀请关系</b></div></template>
          <p>
            被谁邀请：
            <template v-if="detail?.inviter">
              {{ detail.inviter.inviter.nickname }}（{{ detail.inviter.inviter.username }}，ID {{ detail.inviter.inviter.userId }}） · {{ fmtTime(detail.inviter.registeredAt) }}
              <el-tag size="small" :type="inviteStatusTagType(detail.inviter.status)">{{ inviteStatusLabel(detail.inviter) }}</el-tag>
            </template>
            <template v-else-if="detail?.user.invitedBy">{{ detail.user.invitedBy.nickname }}（{{ detail.user.invitedBy.username }}，ID {{ detail.user.invitedBy.userId }}）</template>
            <span v-else class="muted">无邀请人</span>
          </p>
          <p>邀请了谁：共 {{ inviteeTotal }} 人<span v-if="inviteeTotal > invitees.length" class="muted small">（显示前 {{ invitees.length }} 条）</span></p>
          <el-table :data="invitees" size="small" empty-text="尚未邀请任何人" stripe>
            <el-table-column label="ID" width="70"><template #default="{ row }">{{ row.invitee.userId }}</template></el-table-column>
            <el-table-column label="账号"><template #default="{ row }">{{ row.invitee.username }}</template></el-table-column>
            <el-table-column label="昵称"><template #default="{ row }">{{ row.invitee.nickname }}</template></el-table-column>
            <el-table-column label="发放结果" min-width="240"><template #default="{ row }"><el-tag size="small" :type="inviteStatusTagType(row.status)">{{ inviteStatusLabel(row as AdminInvite) }}</el-tag></template></el-table-column>
            <el-table-column prop="reward" label="奖励次数" width="90" />
            <el-table-column label="注册时间" width="140"><template #default="{ row }">{{ fmtTime(row.registeredAt) }}</template></el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never">
          <template #header><div class="card-head"><b>注销标记</b></div></template>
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
          <div class="muted small">注销标记后该账号不能登录，数据不会删除；取消标记后可恢复登录。</div>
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
