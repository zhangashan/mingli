<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { readingApi } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import Modal from '@/components/ui/Modal.vue'
import MorphButton from '@/components/ui/MorphButton.vue'
import { toast } from '@/composables/useToast'

const props = defineProps<{ open: boolean; recordId: number; shareToken: string | null }>()
const emit = defineEmits<{ close: []; change: [token: string | null] }>()
const showBirth = ref(false)
const token = ref<string | null>(null)
watch(() => props.open, (v) => {
  if (v) {
    token.value = props.shareToken
    showBirth.value = false
  }
})
const link = computed(() => (token.value ? `${location.origin}/share/${token.value}` : ''))

async function generate() {
  const res = await readingApi.share(props.recordId, showBirth.value)
  token.value = res.shareToken
  emit('change', res.shareToken)
  return true
}
async function copy() {
  try {
    await navigator.clipboard.writeText(link.value)
    toast('链接已复制', 'success')
  } catch {
    toast('复制失败，请手动选择链接', 'error')
  }
}
async function revoke() {
  await readingApi.unshare(props.recordId)
  token.value = null
  emit('change', null)
  toast('已取消分享')
}
</script>

<template>
  <Modal :open="open" title="分享报告" variant="sheet" :width="480" @close="emit('close')">
    <div class="stack">
      <div class="row sw">
        <div class="spacer">
          <div>显示出生日期</div>
          <div class="muted small">默认隐藏出生日期，仅展示四柱与结论</div>
        </div>
        <JellySwitch v-model="showBirth" label="显示出生日期" />
      </div>
      <MorphButton :label="token ? '更新分享设置' : '生成分享链接'" :action="generate" block />
      <template v-if="token">
        <div class="row linkrow">
          <input class="input" readonly :value="link" aria-label="分享链接" @focus="($event.target as HTMLInputElement).select()" />
          <button type="button" class="btn" @click="copy"><Icon name="copy" :size="16" />复制</button>
        </div>
        <div class="row">
          <a :href="link" target="_blank" rel="noopener" class="btn">打开分享页</a>
          <button type="button" class="btn btn-ghost" @click="revoke">取消分享</button>
        </div>
      </template>
    </div>
  </Modal>
</template>

<style scoped>
.sw { flex-wrap: nowrap; }
.linkrow { flex-wrap: nowrap; }
</style>
