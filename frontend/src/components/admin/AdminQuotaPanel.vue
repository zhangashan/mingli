<script setup lang="ts">
import { shallowRef } from 'vue'
import { adminQuotaApi } from '@/api/quota'
import Pager from '@/components/profile/Pager.vue'
import Loader from '@/components/ui/Loader.vue'
import Modal from '@/components/ui/Modal.vue'
import { useAdminList } from '@/composables/useAdminList'
import AdminInviteList from './AdminInviteList.vue'
import AdminSearch from './AdminSearch.vue'
import QuotaConfigForm from './QuotaConfigForm.vue'
import UserQuotaDetail from './UserQuotaDetail.vue'

const { keyword, page, items, total, loading, size, search, load } = useAdminList(adminQuotaApi.users)
const current = shallowRef<number | null>(null)
const open = (id: number) => (current.value = id)
</script>

<template>
  <section class="panel-stack" role="tabpanel">
    <QuotaConfigForm />
    <section class="card stack">
      <h2 class="card-title">用户次数</h2>
      <AdminSearch v-model="keyword" placeholder="搜索用户名 / 昵称 / 手机号 / 邀请码" @search="search" />
      <Loader v-if="loading && !items.length" />
      <p v-else-if="!items.length" class="muted small">没有匹配的用户</p>
      <div v-else class="q-wrap">
        <table class="q-table">
          <thead><tr><th>用户</th><th>手机号</th><th>剩余次数</th><th>邀请码</th><th>已邀请</th><th>邀请人</th><th /></tr></thead>
          <tbody>
            <tr v-for="u in items" :key="u.userId">
              <td>{{ u.username }}<span v-if="u.nickname !== u.username" class="muted small"> {{ u.nickname }}</span></td>
              <td>{{ u.phone || '—' }}</td>
              <td><b>{{ u.remaining }}</b></td>
              <td>{{ u.inviteCode }}</td>
              <td>{{ u.invitedCount }}</td>
              <td><button v-if="u.invitedBy" type="button" class="q-link" @click="open(u.invitedBy.userId)">{{ u.invitedBy.username }}</button><span v-else class="muted">—</span></td>
              <td><button type="button" class="btn detail-btn" @click="open(u.userId)">调整 / 详情</button></td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager v-model="page" :total="total" :size="size" />
    </section>
    <section class="card stack">
      <h2 class="card-title">邀请关系</h2>
      <AdminInviteList @open="open" />
    </section>
    <Modal :open="current !== null" title="用户次数与邀请" :width="820" @close="current = null">
      <UserQuotaDetail v-if="current !== null" :key="current" :user-id="current" @open="open" @changed="load" />
    </Modal>
  </section>
</template>

<style scoped>
.panel-stack { display: flex; flex-direction: column; gap: 20px; }
.card-title { margin-bottom: 0; }
.detail-btn { min-height: 32px; padding: 0 10px; font-size: 13px; }
</style>

<style>
.q-wrap { overflow-x: auto; }
.q-table { width: 100%; border-collapse: collapse; font-size: 14px; }
.q-table th, .q-table td { padding: 10px 12px; text-align: left; border-bottom: 1px solid var(--line); white-space: nowrap; }
.q-table th { font-weight: 500; color: var(--muted); font-size: 13px; background: var(--paper-2); }
.q-link { border: 0; padding: 0; background: none; color: var(--cinnabar); text-decoration: underline; text-underline-offset: 3px; }
</style>
