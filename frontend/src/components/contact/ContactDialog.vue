<script setup lang="ts">
import { shallowRef, watch } from 'vue'
import Modal from '@/components/ui/Modal.vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'

const site = useSiteExtrasStore()
const failed = shallowRef(false)
watch(() => [site.contactQrUrl, site.contactOpen], () => (failed.value = false))
</script>

<template>
  <Modal :open="site.contactOpen && !!site.contactQrUrl" title="联系作者" variant="sheet" :width="360" @close="site.closeContact()">
    <div class="contact">
      <span class="seal solid">知微</span>
      <p v-if="failed" class="notice error" role="alert">二维码暂时无法加载，请稍后再试。</p>
      <div v-else class="frame">
        <img :src="site.contactQrUrl" alt="作者微信二维码" referrerpolicy="no-referrer" @error="failed = true" />
      </div>
      <p class="tip serif">使用微信扫一扫，添加作者为好友</p>
      <p class="muted small mobile-only hint">手机上可长按二维码识别或保存图片</p>
    </div>
  </Modal>
</template>

<style scoped>
.contact { display: flex; flex-direction: column; align-items: center; gap: 14px; text-align: center; }
.frame { width: min(240px, 100%); aspect-ratio: 1; padding: 10px; background: #fff; border: 1px solid var(--gold-l); outline: 1px solid var(--line); outline-offset: 4px; border-radius: 4px; margin: 6px 0; }
img { display: block; width: 100%; height: 100%; object-fit: contain; }
.tip { letter-spacing: 0.06em; }
</style>
