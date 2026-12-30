<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { adminApi, type AdminUser, type UserStatus } from '@/api/admin'
import { useAuthStore } from '@/stores/auth'
import { PASSWORD_HINT, validatePassword } from '@/utils/password'
import UserDetailDrawer from '@/components/UserDetailDrawer.vue'
import UserContentGrantsDialog from '@/components/UserContentGrantsDialog.vue'

const auth = useAuthStore()
const SIZE = 20
const keyword = ref('')
const appliedKeyword = ref('')
const statusFilter = ref<'' | UserStatus>('')
const userPage = ref(0)
const users = ref<AdminUser[]>([])
const userTotal = ref(0)
const loading = ref(false)
const error = ref('')
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')
let debounce = 0

async function loadUsers() {
  loading.value = true
  error.value = ''
  try {
    const res = await adminApi.users({ keyword: appliedKeyword.value, status: statusFilter.value, page: userPage.value, size: SIZE })
    users.value = res.list
    userTotal.value = res.total
    if (!res.list.length && userPage.value > 0 && res.total <= userPage.value * SIZE) {
      userPage.value = Math.max(0, Math.ceil(res.total / SIZE) - 1)
      return loadUsers()
    }
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

function searchNow() {
  window.clearTimeout(debounce)
  appliedKeyword.value = keyword.value.trim()
  userPage.value = 0
  loadUsers()
}
watch(keyword, () => {
  window.clearTimeout(debounce)
  debounce = window.setTimeout(searchNow, 400)
})
watch(statusFilter, () => {
  userPage.value = 0
  loadUsers()
})
// el-pagination 页码从 1 开始，后端后台分页从 0 开始
const currentPage = computed({
  get: () => userPage.value + 1,
  set: (p: number) => {
    userPage.value = Math.max(0, p - 1)
    loadUsers()
  },
})

const isSelf = (u: AdminUser) => !!auth.user && u.id === auth.user.id
/** 管理员账号（含本人）不允许被重置密码或封禁/解封 */
const isProtectedAdmin = (u: AdminUser) => u.role === 'ADMIN'
const ADMIN_PROTECTED_TIP = '不可操作管理员账号'
/** 展示手机号：后端已脱敏（如 138****1234）则原样展示；若返回完整 11 位手机号则前端再脱敏 */
function displayPhone(phone: string | null | undefined): string {
  if (!phone) return '—'
  const v = phone.trim()
  return /^1\d{10}$/.test(v) ? v.slice(0, 3) + '****' + v.slice(7) : v
}

/* 解绑设备 / 封禁解封 二次确认 */
const confirm = ref<{ title: string; text: string; action: string; danger: boolean; run: () => Promise<void> } | null>(null)
const confirming = ref(false)

async function runConfirm() {
  if (!confirm.value) return
  confirming.value = true
  try {
    await confirm.value.run()
    confirm.value = null
  } catch {
    /* 错误已由请求层提示 */
  } finally {
    confirming.value = false
  }
}

function askUnbind(u: AdminUser) {
  confirm.value = {
    title: '解绑设备',
    text: '确定解除账号「' + u.nickname + '（' + u.username + '）」的注册设备绑定吗？解绑后该设备可重新用于注册。',
    action: '确认解绑',
    danger: false,
    run: async () => {
      await adminApi.unbindDevice(u.id)
      ElMessage.success('已解绑设备')
      await loadUsers()
    },
  }
}

function askStatus(u: AdminUser) {
  if (isSelf(u) || isProtectedAdmin(u)) return
  const disable = u.status !== 'DISABLED'
  confirm.value = {
    title: disable ? '封禁账号' : '解封账号',
    text: disable
      ? '确定封禁账号「' + u.nickname + '（' + u.username + '）」吗？封禁后该账号将无法登录。'
      : '确定解封账号「' + u.nickname + '（' + u.username + '）」吗？解封后该账号可正常登录。',
    action: disable ? '确认封禁' : '确认解封',
    danger: disable,
    run: async () => {
      await adminApi.setStatus(u.id, disable ? 'DISABLED' : 'ACTIVE')
      ElMessage.success(disable ? '已封禁该账号' : '已解封该账号')
      await loadUsers()
    },
  }
}

/* 重置密码（输入 + 二次确认两步） */
const pwTarget = ref<AdminUser | null>(null)
const pwForm = reactive({ next: '', again: '' })
const pwError = ref('')
const pwSaving = ref(false)
const pwConfirming = ref(false)

function openReset(u: AdminUser) {
  if (isProtectedAdmin(u)) {
    ElMessage.error(ADMIN_PROTECTED_TIP)
    return
  }
  pwTarget.value = u
  pwForm.next = ''
  pwForm.again = ''
  pwError.value = ''
  pwConfirming.value = false
}
function checkPassword(): boolean {
  const pwProblem = validatePassword(pwForm.next, '新密码')
  if (pwProblem) pwError.value = pwProblem
  else if (pwForm.next !== pwForm.again) pwError.value = '两次输入的密码不一致'
  else pwError.value = ''
  return !pwError.value
}
function requestReset() {
  if (checkPassword()) pwConfirming.value = true
}
async function submitReset() {
  if (!pwTarget.value || !checkPassword()) return
  pwSaving.value = true
  try {
    await adminApi.resetPassword(pwTarget.value.id, pwForm.next)
    ElMessage.success('已重置「' + pwTarget.value.username + '」的密码')
    pwTarget.value = null
  } catch {
    pwConfirming.value = false
  } finally {
    pwSaving.value = false
  }
}

/* 用户详情抽屉：次数、流水、邀请关系、注销标记 */
const detailUser = ref<AdminUser | null>(null)

/* 按用户开放内容类别：弹窗按模块分组勾选，保存时整体提交 */
const grantsUser = ref<AdminUser | null>(null)

onMounted(loadUsers)
onBeforeUnmount(() => window.clearTimeout(debounce))
</script>

<template>
  <div>
    <el-card shadow="never" class="filters">
      <el-form inline @submit.prevent="searchNow">
        <el-form-item>
          <el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索账号 / 昵称 / 手机号" aria-label="搜索用户" style="width: 260px" />
        </el-form-item>
        <el-form-item>
          <el-radio-group v-model="statusFilter" aria-label="状态筛选">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button value="ACTIVE">正常</el-radio-button>
            <el-radio-button value="DISABLED">已封禁</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">搜索</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mt" />

    <el-card shadow="never" class="mt">
      <el-table v-loading="loading" :data="users" row-key="id" empty-text="没有符合条件的用户" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="账号" min-width="130">
          <template #default="{ row }">{{ row.username }}<el-tag v-if="isSelf(row as AdminUser)" size="small" class="ml">本人</el-tag></template>
        </el-table-column>
        <el-table-column prop="nickname" label="昵称" min-width="110" />
        <el-table-column label="手机号" width="130">
          <template #default="{ row }">{{ displayPhone(row.phone) }}</template>
        </el-table-column>
        <el-table-column label="角色" width="90">
          <template #default="{ row }"><el-tag :type="row.role === 'ADMIN' ? 'warning' : 'info'" size="small">{{ row.role === 'ADMIN' ? '管理员' : '用户' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><el-tag :type="row.status === 'DISABLED' ? 'danger' : 'success'" size="small">{{ row.status === 'DISABLED' ? '已封禁' : '正常' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="设备" width="90">
          <template #default="{ row }">{{ row.deviceBound === null ? '—' : row.deviceBound ? '已绑定' : '未绑定' }}</template>
        </el-table-column>
        <el-table-column label="注册时间" width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" min-width="320" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="detailUser = row as AdminUser">详情</el-button>
            <el-button size="small" type="warning" plain @click="grantsUser = row as AdminUser">内容开放</el-button>
            <el-button size="small" :disabled="isProtectedAdmin(row as AdminUser)" :title="isProtectedAdmin(row as AdminUser) ? ADMIN_PROTECTED_TIP : undefined" @click="openReset(row as AdminUser)">重置密码</el-button>
            <el-button size="small" @click="askUnbind(row as AdminUser)">解绑设备</el-button>
            <el-button size="small" :type="row.status !== 'DISABLED' ? 'danger' : 'success'" plain :disabled="isSelf(row as AdminUser) || isProtectedAdmin(row as AdminUser)" :title="isProtectedAdmin(row as AdminUser) ? ADMIN_PROTECTED_TIP : isSelf(row as AdminUser) ? '不能封禁当前登录的管理员账号' : undefined" @click="askStatus(row as AdminUser)">
              {{ row.status === 'DISABLED' ? '解封' : '封禁' }}
            </el-button>
            <div v-if="isProtectedAdmin(row as AdminUser)" class="muted small">{{ ADMIN_PROTECTED_TIP }}</div>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="userTotal > 0" class="pager">
        <el-pagination v-model:current-page="currentPage" :page-size="SIZE" :total="userTotal" :disabled="loading" layout="total, prev, pager, next" background />
      </div>
    </el-card>

    <UserDetailDrawer :user="detailUser" @close="detailUser = null" />
    <UserContentGrantsDialog :user="grantsUser" @close="grantsUser = null" />

    <!-- 二次确认 -->
    <el-dialog :model-value="!!confirm" :title="confirm?.title ?? ''" width="440px" :close-on-click-modal="!confirming" @close="!confirming && (confirm = null)">
      <p class="confirm-text">{{ confirm?.text }}</p>
      <template #footer>
        <el-button :disabled="confirming" @click="confirm = null">取消</el-button>
        <el-button :type="confirm?.danger ? 'danger' : 'primary'" :loading="confirming" @click="runConfirm">{{ confirm?.action }}</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog :model-value="!!pwTarget" title="重置密码" width="440px" :close-on-click-modal="!pwSaving" @close="!pwSaving && (pwTarget = null)">
      <p class="muted">为账号「{{ pwTarget?.nickname }}（{{ pwTarget?.username }}）」设置新密码。</p>
      <el-form label-position="top" @submit.prevent="pwConfirming ? submitReset() : requestReset()">
        <el-form-item label="新密码">
          <el-input v-model="pwForm.next" type="password" show-password autocomplete="new-password" maxlength="64" :placeholder="PASSWORD_HINT" :disabled="pwConfirming" />
          <div class="muted small">{{ PASSWORD_HINT }}</div>
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="pwForm.again" type="password" show-password autocomplete="new-password" maxlength="64" placeholder="再次输入新密码" :disabled="pwConfirming" />
        </el-form-item>
        <el-alert v-if="pwError" :title="pwError" type="error" show-icon :closable="false" class="mb" />
        <el-alert v-if="pwConfirming" title="请再次确认：重置后该用户需使用新密码登录。" type="warning" show-icon :closable="false" />
      </el-form>
      <template #footer>
        <template v-if="!pwConfirming">
          <el-button @click="pwTarget = null">取消</el-button>
          <el-button type="primary" @click="requestReset">下一步</el-button>
        </template>
        <template v-else>
          <el-button :disabled="pwSaving" @click="pwConfirming = false">返回修改</el-button>
          <el-button type="danger" :loading="pwSaving" @click="submitReset">确认重置</el-button>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.filters :deep(.el-form-item) { margin-bottom: 0; }
.mt { margin-top: 16px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 6px; }
.confirm-text { margin: 0; line-height: 1.8; }
</style>
