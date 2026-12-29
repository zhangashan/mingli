<script setup lang="ts">
import { useTemplateRef } from 'vue'

const agreed = defineModel<boolean>({ required: true })
defineProps<{ invalid?: boolean }>()
const box = useTemplateRef<HTMLInputElement>('box')
defineExpose({ focus: () => box.value?.focus() })
</script>

<template>
  <!-- 协议在新标签页打开，避免丢失已填写的注册信息 -->
  <div class="consent" :class="{ invalid }">
    <input id="au-consent" ref="box" v-model="agreed" type="checkbox" :aria-invalid="invalid || undefined" />
    <label for="au-consent">我已阅读并同意<RouterLink to="/terms" target="_blank" rel="noopener">《用户协议》</RouterLink><RouterLink to="/privacy" target="_blank" rel="noopener">《隐私政策》</RouterLink></label>
  </div>
</template>

<style scoped>
.consent { display: flex; align-items: flex-start; gap: 8px; font-size: 14px; color: var(--muted); border-radius: var(--r-s); padding: 4px 6px; margin: 0 -6px; transition: background 0.2s; }
.consent.invalid { background: var(--cinnabar-bg); }
input { flex: none; width: 18px; height: 18px; margin: 3px 0 0; accent-color: var(--cinnabar); cursor: pointer; }
label { cursor: pointer; }
a { color: var(--cinnabar); }
a:hover { text-decoration: underline; }
@media (max-width: 860px) { .consent { min-height: 44px; align-items: center; } input { margin-top: 0; width: 20px; height: 20px; } }
</style>
