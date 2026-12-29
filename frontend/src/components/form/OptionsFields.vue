<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import type { ChartOptions, ChildrenSchool } from '@/api'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import { useMetaStore } from '@/stores/meta'
import { SCHOOL_FULL } from '@/utils/bazi'

const model = defineModel<ChartOptions>({ required: true })
/** 仅允许从出生地字典中选择（用于 PUT /users/me 默认出生地，后端不接受 code: null + 手填经度） */
const props = withDefaults(defineProps<{ dictionaryOnly?: boolean; hideSchool?: boolean }>(), { dictionaryOnly: false, hideSchool: false })
const meta = useMetaStore()
const uid = useId()
const province = ref('')
const custom = ref(false)
const customLng = ref<number | null>(null)

const patch = (p: Partial<ChartOptions>) => (model.value = { ...model.value, ...p })
const solar = computed({ get: () => model.value.trueSolarTime, set: (v) => patch({ trueSolarTime: v }) })
const shishang = computed({
  get: () => model.value.childrenSchool === 'DITIAN_SHISHANG',
  set: (v) => patch({ childrenSchool: (v ? 'DITIAN_SHISHANG' : 'ZHENQUAN_GUANSHA') as ChildrenSchool }),
})

watch(() => model.value.trueSolarTime, (v) => v && meta.loadBirthplaces(), { immediate: true })
watch([() => model.value.birthplace, () => meta.birthplaces], ([bp]) => {
  if (!bp) return
  if (bp.code) {
    const p = meta.birthplaces.find((x) => x.children.some((c) => c.code === bp.code))
    if (p) province.value = p.code
  } else if (props.dictionaryOnly) {
    custom.value = false
    customLng.value = null
    patch({ birthplace: null })
  } else {
    custom.value = true
    customLng.value = bp.longitude
  }
}, { immediate: true })

const cities = computed(() => meta.birthplaces.find((p) => p.code === province.value)?.children ?? [])
function onProvince() {
  patch({ birthplace: null })
}
function onCity(e: Event) {
  const code = (e.target as HTMLSelectElement).value
  const p = meta.birthplaces.find((x) => x.code === province.value)
  const c = p?.children.find((x) => x.code === code)
  patch({ birthplace: p && c ? { code: c.code, name: p.name === c.name ? c.name : p.name + c.name, longitude: c.longitude } : null })
}
function onLng() {
  const v = customLng.value
  const ok = typeof v === 'number' && v >= -180 && v <= 180
  patch({ birthplace: ok ? { code: null, name: `东经 ${v}°`, longitude: v } : null })
}
function toggleCustom() {
  custom.value = !custom.value
  patch({ birthplace: null })
  customLng.value = null
}
</script>

<template>
  <div class="opts">
    <div class="opt">
      <div>
        <div class="name">真太阳时</div>
        <div class="muted small">{{ solar ? '按出生地经度校正出生时间' : '默认关闭，按北京时间排盘' }}</div>
      </div>
      <JellySwitch v-model="solar" label="开启真太阳时" />
    </div>
    <div v-if="solar" class="place">
      <template v-if="!custom || dictionaryOnly">
        <div class="field">
          <label :for="uid + 'prov'">出生省份</label>
          <select :id="uid + 'prov'" v-model="province" class="select" @change="onProvince">
            <option value="" disabled>选择省份</option>
            <option v-for="p in meta.birthplaces" :key="p.code" :value="p.code">{{ p.name }}</option>
          </select>
        </div>
        <div class="field">
          <label :for="uid + 'city'">出生城市</label>
          <select :id="uid + 'city'" class="select" :value="model.birthplace?.code ?? ''" :disabled="!province" @change="onCity">
            <option value="" disabled>选择城市</option>
            <option v-for="c in cities" :key="c.code" :value="c.code">{{ c.name }}（{{ c.longitude }}°E）</option>
          </select>
        </div>
      </template>
      <div v-else-if="!dictionaryOnly" class="field full">
        <label :for="uid + 'lng'">出生地经度（东经为正）</label>
        <input :id="uid + 'lng'" v-model.number="customLng" class="input" type="number" step="0.01" min="-180" max="180" placeholder="例如 106.71" @input="onLng" />
      </div>
      <button v-if="!dictionaryOnly" type="button" class="link full" @click="toggleCustom">{{ custom ? '改为选择省市' : '找不到出生地？直接输入经度' }}</button>
    </div>
    <div v-if="!hideSchool" class="opt">
      <div>
        <div class="name">子女星流派</div>
        <div class="muted small">{{ SCHOOL_FULL[model.childrenSchool] }}</div>
      </div>
      <JellySwitch v-model="shishang" label="子女星流派：开启为食伤派，关闭为官煞派" on-text="食伤派" off-text="官煞派" />
    </div>
  </div>
</template>

<style scoped>
.opts { display: flex; flex-direction: column; gap: 12px; }
.opt { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 14px; border: 1px solid var(--line); border-radius: var(--r-s); background: #fffdf8; }
.name { font-family: var(--serif); font-weight: 600; }
.place { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; padding: 12px 14px; background: var(--jade-bg); border-radius: var(--r-s); }
.full { grid-column: 1 / -1; }
.link { justify-self: start; border: 0; background: none; color: var(--jade); font-size: 13px; padding: 4px 0; text-decoration: underline; text-underline-offset: 3px; }
@media (max-width: 860px) { .place { grid-template-columns: 1fr; } .link { min-height: 44px; } }
</style>
