<script setup lang="ts">
import { adminQuotaApi } from '@/api/quota'
import Pager from '@/components/profile/Pager.vue'
import Loader from '@/components/ui/Loader.vue'
import { useAdminList } from '@/composables/useAdminList'
import { formatQuotaTime } from '@/utils/quota'
import AdminSearch from './AdminSearch.vue'

/** 传 inviterId 时只列该用户邀请的人 */
const { inviterId } = defineProps<{ inviterId?: number }>()
const emit = defineEmits<{ open: [userId: number] }>()
const { keyword, page, items, total, loading, size, search } = useAdminList((q) => adminQuotaApi.invites(q, inviterId))
</script>

<template>
  <div class="stack">
    <AdminSearch v-model="keyword" :placeholder="inviterId ? '搜索被邀请人用户名 / 昵称 / 手机号' : '搜索邀请人或被邀请人的用户名 / 昵称 / 手机号 / 邀请码'" @search="search" />
    <Loader v-if="loading && !items.length" />
    <p v-else-if="!items.length" class="muted small">暂无邀请记录</p>
    <div v-else class="q-wrap">
      <table class="q-table">
        <thead><tr><th v-if="!inviterId">邀请人</th><th>被邀请人</th><th>注册时间</th><th>结果</th><th>奖励</th></tr></thead>
        <tbody>
          <tr v-for="it in items" :key="it.id">
            <td v-if="!inviterId"><button type="button" class="q-link" @click="emit('open', it.inviter.userId)">{{ it.inviter.username }}</button></td>
            <td><button type="button" class="q-link" @click="emit('open', it.invitee.userId)">{{ it.invitee.username }}</button><span v-if="it.invitee.nickname !== it.invitee.username" class="muted small"> {{ it.invitee.nickname }}</span></td>
            <td>{{ formatQuotaTime(it.registeredAt) }}</td>
            <td><span class="tag" :class="it.status === 'REWARDED' ? 'lv-GOOD' : 'lv-CAUTION'">{{ it.statusText }}</span></td>
            <td>{{ it.reward }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <Pager v-model="page" :total="total" :size="size" />
  </div>
</template>
