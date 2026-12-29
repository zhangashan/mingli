<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ApiError, PROFILE_LIMIT_CODE } from '@/api/http'
import { profileApi, type BirthInput, type ChartOptions, type Relation } from '@/api'
import Modal from '@/components/ui/Modal.vue'
import MorphButton from '@/components/ui/MorphButton.vue'
import { toast } from '@/composables/useToast'
import { useAuthStore } from '@/stores/auth'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import { useUiStore } from '@/stores/ui'
import { RELATION_TEXT, defaultBirth, defaultOptions, normalizeBirth, normalizeOptions, validateBirth, validateOptions } from '@/utils/bazi'
import BirthForm from './BirthForm.vue'
import PillarPreview from './PillarPreview.vue'
import OptionsFields from './OptionsFields.vue'

const ui = useUiStore()
const extras = useSiteExtrasStore()
const auth = useAuthStore()
const name = ref('')
const relation = ref<Relation>('SELF')
const remark = ref('')
const birth = ref<BirthInput>(defaultBirth())
const options = ref<ChartOptions>(defaultOptions())
const error = ref('')
const limitError = ref('')
const editing = computed(() => ui.profileEditor?.profile)

watch(() => ui.profileEditor, (d) => {
  if (!d) return
  const p = d.profile
  name.value = p?.name ?? ''
  relation.value = p?.relation ?? (auth.user?.defaultProfile ? 'FAMILY' : 'SELF')
  remark.value = p?.remark ?? ''
  birth.value = { ...defaultBirth(), ...(p?.birth ?? d.birth ?? {}) }
  options.value = { ...defaultOptions(), ...(p?.options ?? d.options ?? auth.user?.preferences ?? {}) }
  error.value = ''
  limitError.value = ''
})

const close = () => (ui.profileEditor = null)

async function save() {
  const b = normalizeBirth(birth.value)
  const o = normalizeOptions(options.value)
  error.value = (!name.value.trim() ? '请填写档案名称' : validateBirth(b) ?? validateOptions(o)) ?? ''
  if (error.value) return false
  const payload = { name: name.value.trim(), relation: relation.value, birth: b, options: o, remark: remark.value.trim() || null }
  const saved = editing.value
    ? await profileApi.update(editing.value.id, payload)
    : await profileApi.create(payload).catch((e) => {
        if (e instanceof ApiError && e.code === PROFILE_LIMIT_CODE) {
          limitError.value = e.message
          return null
        }
        throw e
      })
  if (!saved) return false
  if (!editing.value && saved.relation === 'SELF' && auth.isLoggedIn && !auth.user?.defaultProfile) {
    await profileApi.setDefault(saved.id).catch(() => null)
  }
  if (auth.isLoggedIn) auth.fetchMe().catch(() => null)
  ui.bump()
  toast(editing.value ? '命盘已更新' : '命盘已保存', 'success')
  window.setTimeout(close, 650)
  return true
}
</script>

<template>
  <Modal :open="!!ui.profileEditor" :title="editing ? '编辑命盘' : '新建命盘'" @close="close">
    <form class="stack" @submit.prevent>
      <div class="grid-2">
        <div class="field">
          <label for="pf-name">档案名称</label>
          <input id="pf-name" v-model="name" class="input" maxlength="32" placeholder="如：本人、母亲" />
        </div>
        <div class="field">
          <label for="pf-rel">关系</label>
          <select id="pf-rel" v-model="relation" class="select">
            <option v-for="(t, k) in RELATION_TEXT" :key="k" :value="k">{{ t }}</option>
          </select>
        </div>
      </div>
      <BirthForm v-model="birth" />
      <OptionsFields v-model="options" />
      <PillarPreview v-if="extras.isOn('BAZI')" :birth="birth" :options="options" />
      <div class="field">
        <label for="pf-remark">备注</label>
        <textarea id="pf-remark" v-model="remark" class="textarea" maxlength="255" placeholder="可选" />
      </div>
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    </form>
    <template #footer>
      <p v-if="limitError" class="notice error limit" role="alert">{{ limitError }}</p>
      <button type="button" class="btn desktop-only" @click="close">取消</button>
      <MorphButton label="保存命盘" :action="save" />
    </template>
  </Modal>
</template>

<style scoped>
.limit { flex: 1 0 100%; margin: 0; }
:global(.overlay footer:has(.limit)) { flex-wrap: wrap; }
</style>
