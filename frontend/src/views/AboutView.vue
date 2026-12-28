<script setup lang="ts">
import { onMounted } from 'vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import { useMetaStore } from '@/stores/meta'
import { formatDateTime } from '@/utils/bazi'
const meta = useMetaStore()
onMounted(() => meta.loadRules())

const books = [
  {
    seal: '评注',
    tone: '',
    title: '《子平真诠评注》',
    author: '清·沈孝瞻原著，徐乐吾评注',
    role: '规则主干',
    citations: 299,
    scope: '覆盖月令用神、八格成败救应、相神喜忌、杂气调候与各格取运。',
    note: '',
    excluded: '',
  },
  {
    seal: '原注',
    tone: 'jade',
    title: '《原注滴天髓》',
    author: '',
    role: '旺衰气象与六亲',
    citations: 175,
    scope: '通神论（旺衰、中和、源流、通关、清浊、寒暖燥湿）与六亲论、何知章、岁运贞元。',
    note: '',
    excluded: '',
  },
  {
    seal: '阐微',
    tone: 'gold',
    title: '《滴天髓阐微》',
    author: '任铁樵注本',
    role: '补强出处',
    citations: 88,
    scope: '补强子女星食伤派直接出处及夫妻、六亲、岁运补述。',
    note: '仅取原文、原注与「任氏曰」。',
    excluded: '已严格排除现代个人批注。',
  },
  {
    seal: '渊海',
    tone: 'ink',
    title: '《渊海子平》',
    author: '',
    role: '常规专项补充',
    citations: 63,
    scope: '仅纳入健康倾向（十干脏腑与五行病象，以“健康倾向/需留意”表述）、性情、父母、兄弟、妻妾、子息、女命与太岁岁运等常规专项。',
    note: '',
    excluded: '已排除神煞、小儿关煞、死期断语及机械定子女数。',
  },
]
</script>

<template>
  <div class="page about">
    <div class="page-head"><div><h1>典籍说明</h1><p>推算依据与排盘口径</p></div></div>
    <section class="card stack">
      <h2 class="card-title">所据典籍</h2>
      <div class="overview" aria-label="规则库概览">
        <div class="stat"><b class="serif">4</b><span>部典籍</span></div>
        <div class="stat"><b class="serif">398</b><span>条规则</span></div>
        <div class="stat"><b class="serif">625</b><span>处原文引文</span></div>
        <div class="stat wide"><b class="serif">十二</b><span>子平八字专项全覆盖</span></div>
      </div>
      <p class="muted">规则库以四部典籍为据，共 398 条规则、625 处原文引文，覆盖总览、流年、十年大运、婚姻、子女、事业、财运、父母、兄弟、健康、性情、迁移与外出十二项专项。每条结论均由规则模板生成，并附书名、篇章、行号与原文摘录。原文摘录保留原字。</p>
      <ol class="books">
        <li v-for="(b, i) in books" :key="b.title" class="book">
          <span class="binding" aria-hidden="true"><i v-for="n in 4" :key="n" /></span>
          <header class="book-head">
            <span class="seal" :class="b.tone">{{ b.seal }}</span>
            <b class="serif book-title">{{ b.title }}</b>
            <span v-if="b.author" class="author">{{ b.author }}</span>
            <span class="count serif">{{ b.citations }}<small> 处引文</small></span>
          </header>
          <p class="role"><span class="idx serif">{{ ['一', '二', '三', '四'][i] }}</span>{{ b.role }}</p>
          <p class="scope">{{ b.scope }}</p>
          <p v-if="b.note || b.excluded" class="limit">
            <span v-if="b.note">{{ b.note }}</span><span v-if="b.excluded" class="excluded">{{ b.excluded }}</span>
          </p>
        </li>
      </ol>
    </section>
    <section class="card stack">
      <h2 class="card-title">排盘口径</h2>
      <ul>
        <li>出生时间一律按北京时间理解；真太阳时默认关闭，可手动开启并选择出生地。</li>
        <li>年柱以立春为界，月柱以十二节为界。</li>
        <li>子女星流派：默认《子平真诠》官煞派，可切换为《滴天髓》食伤派。食伤派依据为《子平真诠评注》对《滴天髓征义》的转述，并由《滴天髓阐微》补强直接出处。</li>
        <li>时辰不详时只排三柱，时柱相关结论不输出。</li>
      </ul>
      <p v-if="meta.rules" class="muted small">当前规则库 v{{ meta.rules.version }} · {{ meta.rules.ruleCount }} 条规则 · 加载于 {{ formatDateTime(meta.rules.loadedAt) }}</p>
    </section>
    <CloudDivider />
    <section class="notice">免责声明：本站内容基于传统命理典籍整理，仅供文化研究与娱乐参考，不构成医疗、投资、婚育或其他任何决策建议。</section>
  </div>
</template>

<style scoped>
.about { max-width: 860px; }
.card-title { margin-bottom: 0; }
ul { margin: 0; padding-left: 20px; display: flex; flex-direction: column; gap: 6px; }

.overview { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.stat {
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px;
  padding: 12px 8px; text-align: center;
  background: linear-gradient(180deg, #fbf6ea, #f5ecd9); border: 1px solid #e2d3b4; border-radius: var(--r-s);
}
.stat b { font-size: 26px; line-height: 1.2; color: var(--cinnabar); letter-spacing: 0.04em; }
.stat span { font-size: 13px; color: #7a6446; }

.books { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.book {
  position: relative; margin: 0; padding: 14px 16px 14px 36px;
  display: flex; flex-direction: column; gap: 8px;
  background: linear-gradient(90deg, #f1e8d4, #f8f2e4 30%, #f6efdf);
  border: 1px solid #dccdb0; border-radius: 3px 6px 6px 3px;
}
.binding { position: absolute; left: 0; top: 0; bottom: 0; width: 20px; border-right: 1px solid #d3c2a1; display: flex; flex-direction: column; justify-content: space-around; }
.binding i { height: 1px; background: #a88c5e; position: relative; }
.binding i::after { content: ""; position: absolute; right: 4px; top: -2px; width: 5px; height: 5px; border-radius: 50%; background: #8c7045; }
.book-head { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 8px; }
.book-title { color: #5b3f1f; font-size: 17px; }
.author { font-size: 12px; color: #8a7352; }
.count { margin-left: auto; color: var(--cinnabar); font-size: 20px; line-height: 1; white-space: nowrap; }
.count small { font-size: 12px; color: #8a7352; font-family: var(--sans, inherit); }
.role { display: flex; align-items: center; gap: 6px; font-size: 13px; color: #6f5226; font-weight: 600; }
.idx { display: inline-grid; place-items: center; width: 20px; height: 20px; border-radius: 50%; border: 1px solid var(--gold); color: #8f6a33; font-size: 12px; font-weight: 400; }
.scope { font-size: 14px; line-height: 1.8; color: #3a2e22; }
.limit { font-size: 12px; line-height: 1.7; color: #8a7352; padding-top: 6px; border-top: 1px dashed #d3c2a1; margin-top: auto; }
.excluded { color: var(--cinnabar-d); }
.seal.ink { border-color: var(--ink-3); color: var(--ink-3); box-shadow: inset 0 0 0 1.5px var(--card), inset 0 0 0 2.2px rgba(42, 39, 35, 0.3); }

@media (max-width: 720px) {
  .books { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .overview { grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
  .stat.wide { grid-column: 1 / -1; flex-direction: row; gap: 8px; padding: 10px 8px; }
  .stat b { font-size: 22px; }
  .book { padding: 12px 12px 12px 32px; }
}
</style>
