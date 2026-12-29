<script setup lang="ts">
// 「次数与邀请」：接口路径复用 src/api/quota.ts 中的 QUOTA_ENDPOINTS。
// feature/quota-invite 合入 main 前默认展示 mock 数据；合入后设置 VITE_ADMIN_MOCK=false 即切换为真实接口。
import { computed, onMounted, ref } from 'vue'
import { quotaApi, type InviteRecord, type QuotaUserRow } from '@/api/quota'
import type { AdminUser } from '@/api/admin'
import MockAlert from '@/components/MockAlert.vue'
import UserDetailDrawer from '@/components/UserDetailDrawer.vue'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')
const tab = ref<'quotas' | 'invites'>('quotas')

const keyword = ref('')
const quotaPage = ref(0)
const quotas = ref<QuotaUserRow[]>([])
const quotaTotal = ref(0)
const quotaLoading = ref(false)
const quotaError = ref('')

async function loadQuotas() {
  quotaLoading.value = true
  quotaError.value = ''
  try {
    const res = await quotaApi.listQuotas({ keyword: keyword.value.trim() || undefined, page: quotaPage.value, size: SIZE })
    quotas.value = res.list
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
const invites = ref<InviteRecord[]>([])
const inviteTotal = ref(0)
const inviteLoading = ref(false)
const inviteError = ref('')
async function loadInvites() {
  inviteLoading.value = true
  inviteError.value = ''
  try {
    const res = await quotaApi.listInvites({ keyword: inviteKeyword.value.trim() || undefined, page: invitePage.value, size: SIZE })
    invites.value = res.list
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

/* 打开用户详情抽屉：抽屉需要 AdminUser，这里用次数行构造最小信息 */
const detailUser = ref<AdminUser | null>(null)
function openDetail(row: QuotaUserRow) {
  detailUser.value = { id: row.userId, username: row.username, nickname: row.nickname, phone: null, role: 'USER', status: 'ACTIVE', deviceBound: null, createdAt: '', lastLoginAt: null }
}
function openInvitee(r: InviteRecord) {
  detailUser.value = { id: r.invitee.userId, username: r.invitee.username, nickname: r.invitee.nickname, phone: null, role: 'USER', status: 'ACTIVE', deviceBound: null, createdAt: '', lastLoginAt: null }
}

onMounted(() => {
  loadQuotas()
  loadInvites()
})
</script>

<template>
  <div>
    <MockAlert scope="次数与邀请数据" />
    <el-card shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane label="用户次数" name="quotas">
          <el-form inline @submit.prevent="search" class="mb">
            <el-form-item><el-input v-model="keyword" clearable placeholder="搜索账号 / 昵称 / ID" style="width: 240px" /></el-form-item>
            <el-form-item><el-button type="primary" native-type="submit">搜索</el-button></el-form-item>
          </el-form>
          <el-alert v-if="quotaError" :title="quotaError" type="error" show-icon :closable="false" class="mb" />
          <el-table v-loading="quotaLoading" :data="quotas" row-key="userId" stripe empty-text="暂无数据">
            <el-table-column prop="userId" label="ID" width="70" />
            <el-table-column prop="username" label="账号" min-width="120" />
            <el-table-column prop="nickname" label="昵称" min-width="110" />
            <el-table-column prop="remaining" label="剩余次数" width="100" />
            <el-table-column prop="totalGranted" label="累计获得" width="100" />
            <el-table-column prop="totalUsed" label="累计消耗" width="100" />
            <el-table-column prop="inviteeCount" label="邀请人数" width="100" />
            <el-table-column label="更新时间" width="150"><template #default="{ row }">{{ fmtTime(row.updatedAt) }}</template></el-table-column>
            <el-table-column label="操作" width="110" fixed="right"><template #default="{ row }"><el-button size="small" type="primary" plain @click="openDetail(row as QuotaUserRow)">详情 / 调整</el-button></template></el-table-column>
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
            <el-table-column label="被邀请人" min-width="160"><template #default="{ row }"><el-link type="primary" @click="openInvitee(row as InviteRecord)">{{ row.invitee.nickname }}</el-link> <small class="muted">@{{ row.invitee.username }}</small></template></el-table-column>
            <el-table-column prop="rewardQuota" label="奖励次数" width="100" />
            <el-table-column label="时间" width="150"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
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
