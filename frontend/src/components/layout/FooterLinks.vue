<script setup lang="ts">
import ContactButton from '@/components/contact/ContactButton.vue'
import { LEGAL_LINKS } from '@/legal/links'
import { useSiteExtrasStore } from '@/stores/siteExtras'

defineProps<{ newTab?: boolean }>()
const extras = useSiteExtrasStore()
</script>

<template>
  <nav class="foot-links" aria-label="协议与联系方式">
    <RouterLink v-for="l in LEGAL_LINKS" :key="l.key" :to="l.to" :target="newTab ? '_blank' : undefined" :rel="newTab ? 'noopener' : undefined">{{ l.title }}</RouterLink>
    <RouterLink to="/feedback" :target="newTab ? '_blank' : undefined" :rel="newTab ? 'noopener' : undefined" data-testid="footer-feedback-entry">留言反馈</RouterLink>
    <ContactButton v-if="extras.contactQrUrl" plain />
  </nav>
</template>

<style scoped>
.foot-links { flex-basis: 100%; display: flex; flex-wrap: wrap; justify-content: center; align-items: center; gap: 0 18px; font-size: 13px; color: var(--muted); }
a:hover, a.router-link-exact-active { color: var(--cinnabar); }
@media (max-width: 860px) {
  .foot-links { gap: 0 14px; font-size: 12px; }
  a, .foot-links :deep(button) { display: inline-flex; align-items: center; min-height: 44px; }
}
</style>
