<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { contentSwitchesApi, type ContentDetail, type ContentItem, type ContentSwitch } from '@/api/contentSwitches'
import { ziweiRulesApi, type ZiweiRule } from '@/api/ziweiRules'
import { SEO_EXCERPT_PAGES, SEO_EXCERPT_TOTAL, seoExcerptsOf, type SeoExcerpt } from '@/api/seoExcerpts'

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
    ...it.citations.flatMap((c) => [citeBook(it, c.book), c.chapter, c.quote]), ...it.categories.map((c) => c.name),
    sourceOf(it), ...(ziweiOf(it) ? [...ziweiOf(it)!.stars, ...ziweiOf(it)!.palaces, ziweiOf(it)!.condition] : [])]
    .filter(Boolean)
    .join('\n')
    .toLowerCase()
}

const filtered = computed(() => {
  const items = detail.value?.items ?? []
  const kw = keyword.value.trim().toLowerCase()
  return items.filter((it) => (!moduleFilter.value || it.module === moduleFilter.value) && (!kw || haystack(it).includes(kw)))
})

/**
 * 紫微斗数条目的补充信息：从「紫微规则库」只读接口按编号取星曜、宫位、条件与匿名来源编号。
 * 内容详情接口对现代著作只给出「不知名著作」，这里改用规则库返回的匿名编号（如 B3-M01）；取不到时保持原样。
 */
const ZIWEI = 'ziwei'
const ziweiRules = ref<Record<string, ZiweiRule>>({})
let ziweiLoaded = false
async function loadZiwei() {
  if (ziweiLoaded) return
  const map: Record<string, ZiweiRule> = {}
  try {
    for (let page = 0; page < 50; page++) {
      const res = await ziweiRulesApi.list({ page, size: 100 })
      for (const r of res.list) map[r.id] = r
      if (!res.list.length || (page + 1) * 100 >= res.total) break
    }
    ziweiRules.value = map
    ziweiLoaded = true
  } catch {
    // 规则库接口不可用时不影响内容详情展示
  }
}
watch(
  () => detail.value,
  (d) => {
    if (d?.items.some((it) => it.module === ZIWEI)) loadZiwei()
  },
)
const ziweiOf = (it: ContentItem) => (it.module === ZIWEI ? ziweiRules.value[it.id] : undefined)
const isMasked = (s: string | null | undefined) => !!s && s.includes('不知名著作')
/** 出处：紫微现代著作显示匿名编号 */
function sourceOf(it: ContentItem) {
  const z = ziweiOf(it)
  if (z?.modern) return z.sourceLabel
  return it.source
}
function citeBook(it: ContentItem, book: string | null) {
  const z = ziweiOf(it)
  if (z?.modern && (isMasked(book) || !book)) return z.sourceLabel
  return book
}
const citeLabelOf = (it: ContentItem, c: { book: string | null; chapter: string | null }) =>
  [citeBook(it, c.book), c.chapter].filter(Boolean).join(' · ')

/** 本类别在公开古籍导读页「旧说摘录」中的条目（含《紫微斗数全书》导读页），静态清单，不受板块筛选影响 */
const seoExcerpts = computed(() => (props.category ? seoExcerptsOf(props.category.key) : []))
const seoPages = computed(() => {
  const m = new Map<string, { page: string; book: string; items: SeoExcerpt[] }>()
  for (const e of seoExcerpts.value) {
    const cur = m.get(e.page)
    if (cur) cur.items.push(e)
    else m.set(e.page, { page: e.page, book: e.book, items: [e] })
  }
  return [...m.values()]
})

const others = (it: ContentItem) => it.categories.filter((c) => c.key !== detail.value?.key)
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
            <template v-if="ziweiOf(it)">
              <el-tag v-for="s in ziweiOf(it)!.stars" :key="'s' + s" size="small" effect="plain">{{ s }}</el-tag>
              <el-tag v-for="p in ziweiOf(it)!.palaces" :key="'p' + p" size="small" type="warning" effect="plain">{{ p }}</el-tag>
            </template>
            <b class="title">{{ it.title || it.id }}</b>
            <code class="muted small id">{{ it.id }}</code>
          </div>
          <div v-if="it.condition" class="line"><span class="label">适用</span><span>{{ it.condition }}</span></div>
          <div v-if="ziweiOf(it)?.condition" class="line"><span class="label">条件</span><span>{{ ziweiOf(it)!.condition }}</span></div>
          <div v-if="it.text" class="line"><span class="label">原文</span><span class="text">{{ it.text }}</span></div>
          <div v-if="it.plainText && it.plainText !== it.text" class="line"><span class="label">白话</span><span class="plain">{{ it.plainText }}</span></div>
          <div v-for="(c, ci) in it.citations" :key="ci" class="line">
            <span class="label">{{ ci === 0 ? '出处' : '' }}</span>
            <span>
              <span v-if="citeLabelOf(it, c)" class="src">{{ citeLabelOf(it, c) }}</span>
              <span v-if="c.quote" class="quote">「{{ c.quote }}」</span>
            </span>
          </div>
          <div v-if="!it.citations.length && sourceOf(it)" class="line"><span class="label">出处</span><span class="src">{{ sourceOf(it) }}</span></div>
          <div v-if="others(it).length" class="line">
            <span class="label">同属</span>
            <span>
              <el-tag v-for="c in others(it)" :key="c.key" size="small" :type="c.hidden ? 'danger' : 'info'" effect="plain" class="tag">
                {{ c.name }}{{ c.hidden ? '（已隐藏）' : '' }}
              </el-tag>
            </span>
          </div>
        </div>

        <div class="seo mb">
          <div class="seo-head">
            <b>古籍导读页「旧说摘录」</b>
            <span class="muted small">本类别 {{ seoExcerpts.length }} 条，分布在 {{ seoPages.length }} 个导读页；全部 {{ SEO_EXCERPT_PAGES.length }} 个导读页共 {{ SEO_EXCERPT_TOTAL }} 条</span>
          </div>
          <div class="muted small">
            导读页：
            <el-tag v-for="p in SEO_EXCERPT_PAGES" :key="p.page" size="small" :type="seoPages.some((x) => x.page === p.page) ? 'primary' : 'info'" effect="plain" class="tag">
              {{ p.book }} {{ seoPages.find((x) => x.page === p.page)?.items.length ?? 0 }}
            </el-tag>
          </div>
          <el-empty v-if="!seoExcerpts.length" description="本类别没有出现在古籍导读页的旧说摘录中" :image-size="48" />
          <div v-for="pg in seoPages" :key="pg.page" class="line seo-line">
            <span class="seo-book">{{ pg.book }}</span>
            <span>
              <el-tag v-for="e in pg.items" :key="e.title" size="small" type="info" effect="plain" class="tag">{{ e.title }}</el-tag>
              <code class="muted small">{{ pg.page }}</code>
            </span>
          </div>
          <div class="muted small">此处不受上方板块筛选与搜索影响。本类别隐藏时，这些摘录在访客打开或刷新导读页后不再展示。</div>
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
.seo { border: 1px solid #e6e0d4; border-radius: 6px; padding: 8px 12px; margin-top: 12px; background: #fff; font-size: 13px; line-height: 1.6; }
.seo-head { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; margin-bottom: 4px; }
.seo-line { margin-top: 4px; }
.seo-book { flex: 0 0 96px; color: #6b6258; }
</style>
