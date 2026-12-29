<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { readingApi, type BirthInput, type SanmingRequest, type Chart, type ChartOptions, type SanmingResult } from '@/api'
import { useReadingStore } from '@/stores/reading'
import Loader from '@/components/ui/Loader.vue'
import SanmingBoard from './SanmingBoard.vue'

const props = defineProps<{
  /** 已保存推算记录的 recordId；有值时只传 chartId，否则改传 profileId / birth */
  recordId?: number | null
  profileId?: number | null
  birth?: BirthInput | null
  options?: ChartOptions | null
  /** 已知命盘（用于判断是否缺时柱） */
  chart?: Chart | null
  /** 属于当前八字结果时，未保存的命盘凭续看凭证免重复扣次 */
  inReading?: boolean
}>()
const readingStore = useReadingStore()

const result = ref<SanmingResult | null>(null)
const loading = ref(false)
const error = ref('')
let seq = 0

const sourceKey = computed(() => JSON.stringify([props.recordId ?? null, props.profileId ?? null, props.birth ?? null, props.options ?? null]))

async function load() {
  const id = ++seq
  loading.value = true
  error.value = ''
  try {
    const payload: SanmingRequest = props.recordId
      ? { chartId: props.recordId }
      : props.profileId
        ? { profileId: props.profileId }
        : { birth: props.birth ?? null, options: props.options ?? undefined }
    const data = await readingApi.sanming(payload, props.inReading && !payload.chartId ? { readingPass: readingStore.currentPass() } : {})
    if (id === seq) result.value = data
  } catch (e) {
    if (id === seq) {
      result.value = null
      error.value = e instanceof Error ? e.message : '加载失败'
    }
  } finally {
    if (id === seq) loading.value = false
  }
}

watch(sourceKey, () => load(), { immediate: true })
</script>

<template>
  <Loader v-if="loading && !result" />
  <section v-else-if="error" class="card empty">
    <h2>无法加载《三命通会》参考</h2>
    <p>{{ error }}</p>
    <button type="button" class="btn" @click="load">重试</button>
  </section>
  <SanmingBoard v-else-if="result" :result="result" :chart="chart" :class="{ busy: loading }" />
</template>

<style scoped>
.busy { opacity: 0.6; }
.empty { display: flex; flex-direction: column; align-items: flex-start; gap: 10px; }
</style>
