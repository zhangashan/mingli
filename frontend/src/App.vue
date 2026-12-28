<script setup lang="ts">
import { onMounted } from 'vue'
import ProfileEditor from '@/components/form/ProfileEditor.vue'
import SiteBanners from '@/components/layout/SiteBanners.vue'
import ToastHost from '@/components/ui/ToastHost.vue'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { useSiteConfigStore } from '@/stores/siteConfig'

const auth = useAuthStore()
const meta = useMetaStore()
const site = useSiteConfigStore()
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
  <ToastHost />
</template>
