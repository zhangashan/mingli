<script setup lang="ts">
import { computed } from 'vue'
import type { MyInvites } from '@/api/quota'
import Icon from '@/components/ui/Icon.vue'
import { copyText } from '@/utils/quota'

const { invites } = defineProps<{ invites: MyInvites }>()
const link = computed(() => invites.inviteUrl || window.location.origin + invites.invitePath)
</script>

<template>
  <section class="card stack">
    <h2 class="card-title">专属邀请码</h2>
    <div v-if="invites.rewardPerInvite > 0" class="notice">
      <span>邀请好友通过下方链接或填写您的邀请码注册，好友完成首次测算后，每人可为您带来 <b>{{ invites.rewardPerInvite }}</b> 次免费测算。</span>
    </div>
    <div class="row">
      <strong class="invite-code serif">{{ invites.inviteCode }}</strong>
      <button type="button" class="btn" @click="copyText(invites.inviteCode, '邀请码')"><Icon name="copy" :size="16" />复制邀请码</button>
    </div>
    <div class="field">
      <label for="invite-link">邀请链接</label>
      <div class="link-row">
        <input id="invite-link" class="input" :value="link" readonly @focus="($event.target as HTMLInputElement).select()" />
        <button type="button" class="btn btn-primary" @click="copyText(link, '邀请链接')">复制链接</button>
      </div>
    </div>
    <dl class="invite-stats">
      <div><dt class="muted small">已成功邀请</dt><dd class="serif">{{ invites.invitedCount }} 人</dd></div>
      <div><dt class="muted small">累计获得奖励</dt><dd class="serif">{{ invites.rewardsEarned }} 次</dd></div>
    </dl>
    <p class="muted small">同一设备或同一手机号重复注册、邀请自己注册，不发放奖励。每日可获得的邀请奖励次数有上限。</p>
  </section>
</template>

<style scoped>
.card-title { margin-bottom: 0; }
.invite-code { font-size: 28px; letter-spacing: 0.14em; color: var(--cinnabar); overflow-wrap: anywhere; }
.link-row { display: flex; gap: 10px; flex-wrap: wrap; }
.link-row .input { flex: 1 1 240px; }
.invite-stats { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin: 0; }
.invite-stats > div { padding: 12px 16px; background: var(--paper-2); border-radius: var(--r-s); }
.invite-stats dd { margin: 4px 0 0; font-size: 22px; }
</style>
