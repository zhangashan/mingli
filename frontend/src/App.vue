<script setup lang="ts">
import { onMounted, watch } from 'vue'
import QuotaExhaustedDialog from '@/components/quota/QuotaExhaustedDialog.vue'
import { useQuotaStore } from '@/stores/quota'
import ProfileEditor from '@/components/form/ProfileEditor.vue'
import SiteBanners from '@/components/layout/SiteBanners.vue'
import ToastHost from '@/components/ui/ToastHost.vue'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useSiteConfigStore } from '@/stores/siteConfig'

const auth = useAuthStore()
const meta = useMetaStore()
const site = useSiteConfigStore()
const quota = useQuotaStore()
watch(() => auth.token, () => quota.reload(), { immediate: true })

onMounted(() => {
  site.load()
  meta.loadTopics()
  if (auth.isLoggedIn) auth.fetchMe().catch(() => null)
})
</script>

<template>
  <SiteBanners />
  <RouterView />
  <ProfileEditor />
  <QuotaExhaustedDialog />
  <ToastHost />
</template>
