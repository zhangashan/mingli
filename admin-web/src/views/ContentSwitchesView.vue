<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { contentSwitchesApi, type ContentSwitch } from '@/api/contentSwitches'

const list = ref<ContentSwitch[]>([])
const loading = ref(false)
const error = ref('')
const saving = reactive<Record<string, boolean>>({})
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

async function load() {
  loading.value = true
  error.value = ''
  try {
    list.value = await contentSwitchesApi.list()
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

/** el-switch 切换后触发：此时 row.hidden 已是新值 */
async function onToggle(row: ContentSwitch) {
  const next = row.hidden
  if (next) {
    try {
      await ElMessageBox.confirm(
        '确定隐藏「' + row.name + '」吗？此后新生成的测算结果将不再包含这一类的 ' + row.count + ' 条内容。SEO 静态古籍导读页不受影响，需另行重新构建。',
        '隐藏内容',
        { type: 'warning', confirmButtonText: '确认隐藏', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' },
      )
    } catch {
      row.hidden = false
      return
    }
  }
  saving[row.key] = true
  try {
    const saved = await contentSwitchesApi.update(row.key, next)
    Object.assign(row, saved)
    ElMessage.success('「' + row.name + '」已' + (saved.hidden ? '隐藏' : '恢复显示'))
  } catch (e) {
    row.hidden = !next
    ElMessage.error('保存「' + row.name + '」失败，已恢复原状态' + (e instanceof Error && e.message ? '：' + e.message : ''))
  } finally {
    saving[row.key] = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <el-card shadow="never" v-loading="loading">
      <template #header>
        <div class="card-head">
          <b>内容显示控制</b>
          <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>
      <p class="muted small">每个类别一个隐藏开关，默认关闭（内容照常显示）。打开后立即对新生成的测算结果、深度报告和 PDF 生效，已保存的历史记录不变。同一条目可能属于多个类别，任一类别隐藏即不显示。</p>
      <el-alert type="warning" show-icon :closable="false" class="mb" title="SEO 静态古籍导读页不受这里的开关控制">
        6 个公开的古籍导读页默认收录 20 条「旧说摘录」，在这里隐藏后，这些页面仍会公开显示。如需隐藏，请在构建用户站前端时设置环境变量
        SEO_HIDE_CONTENT（填逗号分隔的类别键，如 SEO_HIDE_CONTENT=SHENSHA,DEATH_DATE npm run build），重新构建并发布。
      </el-alert>
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
      <el-table :data="list" row-key="key" stripe empty-text="暂无内容类别">
        <el-table-column label="类别" min-width="240">
          <template #default="{ row }">
            <b>{{ row.name }}</b> <code class="muted small">{{ row.key }}</code>
            <div class="muted small">{{ row.description }}</div>
          </template>
        </el-table-column>
        <el-table-column label="条目数" width="90"><template #default="{ row }">{{ row.count }}</template></el-table-column>
        <el-table-column label="涉及板块" min-width="260">
          <template #default="{ row }">
            <el-tag v-for="m in (row as ContentSwitch).modules" :key="m.module" size="small" type="info" class="tag">{{ m.name }} {{ m.count }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="隐藏" width="170">
          <template #default="{ row }">
            <el-switch
              v-model="row.hidden"
              :loading="!!saving[row.key]"
              :disabled="!!saving[row.key]"
              inline-prompt
              active-text="隐"
              inactive-text="显"
              :aria-label="'隐藏' + row.name"
              @change="onToggle(row as ContentSwitch)"
            />
            <span class="ml small" :class="row.hidden ? 'off' : 'on'">{{ saving[row.key] ? '保存中…' : row.hidden ? '已隐藏' : '显示中' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="150"><template #default="{ row }">{{ fmtTime(row.updatedAt) }}</template></el-table-column>
        <el-table-column label="更新人" width="100"><template #default="{ row }">{{ row.updatedBy || '—' }}</template></el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 8px; }
.tag { margin: 2px 6px 2px 0; }
.on { color: #2e7d32; }
.off { color: #c62828; }
</style>
