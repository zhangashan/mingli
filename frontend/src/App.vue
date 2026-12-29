<script setup lang="ts">
import { onMounted, watch } from 'vue'
import QuotaExhaustedDialog from '@/components/quota/QuotaExhaustedDialog.vue'
import { useQuotaStore } from '@/stores/quota'
import ProfileEditor from '@/components/form/ProfileEditor.vue'
import SiteBanners from '@/components/layout/SiteBanners.vue'
import NoticePopup from '@/components/notice/NoticePopup.vue'
import ContactDialog from '@/components/contact/ContactDialog.vue'
import ToastHost from '@/components/ui/ToastHost.vue'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useSiteConfigStore } from '@/stores/siteConfig'

const auth = useAuthStore()
const meta = useMetaStore()
const site = useSiteConfigStore()
const extras = useSiteExtrasStore()
const quota = useQuotaStore()
watch(() => auth.token, () => quota.reload(), { immediate: true })

onMounted(() => {
  site.load().then(() => { if (extras.isOn('BAZI')) meta.loadTopics() })
  if (auth.isLoggedIn) auth.fetchMe().catch(() => null)
})
</script>

<template>
  <SiteBanners />
  <RouterView />
  <ProfileEditor />
  <QuotaExhaustedDialog />
  <ContactDialog />
  <NoticePopup />
  <ToastHost />
</template>
