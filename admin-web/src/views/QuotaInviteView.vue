<script setup lang="ts">
// 「次数与邀请」：使用真实后台接口（docs/api-contract.md 第 6.4 节），路径见 src/api/quota.ts 的 QUOTA_ENDPOINTS。
import { computed, onMounted, ref } from 'vue'
import { inviteStatusLabel, inviteStatusTagType, quotaApi, type AdminInvite, type AdminUserQuota } from '@/api/quota'
import type { AdminUser } from '@/api/admin'
import UserDetailDrawer from '@/components/UserDetailDrawer.vue'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')
const tab = ref<'quotas' | 'invites'>('quotas')

const keyword = ref('')
const quotaPage = ref(0)
const quotas = ref<AdminUserQuota[]>([])
const quotaTotal = ref(0)
const quotaLoading = ref(false)
const quotaError = ref('')

async function loadQuotas() {
  quotaLoading.value = true
  quotaError.value = ''
  try {
    const res = await quotaApi.listQuotas({ keyword: keyword.value.trim() || undefined, page: quotaPage.value, size: SIZE })
    quotas.value = res.items
    quotaTotal.value = res.total
  } catch (e) {
    quotaError.value = errText(e)
  } finally {
    quotaLoading.value = false
  }
}
const quotaCurrent = computed({
  get: () => quotaPage.value + 1,
  set: (p: number) => {
    quotaPage.value = Math.max(0, p - 1)
    loadQuotas()
  },
})

const inviteKeyword = ref('')
const invitePage = ref(0)
const invites = ref<AdminInvite[]>([])
const inviteTotal = ref(0)
const inviteLoading = ref(false)
const inviteError = ref('')
async function loadInvites() {
  inviteLoading.value = true
  inviteError.value = ''
  try {
    const res = await quotaApi.listInvites({ keyword: inviteKeyword.value.trim() || undefined, page: invitePage.value, size: SIZE })
    invites.value = res.items
    inviteTotal.value = res.total
  } catch (e) {
    inviteError.value = errText(e)
  } finally {
    inviteLoading.value = false
  }
}
const inviteCurrent = computed({
  get: () => invitePage.value + 1,
  set: (p: number) => {
    invitePage.value = Math.max(0, p - 1)
    loadInvites()
  },
})

function search() {
  if (tab.value === 'quotas') {
    quotaPage.value = 0
    loadQuotas()
  } else {
    invitePage.value = 0
    loadInvites()
  }
}

/* 打开用户详情抽屉 */
const detailUser = ref<AdminUser | null>(null)
function toAdminUser(u: { userId: number; username: string; nickname: string }, extra?: Partial<AdminUser>): AdminUser {
  return { id: u.userId, username: u.username, nickname: u.nickname, phone: null, role: 'USER', status: 'ACTIVE', deviceBound: null, createdAt: '', lastLoginAt: null, ...extra }
}
function openDetail(row: AdminUserQuota) {
  detailUser.value = toAdminUser(row, {
    phone: row.phone,
    role: row.role === 'ADMIN' ? 'ADMIN' : 'USER',
    status: row.status === 'DISABLED' ? 'DISABLED' : 'ACTIVE',
    createdAt: row.createdAt,
  })
}
function openInvitee(r: AdminInvite) {
  detailUser.value = toAdminUser(r.invitee)
}

onMounted(() => {
  loadQuotas()
  loadInvites()
})
</script>

<template>
  <div>
    <el-card shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane label="用户次数" name="quotas">
          <el-form inline @submit.prevent="search" class="mb">
            <el-form-item><el-input v-model="keyword" clearable placeholder="搜索用户名 / 昵称 / 手机号 / 邀请码" style="width: 280px" /></el-form-item>
            <el-form-item><el-button type="primary" native-type="submit">搜索</el-button></el-form-item>
          </el-form>
          <el-alert v-if="quotaError" :title="quotaError" type="error" show-icon :closable="false" class="mb" />
          <el-table v-loading="quotaLoading" :data="quotas" row-key="userId" stripe empty-text="暂无数据">
            <el-table-column prop="userId" label="ID" width="70" />
            <el-table-column prop="username" label="账号" min-width="120" />
            <el-table-column prop="nickname" label="昵称" min-width="110" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }"><el-tag size="small" :type="row.status === 'DISABLED' ? 'danger' : 'success'">{{ row.status === 'DISABLED' ? '已封禁' : '正常' }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="remaining" label="剩余次数" width="100" />
            <el-table-column label="邀请码" width="120"><template #default="{ row }">{{ row.inviteCode || '—' }}</template></el-table-column>
            <el-table-column prop="invitedCount" label="邀请人数" width="100" />
            <el-table-column label="邀请人" min-width="120"><template #default="{ row }">{{ row.invitedBy ? row.invitedBy.nickname + '（' + row.invitedBy.username + '）' : '—' }}</template></el-table-column>
            <el-table-column label="注册时间" width="150"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="110" fixed="right"><template #default="{ row }"><el-button size="small" type="primary" plain @click="openDetail(row as AdminUserQuota)">详情 / 调整</el-button></template></el-table-column>
          </el-table>
          <div v-if="quotaTotal > 0" class="pager">
            <el-pagination v-model:current-page="quotaCurrent" :page-size="SIZE" :total="quotaTotal" layout="total, prev, pager, next" background />
          </div>
        </el-tab-pane>
        <el-tab-pane label="邀请记录" name="invites">
          <el-form inline @submit.prevent="search" class="mb">
            <el-form-item><el-input v-model="inviteKeyword" clearable placeholder="搜索邀请人或被邀请人" style="width: 240px" /></el-form-item>
            <el-form-item><el-button type="primary" native-type="submit">搜索</el-button></el-form-item>
          </el-form>
          <el-alert v-if="inviteError" :title="inviteError" type="error" show-icon :closable="false" class="mb" />
          <el-table v-loading="inviteLoading" :data="invites" row-key="id" stripe empty-text="暂无邀请记录">
            <el-table-column label="邀请人" min-width="160"><template #default="{ row }">{{ row.inviter.nickname }} <small class="muted">@{{ row.inviter.username }}</small></template></el-table-column>
            <el-table-column label="被邀请人" min-width="160"><template #default="{ row }"><el-link type="primary" @click="openInvitee(row as AdminInvite)">{{ row.invitee.nickname }}</el-link> <small class="muted">@{{ row.invitee.username }}</small></template></el-table-column>
            <el-table-column prop="inviteCode" label="邀请码" width="120" />
            <el-table-column label="发放结果" min-width="260"><template #default="{ row }"><el-tag size="small" :type="inviteStatusTagType(row.status)">{{ inviteStatusLabel(row as AdminInvite) }}</el-tag></template></el-table-column>
            <el-table-column prop="reward" label="奖励次数" width="100" />
            <el-table-column label="注册时间" width="150"><template #default="{ row }">{{ fmtTime(row.registeredAt) }}</template></el-table-column>
          </el-table>
          <div v-if="inviteTotal > 0" class="pager">
            <el-pagination v-model:current-page="inviteCurrent" :page-size="SIZE" :total="inviteTotal" layout="total, prev, pager, next" background />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>
    <UserDetailDrawer :user="detailUser" @close="detailUser = null" />
  </div>
</template>

<style scoped>
.mb { margin-bottom: 12px; }
</style>
