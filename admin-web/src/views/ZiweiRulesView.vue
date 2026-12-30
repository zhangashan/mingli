<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { batchName, emptySummary, ziweiRulesApi, type ZiweiRule, type ZiweiSummary } from '@/api/ziweiRules'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')

const filters = reactive({
  keyword: '',
  category: '',
  star: '',
  palace: '',
  contentCategory: '',
  source: '',
  batch: '',
  sourceType: '',
  hidden: '' as '' | 'true' | 'false',
})
const page = ref(0)
const rows = ref<ZiweiRule[]>([])
const total = ref(0)
const summary = ref<ZiweiSummary>(emptySummary())
const matched = ref<ZiweiSummary>(emptySummary())
const loading = ref(false)
const loadError = ref('')
const loaded = ref(false)
let seq = 0

async function load() {
  const mine = ++seq
  loading.value = true
  loadError.value = ''
  try {
    const res = await ziweiRulesApi.list({
      keyword: filters.keyword.trim() || undefined,
      category: filters.category || undefined,
      star: filters.star || undefined,
      palace: filters.palace || undefined,
      contentCategory: filters.contentCategory || undefined,
      source: filters.source || undefined,
      batch: filters.batch || undefined,
      sourceType: filters.sourceType || undefined,
      hidden: filters.hidden || undefined,
      page: page.value,
      size: SIZE,
    })
    if (mine !== seq) return
    rows.value = res.list
    total.value = res.total
    summary.value = res.summary
    matched.value = res.matched
    loaded.value = true
    if (!res.list.length && page.value > 0 && res.total > 0) {
      page.value = Math.max(0, Math.ceil(res.total / SIZE) - 1)
      return load()
    }
  } catch (e) {
    if (mine === seq) loadError.value = errText(e)
  } finally {
    if (mine === seq) loading.value = false
  }
}
function search() {
  page.value = 0
  load()
}
function resetFilters() {
  Object.assign(filters, { keyword: '', category: '', star: '', palace: '', contentCategory: '', source: '', batch: '', sourceType: '', hidden: '' })
  search()
}
const currentPage = computed({
  get: () => page.value + 1,
  set: (p: number) => {
    page.value = Math.max(0, p - 1)
    load()
  },
})

const hasFilter = computed(() => Object.values(filters).some((v) => !!v))
const polarityTag = (p: string | null) => (p === 'POSITIVE' ? 'success' : p === 'NEGATIVE' ? 'danger' : p === 'CAUTION' ? 'warning' : 'info')

/** 详情抽屉 */
const drawerVisible = ref(false)
const detail = ref<ZiweiRule | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
let detailSeq = 0

async function openDetail(row: ZiweiRule) {
  const mine = ++detailSeq
  drawerVisible.value = true
  detail.value = row
  detailError.value = ''
  detailLoading.value = true
  try {
    const d = await ziweiRulesApi.get(row.id)
    if (mine === detailSeq) detail.value = d
  } catch (e) {
    if (mine === detailSeq) detailError.value = errText(e)
  } finally {
    if (mine === detailSeq) detailLoading.value = false
  }
}
const whenJson = computed(() => (detail.value?.when ? JSON.stringify(detail.value.when, null, 2) : ''))
const citeLabel = (c: { book: string | null; chapter: string | null }) => [c.book, c.chapter].filter(Boolean).join(' · ')

onMounted(load)
</script>

<template>
  <div>
    <el-card shadow="never" class="mb">
      <template #header>
        <div class="card-head">
          <b>紫微规则库</b>
          <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>
      <p class="muted small">
        只读浏览后端 rules/ziwei/ 中的紫微斗数规则，包括规则条件、断语、星曜、宫位、敏感类别与来源。现代著作只显示匿名编号（如 B3-M01），不显示书名和作者。
        「内容开关」列表示该规则当前是否因所属敏感类别被隐藏。
      </p>
      <el-alert v-for="w in summary.warnings" :key="w" :title="w" type="warning" show-icon :closable="false" class="mb" />
      <div class="stats">
        <div class="stat"><div class="muted small">规则总数</div><div class="num">{{ summary.total }}</div></div>
        <div class="stat"><div class="muted small">古籍来源</div><div class="num">{{ summary.classic }}</div></div>
        <div class="stat"><div class="muted small">现代著作（匿名）</div><div class="num">{{ summary.modern }}</div></div>
        <div class="stat"><div class="muted small">标注敏感类别</div><div class="num">{{ summary.controlled }}</div></div>
        <div class="stat"><div class="muted small">当前被内容开关隐藏</div><div class="num" :class="{ off: summary.hidden > 0 }">{{ summary.hidden }}</div></div>
        <div class="stat"><div class="muted small">规则文件</div><div class="num">{{ summary.files }}</div></div>
      </div>
      <div v-if="summary.batches.length" class="muted small">
        来源批次：
        <el-tag v-for="b in summary.batches" :key="b.value" size="small" type="info" class="tag">{{ batchName(b.value) }} {{ b.count }}</el-tag>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-form inline class="filters" @submit.prevent="search">
        <el-form-item label="关键词">
          <el-input v-model="filters.keyword" clearable placeholder="编号、名称、条件、断语、来源" style="width: 230px" @clear="search" />
        </el-form-item>
        <el-form-item label="分类/模块">
          <el-select v-model="filters.category" placeholder="全部" clearable filterable style="width: 160px" @change="search">
            <el-option v-for="f in summary.categories" :key="f.value" :label="f.name + ' ' + f.count" :value="f.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="星曜">
          <el-select v-model="filters.star" placeholder="全部" clearable filterable style="width: 130px" @change="search">
            <el-option v-for="f in summary.stars" :key="f.value" :label="f.name + ' ' + f.count" :value="f.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="宫位">
          <el-select v-model="filters.palace" placeholder="全部" clearable filterable style="width: 130px" @change="search">
            <el-option v-for="f in summary.palaces" :key="f.value" :label="f.name + ' ' + f.count" :value="f.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="敏感类别">
          <el-select v-model="filters.contentCategory" placeholder="全部" clearable filterable style="width: 180px" @change="search">
            <el-option label="未标注敏感类别" value="NONE" />
            <el-option v-for="f in summary.contentCategories" :key="f.value" :label="f.name + ' ' + f.count" :value="f.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源">
          <el-select v-model="filters.source" placeholder="全部" clearable filterable style="width: 230px" @change="search">
            <el-option v-for="f in summary.sources" :key="f.value" :label="f.name + ' ' + f.count" :value="f.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源批次">
          <el-select v-model="filters.batch" placeholder="全部" clearable style="width: 130px" @change="search">
            <el-option v-for="f in summary.batches" :key="f.value" :label="batchName(f.value) + ' ' + f.count" :value="f.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源类型">
          <el-select v-model="filters.sourceType" placeholder="全部" clearable style="width: 120px" @change="search">
            <el-option label="古籍" value="CLASSIC" />
            <el-option label="现代著作" value="MODERN" />
          </el-select>
        </el-form-item>
        <el-form-item label="内容开关">
          <el-select v-model="filters.hidden" placeholder="全部" clearable style="width: 120px" @change="search">
            <el-option label="已隐藏" value="true" />
            <el-option label="显示中" value="false" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="mb">
        <el-button link type="primary" @click="load">重试</el-button>
      </el-alert>
      <div class="muted small mb">
        当前筛选 {{ total }} 条<span v-if="hasFilter">（全库 {{ summary.total }} 条）</span><span v-if="hasFilter && total">，其中被内容开关隐藏 {{ matched.hidden }} 条</span>。
      </div>
      <el-table :data="rows" v-loading="loading" row-key="id" stripe class="clickable"
        :empty-text="loaded && !summary.total ? '紫微规则库暂无规则文件' : '没有符合条件的规则'"
        @row-click="(row: ZiweiRule) => openDetail(row)">
        <el-table-column label="规则" min-width="220">
          <template #default="{ row }">
            <b>{{ row.title || row.name || row.id }}</b>
            <div><code class="muted small">{{ row.id }}</code></div>
          </template>
        </el-table-column>
        <el-table-column label="分类/模块" width="120">
          <template #default="{ row }"><el-tag size="small" type="info">{{ row.categoryName || row.category || '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="星曜 / 宫位" min-width="170">
          <template #default="{ row }">
            <el-tag v-for="s in row.stars" :key="'s' + s" size="small" effect="plain" class="tag">{{ s }}</el-tag>
            <el-tag v-for="p in row.palaces" :key="'p' + p" size="small" type="warning" effect="plain" class="tag">{{ p }}</el-tag>
            <span v-if="!row.stars.length && !row.palaces.length" class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="条件" min-width="220">
          <template #default="{ row }"><span class="clip">{{ row.condition || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="断语" min-width="260">
          <template #default="{ row }">
            <el-tag v-if="row.polarityName" size="small" :type="polarityTag(row.polarity)" effect="plain" class="tag">{{ row.polarityName }}</el-tag>
            <span class="clip">{{ row.text || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="敏感类别" min-width="150">
          <template #default="{ row }">
            <el-tag v-for="c in row.contentCategories" :key="c.key" size="small" :type="c.hidden ? 'danger' : 'info'" effect="plain" class="tag">
              {{ c.name }}{{ c.hidden ? '（已隐藏）' : '' }}
            </el-tag>
            <span v-if="!row.contentCategories.length" class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="来源" min-width="170">
          <template #default="{ row }">
            <span>{{ row.sourceLabel }}</span>
            <div class="muted small">{{ row.sourceTypeName }} · {{ batchName(row.sourceBatch) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="内容开关" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.hidden ? 'danger' : 'success'">{{ row.hidden ? '已隐藏' : '显示中' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }"><el-button link type="primary" @click.stop="openDetail(row as ZiweiRule)">查看</el-button></template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="currentPage" :page-size="SIZE" :total="total" layout="total, prev, pager, next" background />
      </div>
    </el-card>

    <el-drawer v-model="drawerVisible" size="760px" :title="detail ? '规则详情 · ' + (detail.title || detail.id) : '规则详情'">
      <div v-loading="detailLoading" class="detail">
        <el-alert v-if="detailError" :title="detailError" type="error" show-icon :closable="false" class="mb" />
        <template v-if="detail">
          <el-descriptions :column="2" border size="small" class="mb">
            <el-descriptions-item label="规则">
              <b>{{ detail.title || detail.name || detail.id }}</b> <code class="muted small">{{ detail.id }}</code>
            </el-descriptions-item>
            <el-descriptions-item label="内容开关">
              <el-tag size="small" :type="detail.hidden ? 'danger' : 'success'">{{ detail.hidden ? '已隐藏' : '显示中' }}</el-tag>
              <span v-if="detail.hiddenBy.length" class="muted small ml">因「{{ detail.hiddenBy.join('、') }}」隐藏</span>
            </el-descriptions-item>
            <el-descriptions-item label="名称">{{ detail.name || '—' }}</el-descriptions-item>
            <el-descriptions-item label="分类/模块">{{ detail.categoryName || detail.category || '—' }} <code v-if="detail.category" class="muted small">{{ detail.category }}</code></el-descriptions-item>
            <el-descriptions-item label="星曜">
              <el-tag v-for="s in detail.stars" :key="s" size="small" effect="plain" class="tag">{{ s }}</el-tag>
              <span v-if="!detail.stars.length" class="muted">—</span>
            </el-descriptions-item>
            <el-descriptions-item label="宫位">
              <el-tag v-for="p in detail.palaces" :key="p" size="small" type="warning" effect="plain" class="tag">{{ p }}</el-tag>
              <span v-if="!detail.palaces.length" class="muted">—</span>
            </el-descriptions-item>
            <el-descriptions-item label="专题">{{ detail.topicNames.join('、') || '—' }}</el-descriptions-item>
            <el-descriptions-item label="性别">{{ detail.genderName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="吉凶">
              <el-tag v-if="detail.polarityName" size="small" :type="polarityTag(detail.polarity)" effect="plain">{{ detail.polarityName }}</el-tag>
              <span v-else class="muted">—</span>
              <span v-if="detail.score !== null" class="muted small ml">分值 {{ detail.score }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="优先级 / 状态">{{ detail.priority ?? '—' }} / {{ detail.status || '—' }}</el-descriptions-item>
            <el-descriptions-item label="敏感类别" :span="2">
              <el-tag v-for="c in detail.contentCategories" :key="c.key" size="small" :type="c.hidden ? 'danger' : 'info'" effect="plain" class="tag">
                {{ c.name }}{{ c.hidden ? '（已隐藏）' : '' }}
              </el-tag>
              <span v-if="!detail.contentCategories.length" class="muted">未标注</span>
              <span v-if="detail.contentCategories.length && !detail.registered" class="muted small ml">（未登记到内容显示控制，开关不会隐藏该规则）</span>
            </el-descriptions-item>
            <el-descriptions-item label="来源">{{ detail.sourceLabel }}</el-descriptions-item>
            <el-descriptions-item label="来源类型 / 批次">{{ detail.sourceTypeName }} · {{ batchName(detail.sourceBatch) }}</el-descriptions-item>
          </el-descriptions>

          <div class="item">
            <div v-if="detail.condition" class="line"><span class="label">条件</span><span>{{ detail.condition }}</span></div>
            <div v-if="detail.text" class="line"><span class="label">断语</span><span class="text">{{ detail.text }}</span></div>
            <div v-for="(c, ci) in detail.citations" :key="ci" class="line">
              <span class="label">{{ ci === 0 ? '出处' : '' }}</span>
              <span>
                <span v-if="citeLabel(c)" class="src">{{ citeLabel(c) }}</span>
                <span v-if="c.quote" class="quote">「{{ c.quote }}」</span>
                <span v-if="detail.modern" class="muted small">（现代著作，仅显示匿名编号）</span>
              </span>
            </div>
            <div v-if="detail.tags.length" class="line">
              <span class="label">标签</span>
              <span><el-tag v-for="t in detail.tags" :key="t" size="small" type="info" effect="plain" class="tag">{{ t }}</el-tag></span>
            </div>
            <div v-if="detail.notes" class="line"><span class="label">备注</span><span class="plain">{{ detail.notes }}</span></div>
            <div v-if="detail.file" class="line"><span class="label">文件</span><code class="muted small">rules/ziwei/{{ detail.file }}</code></div>
          </div>
          <el-collapse v-if="whenJson" class="mb">
            <el-collapse-item title="原始条件（when）" name="when">
              <pre class="json">{{ whenJson }}</pre>
            </el-collapse-item>
          </el-collapse>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.mb { margin-bottom: 12px; }
.ml { margin-left: 8px; }
.tag { margin: 2px 6px 2px 0; }
.off { color: #c62828; }
.stats { display: flex; flex-wrap: wrap; gap: 12px; margin-bottom: 12px; }
.stat { flex: 1 1 140px; border: 1px solid #e6e0d4; border-radius: 6px; padding: 8px 12px; background: #fff; }
.num { font-size: 22px; font-weight: 600; }
.filters :deep(.el-form-item) { margin-bottom: 12px; }
.clickable :deep(.el-table__row) { cursor: pointer; }
.clip { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
.item { border: 1px solid #e6e0d4; border-radius: 6px; padding: 8px 12px; margin-bottom: 8px; background: #fff; font-size: 13px; line-height: 1.6; }
.line { display: flex; gap: 8px; }
.label { flex: 0 0 32px; color: #8a8175; font-size: 12px; }
.text { white-space: pre-line; }
.plain { white-space: pre-line; color: #4a443d; }
.src { color: #6b6258; margin-right: 6px; }
.quote { color: #2b2723; }
.json { margin: 0; font-size: 12px; white-space: pre-wrap; word-break: break-all; }
</style>
