<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { ApiError } from '@/api/http'
import {
  ANNOUNCEMENT_CONTENT_MAX,
  ANNOUNCEMENT_STATUS_NAMES,
  ANNOUNCEMENT_TITLE_MAX,
  ANNOUNCEMENT_TYPE_NAMES,
  announcementApi,
  charCount,
  type Announcement,
  type AnnouncementStatus,
  type AnnouncementType,
} from '@/api/announcements'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

const filters = reactive<{ keyword: string; type: '' | AnnouncementType; status: '' | AnnouncementStatus }>({ keyword: '', type: '', status: '' })
const page = ref(0)
const rows = ref<Announcement[]>([])
const total = ref(0)
const loading = ref(false)
const loadError = ref('')

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await announcementApi.list({
      keyword: filters.keyword.trim() || undefined,
      type: filters.type || undefined,
      status: filters.status || undefined,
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
  filters.keyword = ''
  filters.type = ''
  filters.status = ''
  search()
}
const currentPage = computed({
  get: () => page.value + 1,
  set: (p: number) => {
    page.value = Math.max(0, p - 1)
    load()
  },
})

const typeTag = (t: AnnouncementType) => (t === 'IMPORTANT' ? 'danger' : t === 'MAINTENANCE' ? 'warning' : 'info')
const statusTag = (s: AnnouncementStatus) => (s === 'PUBLISHED' ? 'success' : s === 'DRAFT' ? 'info' : 'warning')

/* 按钮可用性跟随状态（契约 9.2 状态流转） */
const canPublish = (r: Announcement) => r.status === 'DRAFT' || r.status === 'OFFLINE'
const canOffline = (r: Announcement) => r.status === 'PUBLISHED'
const canDelete = (r: Announcement) => r.status === 'DRAFT'

/* 新增 / 编辑 */
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const formError = ref('')
const form = reactive({ title: '', content: '', type: 'NORMAL' as AnnouncementType, pinned: false, startAt: '' as string, endAt: '' as string })
const titleLen = computed(() => charCount(form.title.trim()))
const contentLen = computed(() => charCount(form.content.trim()))

function openCreate() {
  editingId.value = null
  Object.assign(form, { title: '', content: '', type: 'NORMAL', pinned: false, startAt: '', endAt: '' })
  formError.value = ''
  dialogVisible.value = true
}
function toInputTime(s: string | null) {
  return s ? s.slice(0, 19) : ''
}
function openEdit(r: Announcement) {
  editingId.value = r.id
  Object.assign(form, { title: r.title, content: r.content, type: r.type, pinned: r.pinned, startAt: toInputTime(r.startAt), endAt: toInputTime(r.endAt) })
  formError.value = ''
  dialogVisible.value = true
}

function validate(): string {
  if (!form.title.trim()) return '请填写公告标题'
  if (titleLen.value > ANNOUNCEMENT_TITLE_MAX) return '公告标题不能超过 ' + ANNOUNCEMENT_TITLE_MAX + ' 字'
  if (!form.content.trim()) return '请填写公告内容'
  if (contentLen.value > ANNOUNCEMENT_CONTENT_MAX) return '公告内容不能超过 ' + ANNOUNCEMENT_CONTENT_MAX + ' 字'
  if (form.startAt && form.endAt && !(form.startAt < form.endAt)) return '开始时间必须早于结束时间'
  return ''
}

/** 公告相关错误码的中文提示 */
function announcementErrorText(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.code === 40905) return '只能删除草稿状态的公告，已发布或已下线的公告请保留记录'
    if (e.code === 40906) return '草稿尚未发布，不能下线'
    if (e.code === 40001) {
      const detail = e.errors.map((x) => x.reason).join('；') || e.message
      if (/控制字符|不可见字符/.test(detail)) return '内容含有非法字符（控制字符或不可见字符），请删除后重试：' + detail
      return detail
    }
  }
  return errText(e)
}

async function save() {
  const msg = validate()
  if (msg) {
    formError.value = msg
    return
  }
  formError.value = ''
  saving.value = true
  const isEdit = editingId.value !== null
  const body = {
    title: form.title.trim(),
    content: form.content.trim(),
    type: form.type,
    pinned: form.pinned,
    // 修改时用空字符串清除时间；新增时留空传 null
    startAt: form.startAt || (isEdit ? '' : null),
    endAt: form.endAt || (isEdit ? '' : null),
  }
  try {
    if (isEdit) await announcementApi.update(editingId.value as number, body)
    else await announcementApi.create(body)
    ElMessage.success(isEdit ? '公告已保存' : '草稿已创建')
    dialogVisible.value = false
    await load()
  } catch (e) {
    formError.value = announcementErrorText(e)
  } finally {
    saving.value = false
  }
}

const acting = ref<number | null>(null)
async function run(r: Announcement, fn: () => Promise<unknown>, ok: string) {
  acting.value = r.id
  try {
    await fn()
    ElMessage.success(ok)
  } catch (e) {
    ElMessage.error(announcementErrorText(e))
  } finally {
    acting.value = null
    await load()
  }
}
async function publish(r: Announcement) {
  if (!canPublish(r)) return
  const republish = r.status === 'OFFLINE'
  try {
    await ElMessageBox.confirm('确定' + (republish ? '重新发布' : '发布') + '公告「' + r.title + '」吗？发布后在生效时间内会展示在用户站。', republish ? '重新发布公告' : '发布公告', { type: 'info', confirmButtonText: '发布', cancelButtonText: '取消' })
  } catch {
    return
  }
  await run(r, () => announcementApi.publish(r.id), '公告已发布')
}
async function offline(r: Announcement) {
  if (!canOffline(r)) return
  try {
    await ElMessageBox.confirm('确定下线公告「' + r.title + '」吗？下线后用户站不再展示，可稍后重新发布。', '下线公告', { type: 'warning', confirmButtonText: '下线', cancelButtonText: '取消' })
  } catch {
    return
  }
  await run(r, () => announcementApi.offline(r.id), '公告已下线')
}
async function remove(r: Announcement) {
  if (!canDelete(r)) return
  try {
    await ElMessageBox.confirm('确定删除草稿「' + r.title + '」吗？删除后无法恢复。', '删除草稿', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch {
    return
  }
  await run(r, () => announcementApi.remove(r.id), '草稿已删除')
}

onMounted(load)
</script>

<template>
  <div>
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <b>公告管理</b>
          <div>
            <el-button :icon="Refresh" :disabled="loading" @click="load">刷新</el-button>
            <el-button type="primary" :icon="Plus" @click="openCreate">新增公告</el-button>
          </div>
        </div>
      </template>
      <el-form inline class="mb" @submit.prevent="search">
        <el-form-item label="关键词">
          <el-input v-model="filters.keyword" clearable placeholder="标题或内容" style="width: 220px" @clear="search" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="filters.type" placeholder="全部" clearable style="width: 130px">
            <el-option v-for="(n, k) in ANNOUNCEMENT_TYPE_NAMES" :key="k" :label="n" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="filters.status" placeholder="全部" clearable style="width: 130px">
            <el-option v-for="(n, k) in ANNOUNCEMENT_STATUS_NAMES" :key="k" :label="n" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="mb" />
      <el-table :data="rows" v-loading="loading" stripe empty-text="暂无公告">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="置顶" width="70">
          <template #default="{ row }"><el-tag v-if="row.pinned" type="danger" size="small" effect="dark">置顶</el-tag><span v-else class="muted">—</span></template>
        </el-table-column>
        <el-table-column label="标题" min-width="180">
          <template #default="{ row }"><span class="plain">{{ row.title }}</span></template>
        </el-table-column>
        <el-table-column label="内容" min-width="240">
          <template #default="{ row }"><span class="plain ellipsis">{{ row.content }}</span></template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }"><el-tag :type="typeTag(row.type)" size="small">{{ ANNOUNCEMENT_TYPE_NAMES[row.type as AnnouncementType] || row.type }}</el-tag></template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><el-tag :type="statusTag(row.status)" size="small">{{ ANNOUNCEMENT_STATUS_NAMES[row.status as AnnouncementStatus] || row.status }}</el-tag></template>
        </el-table-column>
        <el-table-column label="生效时间" width="170">
          <template #default="{ row }">
            <div class="small">{{ row.startAt ? fmtTime(row.startAt) : '不限' }} 起</div>
            <div class="small">{{ row.endAt ? fmtTime(row.endAt) : '不限' }} 止</div>
          </template>
        </el-table-column>
        <el-table-column label="发布时间" width="150"><template #default="{ row }">{{ fmtTime(row.publishedAt) }}</template></el-table-column>
        <el-table-column label="更新时间" width="150"><template #default="{ row }">{{ fmtTime(row.updatedAt) }}</template></el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row as Announcement)">编辑</el-button>
            <el-button link type="success" :disabled="!canPublish(row as Announcement) || acting === row.id" @click="publish(row as Announcement)">{{ row.status === 'OFFLINE' ? '重新发布' : '发布' }}</el-button>
            <el-button link type="warning" :disabled="!canOffline(row as Announcement) || acting === row.id" @click="offline(row as Announcement)">下线</el-button>
            <el-button link type="danger" :disabled="!canDelete(row as Announcement) || acting === row.id" @click="remove(row as Announcement)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="currentPage" :page-size="SIZE" :total="total" layout="total, prev, pager, next" background />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增公告（保存为草稿）' : '编辑公告'" width="760px" destroy-on-close>
      <el-alert v-if="formError" :title="formError" type="error" show-icon :closable="false" class="mb" />
      <el-form label-width="90px" label-position="left" @submit.prevent="save">
        <el-form-item label="标题" required>
          <el-input v-model="form.title" placeholder="公告标题" />
          <div class="small" :class="titleLen > ANNOUNCEMENT_TITLE_MAX ? 'over' : 'muted'">{{ titleLen }} / {{ ANNOUNCEMENT_TITLE_MAX }}</div>
        </el-form-item>
        <el-form-item label="内容" required>
          <el-input v-model="form.content" type="textarea" :rows="6" placeholder="纯文本，保留换行；HTML 标签会按原文显示" />
          <div class="small" :class="contentLen > ANNOUNCEMENT_CONTENT_MAX ? 'over' : 'muted'">{{ contentLen }} / {{ ANNOUNCEMENT_CONTENT_MAX }}</div>
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.type">
            <el-radio-button v-for="(n, k) in ANNOUNCEMENT_TYPE_NAMES" :key="k" :value="k">{{ n }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="置顶">
          <el-switch v-model="form.pinned" />
        </el-form-item>
        <el-form-item label="开始时间">
          <el-date-picker v-model="form.startAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="留空表示不限" />
        </el-form-item>
        <el-form-item label="结束时间">
          <el-date-picker v-model="form.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="留空表示不限" />
          <span class="muted small ml">开始时间必须早于结束时间</span>
        </el-form-item>
        <el-form-item label="预览">
          <div class="preview-wrap">
            <div class="muted small mb-s">模拟用户站顶部公告条，按纯文本显示，保留换行</div>
            <div class="site-banner" :class="'t-' + form.type.toLowerCase()" role="status">
              <span class="seal">{{ form.type === 'MAINTENANCE' ? '维护' : '公告' }}</span>
              <div class="banner-body">
                <div v-if="form.title.trim()" class="banner-title">{{ form.title }}<span v-if="form.pinned" class="pin">置顶</span></div>
                <p>{{ form.content || '（公告内容）' }}</p>
              </div>
              <span class="close" aria-hidden="true">×</span>
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="save">{{ editingId === null ? '保存草稿' : '保存' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
.plain { white-space: pre-wrap; word-break: break-word; }
.ellipsis { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.over { color: var(--el-color-danger); }
.mb-s { margin-bottom: 6px; }
.preview-wrap { width: 100%; }
.site-banner { display: flex; align-items: center; gap: 12px; padding: 8px 16px; font-size: 14px; background: linear-gradient(90deg, #fbf6ea, #f6ecd6); color: #6b4f24; border: 1px solid rgba(184, 139, 74, 0.45); border-radius: 4px; }
.site-banner.t-important { background: linear-gradient(90deg, #fdf0e6, #f9e2cf); color: #8a3b12; border-color: rgba(196, 98, 45, 0.5); }
.site-banner.t-maintenance { background: linear-gradient(90deg, #8f2d23, #b23a2e); color: #fbf1e3; border-color: rgba(0, 0, 0, 0.15); }
.site-banner .seal { flex: none; font-size: 12px; padding: 2px 6px; border: 1px solid currentColor; border-radius: 3px; }
.banner-body { flex: 1; min-width: 0; }
.banner-title { font-weight: 600; line-height: 1.6; word-break: break-word; white-space: pre-wrap; }
.banner-title .pin { margin-left: 6px; font-size: 12px; font-weight: normal; border: 1px solid currentColor; border-radius: 3px; padding: 0 4px; }
.site-banner p { margin: 0; line-height: 1.6; word-break: break-word; white-space: pre-wrap; }
.site-banner .close { flex: none; width: 32px; text-align: center; font-size: 18px; opacity: 0.7; }
</style>
