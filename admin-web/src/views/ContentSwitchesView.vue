<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { contentSwitchesApi, type ContentSwitch } from '@/api/contentSwitches'
import ContentSwitchDetailDrawer from '@/components/ContentSwitchDetailDrawer.vue'
import { SEO_EXCERPTS, SEO_EXCERPT_PAGES, SEO_EXCERPT_TOTAL } from '@/api/seoExcerpts'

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
        '确定隐藏「' + row.name + '」吗？此后新生成的测算结果将不再包含这一类的 ' + row.count + ' 条内容，公开古籍导读页中属于这一类的「旧说摘录」也会在访客打开或刷新页面后隐藏。',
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

/** 详情抽屉：module 为打开时预选的板块，空串表示全部 */
const detailRow = ref<ContentSwitch | null>(null)
const detailModule = ref('')
function openDetail(row: ContentSwitch, module = '') {
  detailModule.value = module
  detailRow.value = row
}

/**
 * 板块筛选：选项取自列表中各类别「涉及板块」的并集（含紫微斗数），名称由后端返回。
 * 选中后只列出涉及该板块的类别，条目数显示该板块在此类别下的条数；点「查看详情」时抽屉预选该板块。
 */
const moduleFilter = ref('')
const moduleOptions = computed(() => {
  const m = new Map<string, { module: string; name: string; count: number }>()
  for (const row of list.value) for (const x of row.modules) {
    const cur = m.get(x.module)
    if (cur) cur.count += x.count
    else m.set(x.module, { module: x.module, name: x.name, count: x.count })
  }
  return [...m.values()]
})
const moduleCount = (row: ContentSwitch, module: string) => row.modules.find((m) => m.module === module)?.count ?? 0
const shown = computed(() => (moduleFilter.value ? list.value.filter((row) => moduleCount(row, moduleFilter.value) > 0) : list.value))
const ziweiExcerptCount = SEO_EXCERPTS.filter((e) => e.page === '/books/ziweidoushuquanshu/').length
const moduleFilterName = computed(() => moduleOptions.value.find((m) => m.module === moduleFilter.value)?.name ?? '')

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
      <el-alert type="info" show-icon :closable="false" class="mb" title="公开古籍导读页的「旧说摘录」同步受这里的开关控制">
        {{ SEO_EXCERPT_PAGES.length }} 个公开的古籍导读页共收录 {{ SEO_EXCERPT_TOTAL }} 条「旧说摘录」（含《紫微斗数全书》导读页 {{ ziweiExcerptCount }} 条）。在这里设置隐藏后，访客打开或刷新这些页面时，对应类别的条目就不再展示；设置显示后，刷新页面即恢复展示。
        同一条目属于多个类别时，任一类别隐藏即不显示；某一页的条目全部被隐藏时，整块「旧说摘录」不展示。
        构建用户站时的环境变量 SEO_HIDE_CONTENT 仍可在静态 HTML 中预先去掉某些类别，这些条目不会写入页面，之后在这里改为显示也无法恢复，需不带该变量重新构建。
        <br />
        按用户开放：所有用户默认不开放这些内容类别，需在「用户管理」中对指定用户单独开放；这里设置为隐藏的类别，已单独开放的用户也看不到。
      </el-alert>
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
      <div class="module-filter mb">
        <span class="muted small">板块筛选</span>
        <el-radio-group v-model="moduleFilter" size="small">
          <el-radio-button value="">全部板块</el-radio-button>
          <el-radio-button v-for="m in moduleOptions" :key="m.module" :value="m.module">{{ m.name }} {{ m.count }}</el-radio-button>
        </el-radio-group>
      </div>
      <div v-if="moduleFilter" class="muted small mb">
        只列出涉及「{{ moduleFilterName }}」的 {{ shown.length }} 个类别，条目数为该板块在此类别下的条数；「查看详情」会直接定位到该板块。
      </div>
      <el-table :data="shown" row-key="key" stripe :empty-text="moduleFilter ? '没有涉及该板块的内容类别' : '暂无内容类别'">
        <el-table-column label="类别" min-width="240">
          <template #default="{ row }">
            <b>{{ row.name }}</b> <code class="muted small">{{ row.key }}</code>
            <div class="muted small">{{ row.description }}</div>
          </template>
        </el-table-column>
        <el-table-column label="条目数" width="90">
          <template #default="{ row }">
            <template v-if="moduleFilter">{{ moduleCount(row as ContentSwitch, moduleFilter) }} <span class="muted small">/ {{ row.count }}</span></template>
            <template v-else>{{ row.count }}</template>
          </template>
        </el-table-column>
        <el-table-column label="涉及板块" min-width="260">
          <template #default="{ row }">
            <el-tag
              v-for="m in (row as ContentSwitch).modules"
              :key="m.module"
              size="small"
              :type="m.module === moduleFilter ? 'primary' : 'info'"
              :effect="m.module === moduleFilter ? 'dark' : 'light'"
              class="tag clickable"
              :title="'查看「' + row.name + '」在' + m.name + '的条目'"
              @click="openDetail(row as ContentSwitch, m.module)"
            >{{ m.name }} {{ m.count }}</el-tag>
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
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row as ContentSwitch, moduleFilter)">查看详情</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <ContentSwitchDetailDrawer :category="detailRow" :module="detailModule" @close="detailRow = null" />
  </div>
</template>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 8px; }
.tag { margin: 2px 6px 2px 0; }
.on { color: #2e7d32; }
.off { color: #c62828; }
.clickable { cursor: pointer; }
.module-filter { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
</style>
