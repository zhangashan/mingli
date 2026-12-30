<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { AdminUser } from '@/api/admin'
import { contentSwitchesApi } from '@/api/contentSwitches'
import { contentUserGrantsApi, type GrantCategory } from '@/api/contentUserGrants'

const props = defineProps<{ user: AdminUser | null }>()
const emit = defineEmits<{ close: [] }>()

const open = computed(() => !!props.user)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const categories = ref<GrantCategory[]>([])
/** 勾选状态：类别键 → 是否对该用户开放 */
const checked = ref<Record<string, boolean>>({})
/** 板块键 → 板块名称（取自内容显示控制列表，取不到时显示板块键） */
const moduleNames = ref<Record<string, string>>({})
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')

interface Group {
  module: string
  name: string
  items: GrantCategory[]
}

/** 按模块分组；同一类别属于多个模块时在每个模块下各出现一次，勾选状态共用。 */
const groups = computed<Group[]>(() => {
  const map = new Map<string, Group>()
  for (const c of categories.value) {
    const mods = c.modules.length ? c.modules : ['_other']
    for (const m of mods) {
      let g = map.get(m)
      if (!g) {
        g = { module: m, name: m === '_other' ? '其他' : moduleNames.value[m.toUpperCase()] || m, items: [] }
        map.set(m, g)
      }
      g.items.push(c)
    }
  }
  return Array.from(map.values())
})

const grantedCount = computed(() => categories.value.filter((c) => checked.value[c.key]).length)

function accept(all: GrantCategory[], granted: string[]) {
  categories.value = all
  const set = new Set(granted)
  const next: Record<string, boolean> = {}
  for (const c of all) next[c.key] = set.has(c.key)
  checked.value = next
}

async function load() {
  if (!props.user) return
  const id = props.user.id
  loading.value = true
  error.value = ''
  categories.value = []
  checked.value = {}
  try {
    const [grants, switches] = await Promise.all([
      contentUserGrantsApi.get(id),
      contentSwitchesApi.list().catch(() => []),
    ])
    if (props.user?.id !== id) return
    const names: Record<string, string> = {}
    for (const s of switches) for (const m of s.modules || []) names[m.module.toUpperCase()] = m.name
    moduleNames.value = names
    accept(grants.allCategories, grants.categories)
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

watch(() => props.user?.id, (id) => {
  if (id != null) load()
})

function setAll(on: boolean) {
  for (const c of categories.value) checked.value[c.key] = on
}

function setGroup(g: Group, on: boolean) {
  for (const c of g.items) checked.value[c.key] = on
}

async function save() {
  if (!props.user || saving.value) return
  saving.value = true
  try {
    const keys = categories.value.filter((c) => checked.value[c.key]).map((c) => c.key)
    const saved = await contentUserGrantsApi.save(props.user.id, keys)
    if (saved.allCategories.length) accept(saved.allCategories, saved.categories)
    ElMessage.success('已保存「' + props.user.username + '」的内容开放设置')
    emit('close')
  } catch {
    /* 错误已由请求层提示，保留弹窗便于重试 */
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="open"
    :title="user ? '内容开放 · ' + user.nickname + '（' + user.username + '）' : '内容开放'"
    width="720px"
    :close-on-click-modal="!saving"
    @close="!saving && emit('close')"
  >
    <div v-loading="loading" class="grants">
      <el-alert type="info" show-icon :closable="false" class="mb">
        所有用户默认不开放这些内容类别。勾选即为对该用户开放；只有「内容显示控制」中为显示、且在这里对该用户开放的类别，该用户才能看到。
        全局已隐藏的类别即使开放，该用户也看不到。保存时整体提交当前勾选结果。
      </el-alert>
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
      <template v-if="!error && categories.length">
        <div class="toolbar">
          <span class="muted small">已开放 {{ grantedCount }} / {{ categories.length }} 个类别</span>
          <span>
            <el-button size="small" :disabled="saving" @click="setAll(true)">全部开放</el-button>
            <el-button size="small" :disabled="saving" @click="setAll(false)">全部不开放</el-button>
          </span>
        </div>
        <section v-for="g in groups" :key="g.module" class="group">
          <div class="group-head">
            <b>{{ g.name }}</b>
            <span>
              <el-button link type="primary" size="small" :disabled="saving" @click="setGroup(g, true)">本模块全选</el-button>
              <el-button link size="small" :disabled="saving" @click="setGroup(g, false)">本模块全不选</el-button>
            </span>
          </div>
          <div class="items">
            <label v-for="c in g.items" :key="g.module + ':' + c.key" class="item" :class="{ hidden: c.hidden }">
              <el-checkbox v-model="checked[c.key]" :disabled="saving">{{ c.name }}</el-checkbox>
              <el-tag v-if="c.hidden" type="danger" size="small" class="ml">全局已隐藏，开放后也不显示</el-tag>
              <span v-else class="muted small ml">全局显示中</span>
            </label>
          </div>
        </section>
      </template>
      <el-empty v-else-if="!loading && !error" description="暂无内容类别" />
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading || !!error || !categories.length" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.mb { margin-bottom: 12px; }
.ml { margin-left: 6px; }
.toolbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
.group { border: 1px solid var(--el-border-color-lighter); border-radius: 6px; padding: 8px 12px; margin-bottom: 10px; }
.group-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 4px; }
.items { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 2px 12px; }
.item { display: flex; align-items: center; flex-wrap: wrap; }
.item.hidden :deep(.el-checkbox__label) { color: var(--el-text-color-secondary); }
</style>
