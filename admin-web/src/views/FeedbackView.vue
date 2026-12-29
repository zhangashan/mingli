<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
  FEEDBACK_NOTE_MAX,
  FEEDBACK_STATUS_NAMES,
  FEEDBACK_TYPE_NAMES,
  feedbackApi,
  feedbackSummary,
  feedbackUserLabel,
  type Feedback,
  type FeedbackStatus,
  type FeedbackType,
} from '@/api/feedback'
import { useFeedbackBadgeStore } from '@/stores/feedbackBadge'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')
const badge = useFeedbackBadgeStore()

const filters = reactive<{ status: '' | FeedbackStatus; type: '' | FeedbackType; keyword: string; range: [string, string] | null }>({ status: '', type: '', keyword: '', range: null })
const page = ref(0)
const rows = ref<Feedback[]>([])
const total = ref(0)
const loading = ref(false)
const loadError = ref('')

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await feedbackApi.list({
      status: filters.status || undefined,
      type: filters.type || undefined,
      keyword: filters.keyword.trim() || undefined,
      from: filters.range?.[0] || undefined,
      to: filters.range?.[1] || undefined,
      page: page.value,
      size: SIZE,
    })
    rows.value = res.list
    total.value = res.total
    if (!res.list.length && page.value > 0) {
      page.value -= 1
      return load()
    }
  } catch (e) {
    loadError.value = errText(e)
  } finally {
    loading.value = false
  }
}
function search() {
  page.value = 0
  load()
}
function resetFilters() {
  Object.assign(filters, { status: '', type: '', keyword: '', range: null })
  search()
}
const currentPage = computed({
  get: () => page.value + 1,
  set: (p: number) => {
    page.value = Math.max(0, p - 1)
    load()
  },
})

const typeTag = (t: FeedbackType) => (t === 'BUG' ? 'danger' : t === 'SUGGESTION' ? 'success' : 'info')
const statusTag = (s: FeedbackStatus) => (s === 'NEW' ? 'warning' : 'success')

/* 详情抽屉 */
const drawerVisible = ref(false)
const detail = ref<Feedback | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
const note = ref('')
const saving = ref(false)
const noteLen = computed(() => [...note.value].length)

async function openDetail(row: Feedback) {
  drawerVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = row
  note.value = row.adminNote || ''
  try {
    const d = await feedbackApi.get(row.id)
    detail.value = d
    note.value = d.adminNote || ''
  } catch (e) {
    detailError.value = errText(e)
  } finally {
    detailLoading.value = false
  }
}

async function afterChange(d: Feedback, msg: string) {
  detail.value = d
  note.value = d.adminNote || ''
  ElMessage.success(msg)
  await Promise.all([load(), badge.refresh()])
}

async function saveNote() {
  if (!detail.value) return
  if (noteLen.value > FEEDBACK_NOTE_MAX) {
    ElMessage.error('内部备注不能超过 ' + FEEDBACK_NOTE_MAX + ' 字')
    return
  }
  saving.value = true
  try {
    await afterChange(await feedbackApi.update(detail.value.id, { adminNote: note.value.trim() }), '内部备注已保存')
  } catch (e) {
    ElMessage.error(errText(e))
  } finally {
    saving.value = false
  }
}

async function setStatus(status: FeedbackStatus) {
  if (!detail.value) return
  if (noteLen.value > FEEDBACK_NOTE_MAX) {
    ElMessage.error('内部备注不能超过 ' + FEEDBACK_NOTE_MAX + ' 字')
    return
  }
  saving.value = true
  try {
    // 同时保存当前备注，避免改状态时丢失未保存的备注
    await afterChange(await feedbackApi.update(detail.value.id, { status, adminNote: note.value.trim() }), status === 'HANDLED' ? '已标记为已处理' : '已重新标为未处理')
  } catch (e) {
    ElMessage.error(errText(e))
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  load()
  badge.refresh()
})
</script>

<template>
  <div>
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <b>留言反馈</b>
          <el-button :icon="Refresh" :disabled="loading" @click="load(); badge.refresh()">刷新</el-button>
        </div>
      </template>
      <el-form inline class="mb" @submit.prevent="search">
        <el-form-item label="状态">
          <el-select v-model="filters.status" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="(n, k) in FEEDBACK_STATUS_NAMES" :key="k" :label="n" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="filters.type" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="(n, k) in FEEDBACK_TYPE_NAMES" :key="k" :label="n" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="filters.keyword" clearable placeholder="内容、联系方式或用户名" style="width: 220px" @clear="search" />
        </el-form-item>
        <el-form-item label="日期范围">
          <el-date-picker v-model="filters.range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" style="width: 260px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="mb" />
      <el-table :data="rows" v-loading="loading" stripe empty-text="暂无留言" class="clickable" @row-click="(row: Feedback) => openDetail(row)">
        <el-table-column label="时间" width="150"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
        <el-table-column label="用户" width="190"><template #default="{ row }"><span class="plain">{{ feedbackUserLabel(row as Feedback) }}</span></template></el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }"><el-tag :type="typeTag(row.type)" size="small">{{ FEEDBACK_TYPE_NAMES[row.type as FeedbackType] || row.type }}</el-tag></template>
        </el-table-column>
        <el-table-column label="内容摘要" min-width="300"><template #default="{ row }"><span class="plain">{{ feedbackSummary(row.content) }}</span></template></el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><el-tag :type="statusTag(row.status)" size="small">{{ FEEDBACK_STATUS_NAMES[row.status as FeedbackStatus] || row.status }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }"><el-button link type="primary" @click.stop="openDetail(row as Feedback)">查看</el-button></template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="currentPage" :page-size="SIZE" :total="total" layout="total, prev, pager, next" background />
      </div>
    </el-card>

    <el-drawer v-model="drawerVisible" :title="detail ? '留言详情 #' + detail.id : '留言详情'" size="560px">
      <div v-loading="detailLoading">
        <el-alert v-if="detailError" :title="detailError" type="error" show-icon :closable="false" class="mb" />
        <template v-if="detail">
          <el-descriptions :column="1" border label-width="90px">
            <el-descriptions-item label="时间">{{ fmtTime(detail.createdAt) }}</el-descriptions-item>
            <el-descriptions-item label="用户"><span class="plain">{{ feedbackUserLabel(detail) }}</span></el-descriptions-item>
            <el-descriptions-item label="类型"><el-tag :type="typeTag(detail.type)" size="small">{{ FEEDBACK_TYPE_NAMES[detail.type] || detail.type }}</el-tag></el-descriptions-item>
            <el-descriptions-item label="状态"><el-tag :type="statusTag(detail.status)" size="small">{{ FEEDBACK_STATUS_NAMES[detail.status] || detail.status }}</el-tag></el-descriptions-item>
            <el-descriptions-item label="处理时间">{{ fmtTime(detail.handledAt) }}</el-descriptions-item>
            <el-descriptions-item label="处理人"><span class="plain">{{ detail.handledByName || '—' }}</span></el-descriptions-item>
            <el-descriptions-item label="提交 IP"><span class="plain">{{ detail.ip || '—' }}</span></el-descriptions-item>
            <el-descriptions-item label="联系方式"><span class="plain">{{ detail.contact || '—' }}</span></el-descriptions-item>
            <el-descriptions-item label="留言内容"><div class="plain content">{{ detail.content }}</div></el-descriptions-item>
          </el-descriptions>
          <div class="note-block">
            <div class="note-label">内部备注</div>
            <el-input v-model="note" type="textarea" :rows="4" placeholder="仅管理员可见的处理备注" />
            <div class="small" :class="noteLen > FEEDBACK_NOTE_MAX ? 'over' : 'muted'">{{ noteLen }} / {{ FEEDBACK_NOTE_MAX }}</div>
          </div>
          <div class="actions">
            <el-button type="primary" :loading="saving" :disabled="saving" @click="saveNote">保存</el-button>
            <el-button v-if="detail.status === 'NEW'" type="success" :disabled="saving" @click="setStatus('HANDLED')">标记已处理</el-button>
            <el-button v-else type="warning" :disabled="saving" @click="setStatus('NEW')">重新标为未处理</el-button>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
.plain { white-space: pre-wrap; word-break: break-word; }
.content { line-height: 1.7; }
:deep(.el-descriptions__label) { white-space: nowrap; width: 90px; }
.clickable :deep(.el-table__row) { cursor: pointer; }
.note-block { margin-top: 16px; }
.note-label { font-weight: 600; margin-bottom: 6px; }
.over { color: var(--el-color-danger); }
.actions { display: flex; gap: 8px; margin-top: 12px; }
</style>
