<script setup lang="ts">
import { onMounted } from 'vue'
import ProfileEditor from '@/components/form/ProfileEditor.vue'
import ToastHost from '@/components/ui/ToastHost.vue'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'

const auth = useAuthStore()
const meta = useMetaStore()
onMounted(() => {
  meta.loadTopics()
  if (auth.isLoggedIn) auth.fetchMe().catch(() => null)
})
</script>

<template>
  <RouterView />
  <ProfileEditor />
  <ToastHost />
</template>
