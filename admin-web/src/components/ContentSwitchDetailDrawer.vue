<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { contentSwitchesApi, type ContentDetail, type ContentItem, type ContentSwitch } from '@/api/contentSwitches'

const props = defineProps<{ category: ContentSwitch | null; module: string }>()
const emit = defineEmits<{ close: [] }>()

const open = computed(() => !!props.category)
const loading = ref(false)
const error = ref('')
const detail = ref<ContentDetail | null>(null)
const moduleFilter = ref('')
const keyword = ref('')
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
let seq = 0

async function load() {
  if (!props.category) return
  const mine = ++seq
  loading.value = true
  error.value = ''
  try {
    const d = await contentSwitchesApi.items(props.category.key)
    if (mine === seq) detail.value = d
  } catch (e) {
    if (mine === seq) error.value = errText(e)
  } finally {
    if (mine === seq) loading.value = false
  }
}

watch(
  () => [props.category?.key, props.module] as const,
  ([key]) => {
    if (!key) return
    moduleFilter.value = props.module || ''
    keyword.value = ''
    if (detail.value?.key !== key) detail.value = null
    load()
  },
  { immediate: true },
)

const modules = computed(() => detail.value?.modules ?? props.category?.modules ?? [])
const total = computed(() => detail.value?.items.length ?? props.category?.count ?? 0)

function haystack(it: ContentItem) {
  return [it.id, it.title, it.text, it.plainText, it.condition, it.source, it.moduleName, it.kindName,
    ...it.citations.flatMap((c) => [c.book, c.chapter, c.quote]), ...it.categories.map((c) => c.name)]
    .filter(Boolean)
    .join('\n')
    .toLowerCase()
}

const filtered = computed(() => {
  const items = detail.value?.items ?? []
  const kw = keyword.value.trim().toLowerCase()
  return items.filter((it) => (!moduleFilter.value || it.module === moduleFilter.value) && (!kw || haystack(it).includes(kw)))
})

const others = (it: ContentItem) => it.categories.filter((c) => c.key !== detail.value?.key)
const citeLabel = (c: { book: string | null; chapter: string | null }) => [c.book, c.chapter].filter(Boolean).join(' · ')
</script>

<template>
  <el-drawer :model-value="open" size="760px" :title="category ? '内容详情 · ' + category.name : '内容详情'" @close="emit('close')">
    <div v-loading="loading" class="detail">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb">
        <el-button link type="primary" @click="load">重试</el-button>
      </el-alert>
      <template v-if="category">
        <el-descriptions :column="2" border size="small" class="mb">
          <el-descriptions-item label="类别">
            <b>{{ detail?.name || category.name }}</b> <code class="muted small">{{ category.key }}</code>
          </el-descriptions-item>
          <el-descriptions-item label="当前状态">
            <el-tag size="small" :type="category.hidden ? 'danger' : 'success'">
              {{ category.hidden ? '已隐藏' : '显示中' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="类别说明" :span="2">{{ detail?.description || category.description }}</el-descriptions-item>
          <el-descriptions-item label="条目数">{{ total }}</el-descriptions-item>
          <el-descriptions-item label="涉及板块">
            <el-tag v-for="m in modules" :key="m.module" size="small" type="info" class="tag">{{ m.name }} {{ m.count }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>

        <div class="filters mb">
          <el-radio-group v-model="moduleFilter" size="small">
            <el-radio-button value="">全部 {{ total }}</el-radio-button>
            <el-radio-button v-for="m in modules" :key="m.module" :value="m.module">{{ m.name }} {{ m.count }}</el-radio-button>
          </el-radio-group>
          <el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索标题、原文、白话、出处、编码" class="kw" />
        </div>
        <div class="muted small mb">
          当前显示 {{ filtered.length }} 条<span v-if="filtered.length !== total">（共 {{ total }} 条）</span>。
          同一条目属于多个类别时会标出其他类别；其中任一类别隐藏，该条目就不显示。
        </div>

        <el-empty v-if="detail && !filtered.length" description="没有符合条件的条目" />
        <div v-for="(it, idx) in filtered" :key="it.id" class="item">
          <div class="item-head">
            <span class="idx">{{ idx + 1 }}</span>
            <el-tag size="small" type="info">{{ it.moduleName }}</el-tag>
            <el-tag size="small" :type="it.kind === 'SUPPLEMENT' ? 'warning' : 'info'" effect="plain">{{ it.kindName }}</el-tag>
            <b class="title">{{ it.title || it.id }}</b>
            <code class="muted small id">{{ it.id }}</code>
          </div>
          <div v-if="it.condition" class="line"><span class="label">适用</span><span>{{ it.condition }}</span></div>
          <div v-if="it.text" class="line"><span class="label">原文</span><span class="text">{{ it.text }}</span></div>
          <div v-if="it.plainText && it.plainText !== it.text" class="line"><span class="label">白话</span><span class="plain">{{ it.plainText }}</span></div>
          <div v-for="(c, ci) in it.citations" :key="ci" class="line">
            <span class="label">{{ ci === 0 ? '出处' : '' }}</span>
            <span>
              <span v-if="citeLabel(c)" class="src">{{ citeLabel(c) }}</span>
              <span v-if="c.quote" class="quote">「{{ c.quote }}」</span>
            </span>
          </div>
          <div v-if="!it.citations.length && it.source" class="line"><span class="label">出处</span><span class="src">{{ it.source }}</span></div>
          <div v-if="others(it).length" class="line">
            <span class="label">同属</span>
            <span>
              <el-tag v-for="c in others(it)" :key="c.key" size="small" :type="c.hidden ? 'danger' : 'info'" effect="plain" class="tag">
                {{ c.name }}{{ c.hidden ? '（已隐藏）' : '' }}
              </el-tag>
            </span>
          </div>
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
.mb { margin-bottom: 12px; }
.tag { margin: 2px 6px 2px 0; }
.filters { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.kw { width: 280px; }
.item { border: 1px solid #e6e0d4; border-radius: 6px; padding: 8px 12px; margin-bottom: 8px; background: #fff; font-size: 13px; line-height: 1.6; }
.item-head { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-bottom: 4px; }
.idx { color: #8a8175; font-size: 12px; min-width: 22px; }
.title { font-size: 14px; }
.id { margin-left: auto; }
.line { display: flex; gap: 8px; }
.label { flex: 0 0 32px; color: #8a8175; font-size: 12px; }
.text { white-space: pre-line; }
.plain { white-space: pre-line; color: #4a443d; }
.src { color: #6b6258; margin-right: 6px; }
.quote { color: #2b2723; }
</style>
