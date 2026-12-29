<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { modulesApi, type ModuleKey, type ModuleSwitch } from '@/api/modules'
import MockAlert from '@/components/MockAlert.vue'

const list = ref<ModuleSwitch[]>([])
const loading = ref(false)
const error = ref('')
/** 正在保存的板块 */
const saving = reactive<Partial<Record<ModuleKey, boolean>>>({})
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

async function load() {
  loading.value = true
  error.value = ''
  try {
    list.value = await modulesApi.list()
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

/** el-switch 切换后触发：此时 row.enabled 已是新值 */
async function onToggle(row: ModuleSwitch) {
  const next = row.enabled
  if (!next) {
    try {
      await ElMessageBox.confirm(
        '确定关闭「' + row.name + '」吗？关闭后用户站该板块将不可用，用户无法进入或使用该板块。',
        '关闭板块',
        { type: 'warning', confirmButtonText: '确认关闭', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' },
      )
    } catch {
      row.enabled = true
      return
    }
  }
  saving[row.key] = true
  try {
    const saved = await modulesApi.update(row.key, { enabled: next })
    Object.assign(row, saved)
    ElMessage.success('「' + row.name + '」已' + (saved.enabled ? '开启' : '关闭'))
  } catch (e) {
    row.enabled = !next
    ElMessage.error('保存「' + row.name + '」失败，已恢复原状态' + (e instanceof Error && e.message ? '：' + e.message : ''))
  } finally {
    saving[row.key] = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <MockAlert scope="功能开关数据" />
    <el-card shadow="never" v-loading="loading">
      <template #header>
        <div class="card-head">
          <b>板块功能开关</b>
          <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>
      <p class="muted small">每个板块独立控制。关闭后用户站对应板块不可用；重新开启后恢复。</p>
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
      <el-table :data="list" row-key="key" stripe empty-text="暂无板块">
        <el-table-column label="板块" min-width="160">
          <template #default="{ row }"><b>{{ row.name }}</b> <small class="muted">{{ row.key }}</small></template>
        </el-table-column>
        <el-table-column label="状态" width="160">
          <template #default="{ row }">
            <el-switch
              v-model="row.enabled"
              :loading="!!saving[(row as ModuleSwitch).key]"
              :disabled="!!saving[(row as ModuleSwitch).key]"
              inline-prompt
              active-text="开"
              inactive-text="关"
              :aria-label="row.name + '开关'"
              @change="onToggle(row as ModuleSwitch)"
            />
            <span class="ml small" :class="row.enabled ? 'on' : 'off'">{{ saving[(row as ModuleSwitch).key] ? '保存中…' : row.enabled ? '已开启' : '已关闭' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170"><template #default="{ row }">{{ fmtTime(row.updatedAt) }}</template></el-table-column>
        <el-table-column label="更新人" width="120"><template #default="{ row }">{{ row.updatedBy || '—' }}</template></el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 8px; }
.on { color: #2e7d32; }
.off { color: #c62828; }
</style>
