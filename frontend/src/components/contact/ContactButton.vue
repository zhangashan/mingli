<script setup lang="ts">
import { useSiteExtrasStore } from '@/stores/siteExtras'

const { plain = false, label = '联系作者' } = defineProps<{ plain?: boolean; label?: string }>()
const emit = defineEmits<{ open: [] }>()
const site = useSiteExtrasStore()
function open() {
  emit('open')
  site.openContact()
}
</script>

<template>
  <button v-if="site.contactQrUrl" type="button" class="contact-btn" :class="{ btn: !plain, plain }" aria-haspopup="dialog" @click="open">{{ label }}</button>
</template>

<style scoped>
.plain { border: 0; background: none; padding: 0; color: var(--cinnabar); letter-spacing: inherit; }
.plain:hover { text-decoration: underline; text-underline-offset: 3px; }
</style>
