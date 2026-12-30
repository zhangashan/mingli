<script setup lang="ts">
import { computed, onMounted, shallowRef, watch } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import StudyLinks from '@/components/layout/StudyLinks.vue'
import { profileApi, readingApi, type Profile, type ReadingListItem } from '@/api'
import FooterLinks from '@/components/layout/FooterLinks.vue'
import { useSiteExtrasStore } from '@/stores/siteExtras'
import PillarsText from '@/components/profile/PillarsText.vue'
import CloudDivider from '@/components/ui/CloudDivider.vue'
import Icon from '@/components/ui/Icon.vue'
import Taiji from '@/components/ui/Taiji.vue'
import { fmtCount, useLiuyaoStats } from '@/composables/useLiuyaoStats'
import { useAuthStore } from '@/stores/auth'
import { useUiStore } from '@/stores/ui'
import { GENDER_TEXT, RELATION_TEXT, TOPIC_GLYPH, formatDateTime, profilePillarsText } from '@/utils/bazi'

const auth = useAuthStore()
const ui = useUiStore()
const extras = useSiteExtrasStore()

interface SystemCard {
  seal: string
  tone: '' | 'jade' | 'gold'
  badge?: string
  title: string
  subtitle: string
  desc: string
  highlights: string[]
  cta: string
  to: RouteLocationRaw
}

const SYSTEMS: SystemCard[] = [
  {
    seal: '子平',
    tone: '',
    title: '子平八字排盘',
    subtitle: '格局成败 · 扶抑中和 · 十二专项',
    desc: '支持公历、农历（含闰月）与四柱直输，覆盖流年、大运、婚姻、子女（官杀 / 食伤双派）、事业、财运、迁移等 12 个专项。',
    highlights: ['公历 / 农历 / 四柱直输', '真太阳时可选', '12 专项全覆盖'],
    cta: '进入八字排盘',
    to: '/bazi',
  },
  {
    seal: '穷通',
    tone: 'jade',
    badge: '独立体系',
    title: '穷通调候',
    subtitle: '《穷通宝鉴》 · 寒暖燥湿取用',
    desc: '10 天干 × 12 月令 120 组调候总表、808 条规则，独立于格局扶抑，对照寒暖燥湿、天干透藏与岁运调候条文。',
    highlights: ['120 组月令调候表', '808 条专属规则', '透干 / 藏支 / 岁运补足'],
    cta: '进入穷通调候',
    to: { path: '/bazi', query: { topic: 'TIAO_HOU' } },
  },
  {
    seal: '六壬',
    tone: 'gold',
    title: '小六壬',
    subtitle: '掌诀速览 · 六宫时辰对照笔记',
    desc: '收录 6 种传统起课方式与交互式掌诀盘，覆盖 31 个日常专题对照，便于核对手诀宫位、古籍原断与白话笔记。',
    highlights: ['6 种传统起课法', '交互式掌诀盘', '31 个日常专题对照'],
    cta: '进入小六壬',
    to: '/xiaoliuren',
  },
  {
    seal: '三命',
    tone: 'gold',
    badge: '独立板块',
    title: '《三命通会》古法参考',
    subtitle: '六十甲子日时断 · 纳音五行 · 特殊外格',
    desc: '明·万民英所辑，收录 1,815 条古籍规则。独立板块对照日时断三层条文、四柱纳音与年命生克，并以《三命通会》条文增强各八字专项的文献参照。',
    highlights: ['日时断：条件分论 / 分论 / 总论', '四柱纳音与生克', '专题增强可开关'],
    cta: '进入三命通会',
    to: { path: '/bazi', query: { topic: 'SANMING' } },
  },
  {
    seal: '梅花',
    tone: '',
    title: '梅花易数',
    subtitle: '《梅花易数》 · 本卦 · 互卦 · 变卦',
    desc: '宋·邵雍所传，以先天八卦数起卦，分时间、数字、字占、方位物象与手动排卦 5 种起卦方式，观三卦演变、辨体用生克与卦气旺衰，覆盖 18 类专题与综合研习。',
    highlights: ['5 种起卦方式', '三卦卦画与体用徽章', '401 条规则 · 八卦万物类象'],
    cta: '进入梅花易数',
    to: '/meihua',
  },
  {
    seal: '六爻',
    tone: 'jade',
    title: '六爻纳甲',
    subtitle: '京房八宫 · 纳甲世应 · 用神旺衰',
    desc: '支持三钱摇卦、自动摇卦、时间起卦、数字起卦与手动排卦 5 种方式，按八宫装纳甲、世应、六亲、六神与伏神，对照月建日辰、旬空动变与 12 类专题条文。',
    highlights: ['5 种起卦方式', '本卦变卦纳甲排盘', '12 类专题 · 类象速查'],
    cta: '进入六爻纳甲',
    to: '/liuyao',
  },
]

interface QuickTopic {
  glyph: string
  title: string
  desc: string
  to: RouteLocationRaw
  accent?: 'jade' | 'gold'
}

const QUICK_TOPICS: QuickTopic[] = [
  { glyph: '岁', title: '近年流年', desc: '太岁与流年条文对照笔记', to: { path: '/bazi', query: { topic: 'YEAR' } } },
  { glyph: '运', title: '十年大运', desc: '分步切换每十年大运起伏', to: { path: '/bazi', query: { topic: 'DECADE' } } },
  { glyph: '姻', title: '婚姻感情', desc: '夫妻宫星、合冲与婚恋时机', to: { path: '/bazi', query: { topic: 'MARRIAGE' } } },
  { glyph: '嗣', title: '子女运', desc: '官煞 / 食伤双派并呈对照', to: { path: '/bazi', query: { topic: 'CHILDREN' } } },
  { glyph: '仕', title: '事业功名', desc: '官杀格局、印绶相生与仕途', to: { path: '/bazi', query: { topic: 'CAREER' } } },
  { glyph: '财', title: '财运财富', desc: '财星得根、食伤生财与守财', to: { path: '/bazi', query: { topic: 'WEALTH' } } },
  { glyph: '迁', title: '迁移外出', desc: '驿马动象、远行发展与异地缘', to: { path: '/bazi', query: { topic: 'MIGRATION' } } },
  { glyph: '三命', title: '三命通会参考', desc: '日时断、纳音五行与特殊外格古法条文', to: { path: '/bazi', query: { topic: 'SANMING' } } },
  { glyph: '掌', title: '小六壬速览', desc: '大安留连速喜，掌诀对照研习', to: '/xiaoliuren', accent: 'gold' },
  { glyph: '梅花', title: '梅花易数', desc: '本卦、互卦、变卦与体用生克研习', to: '/meihua' },
  { glyph: '六爻', title: '六爻纳甲', desc: '八宫世应、纳甲六亲与用神旺衰研习', to: '/liuyao', accent: 'jade' },
]

interface ClassicBook {
  seal: string
  tone: '' | 'jade' | 'gold' | 'ink'
  title: string
  author: string
  summary: string
  upcoming?: boolean
}

const CLASSICS: ClassicBook[] = [
  {
    seal: '评注',
    tone: '',
    title: '《子平真诠》',
    author: '沈孝瞻 原著 · 某知名大师 评注',
    summary: '子平格局主干，覆盖月令用神、八格成败救应、相神喜忌与各格取运。',
  },
  {
    seal: '滴天',
    tone: 'jade',
    title: '《滴天髓》',
    author: '原注本 · 任铁樵 阐微',
    summary: '通神论旺衰中和、寒暖燥湿与六亲岁运，并取「任氏曰」补强食伤派出处。',
  },
  {
    seal: '渊海',
    tone: 'ink',
    title: '《渊海子平》',
    author: '宋 · 徐大升 编集',
    summary: '纳入十干脏腑健康倾向、性情及父母兄弟妻妾子息等常规专项补充。',
  },
  {
    seal: '穷通',
    tone: 'jade',
    title: '《穷通宝鉴》',
    author: '《栏江网》 · 某知名大师 评注本',
    summary: '独立调候取用体系，10 天干 × 12 月令 120 组、808 条规则、1,166 处引文。',
  },
  {
    seal: '六壬',
    tone: 'gold',
    title: '《不知名著作》',
    author: '传统民间掌诀古法',
    summary: '六宫掌诀、六种起课与 31 项生活事类占断，古法口诀与白话并呈。',
  },
  {
    seal: '三命',
    tone: 'gold',
    title: '《三命通会》',
    author: '明 · 万民英 著',
    summary: '已接入 1,815 条古籍规则：六十甲子日时断、纳音五行、特殊外格独立参考，并增强各八字专项的文献对照。',
  },
  {
    seal: '梅花',
    tone: '',
    title: '《梅花易数》',
    author: '宋 · 邵雍 撰',
    summary: '先天八卦数起卦，本卦、互卦、变卦与体用生克，401 条规则，附八卦万物类象与六十四卦辞典。',
  },
  {
    seal: '六爻',
    tone: 'jade',
    title: '六爻纳甲文献',
    author: '京房纳甲 · 历代六爻讲义与笔记',
    summary: '汇集六爻纳甲装卦、用神旺衰、动变、专题断法、应期与类象文献，按八宫世应排盘并逐条标注出处。',
  },
]

const PRINCIPLES = [
  { tag: '壹', title: '纯规则对照', desc: '全部笔记由结构化典籍规则匹配生成，杜绝随机发挥与无出处臆断。' },
  { tag: '贰', title: '古白对照', desc: '保留典籍文言断语与原文摘录，同步附带清晰易读的白话解读。' },
  { tag: '叁', title: '存古备览', desc: '以理法为主干，古籍旧说另列备览，便于对照研读。' },
  { tag: '肆', title: '传统文化参考', desc: '基于传统历法与古籍文献整理，仅供文化研究与研习参考，不作现实决策依据。' },
] as const

/* PC-only magnetic primary CTA */
const magOffset = shallowRef({ x: 0, y: 0 })
const canMagnet = () => typeof window !== 'undefined' && window.matchMedia('(hover: hover) and (pointer: fine)').matches
function onMagMove(e: PointerEvent) {
  if (!canMagnet() || e.pointerType !== 'mouse') return
  const el = e.currentTarget as HTMLElement | null
  if (!el) return
  const r = el.getBoundingClientRect()
  magOffset.value = {
    x: (e.clientX - (r.left + r.width / 2)) * 0.1,
    y: (e.clientY - (r.top + r.height / 2)) * 0.2,
  }
}
function onMagLeave() {
  magOffset.value = { x: 0, y: 0 }
}
const magStyle = computed(() =>
  magOffset.value.x || magOffset.value.y
    ? { transform: `translate(${magOffset.value.x}px, ${magOffset.value.y}px)` }
    : undefined,
)

/* Personal quick-access data (silent fetch when logged in) */
const profiles = shallowRef<Profile[]>([])
const records = shallowRef<ReadingListItem[]>([])
const loadingPersonal = shallowRef(false)

async function loadPersonal() {
  if (!auth.isLoggedIn) {
    profiles.value = []
    records.value = []
    return
  }
  loadingPersonal.value = true
  try {
    const [pRes, rRes] = await Promise.allSettled([
      profileApi.list({ size: 4 }, { silent: true }),
      readingApi.list({ size: 4 }, { silent: true }),
    ])
    profiles.value = pRes.status === 'fulfilled' ? pRes.value.list : []
    records.value = rRes.status === 'fulfilled' ? rRes.value.list : []
  } finally {
    loadingPersonal.value = false
  }
}

onMounted(loadPersonal)

/* 六爻统计取自 /meta/liuyao/version，未取到时保持不带数字的原文案 */
const { stats: liuyaoStats } = useLiuyaoStats()
const allSystemCards = computed<SystemCard[]>(() => {
  const s = liuyaoStats.value
  if (!s) return SYSTEMS
  return SYSTEMS.map((c) => (c.to === '/liuyao' ? { ...c, highlights: [...c.highlights.slice(0, 2), `${fmtCount(s.rules)} 条规则 · ${s.topics} 类专题`] } : c))
})
const systemCards = computed(() => allSystemCards.value.filter((c) => extras.canOpen(c.to)))
const allSystemsOn = computed(() => systemCards.value.length === SYSTEMS.length)
const quickTopics = computed(() => QUICK_TOPICS.filter((t) => extras.canOpen(t.to)))
const classicBooks = computed<ClassicBook[]>(() => {
  const s = liuyaoStats.value
  if (!s) return CLASSICS
  return CLASSICS.map((b) => (b.seal === '六爻' ? { ...b, summary: `已接入 ${fmtCount(s.documents)} 份文献、${fmtCount(s.rules)} 条规则、${fmtCount(s.citations)} 处引文：用神旺衰、动变、专题断法、应期与类象，逐条标注出处。` } : b))
})
watch(() => [auth.isLoggedIn, ui.dataVersion], loadPersonal)
</script>

<template>
  <div class="page landing">
    <!-- 1. Hero 主视觉与网站介绍 -->
    <section class="hero" aria-label="知微札记简介">
      <Taiji class="hero-bg" :size="380" bagua />
      <div class="hero-main">
        <div class="hero-badge">
          <span class="seal solid">知微</span>
          <span class="hero-sub serif">zhiweizj.site · 传统历法与古籍研习笔记</span>
        </div>
        <h1 class="hero-title">知微札记</h1>
        <p class="hero-desc">
          面向<strong>传统干支历法排盘</strong>与<strong>古典文献条文研习</strong>：文言原文与白话笔记双显，逐条标注古籍书名、篇章与原文摘录，坚持出处可核、不作无据发挥。<a href="/gua/" class="hero-study">六十四卦与术语 ›</a>
        </p>
        <div class="hero-actions">
          <span v-if="extras.isOn('BAZI')" class="mag-wrap" @pointermove="onMagMove" @pointerleave="onMagLeave">
            <RouterLink to="/bazi" class="cta-primary serif" :style="magStyle">
              <Icon name="chart" :size="18" />
              <span>八字排盘</span>
            </RouterLink>
          </span>
          <RouterLink v-if="extras.isOn('QIONGTONG')" :to="{ path: '/bazi', query: { topic: 'TIAO_HOU' } }" class="cta-jade serif">
            <span>穷通调候</span>
            <span class="cta-pill">独立</span>
          </RouterLink>
          <RouterLink v-if="extras.isOn('SANMING')" :to="{ path: '/bazi', query: { topic: 'SANMING' } }" class="cta-gold serif">
            <span>《三命通会》</span>
          </RouterLink>
          <RouterLink v-if="extras.isOn('XIAOLIUREN')" to="/xiaoliuren" class="cta-gold serif">
            <Icon name="palm" :size="18" />
            <span>小六壬起课</span>
          </RouterLink>
          <RouterLink v-if="extras.isOn('MEIHUA')" to="/meihua" class="cta-gold serif">
            <Icon name="plum" :size="18" />
            <span>梅花易数</span>
          </RouterLink>
          <RouterLink v-if="extras.isOn('LIUYAO')" to="/liuyao" class="cta-gold serif">
            <Icon name="coin" :size="18" />
            <span>六爻纳甲</span>
          </RouterLink>
        </div>
      </div>
      <div class="hero-side serif" aria-hidden="true">
        <span>道</span><span>法</span><span>自</span><span>然</span>
      </div>
    </section>

    <!-- 2. 三大推算体系入口大卡片 -->
    <section v-if="systemCards.length" class="section" aria-labelledby="sec-systems">
      <header class="sec-head">
        <div>
          <h2 id="sec-systems" class="sec-title">{{ allSystemsOn ? '六大研习体系' : '研习体系' }}</h2>
          <p class="sec-sub">{{ allSystemsOn ? '格局扶抑、月令调候、三命古法、马前掌诀、梅花体用与六爻纳甲各有专书，互为参照' : '各体系自有专书，可择一研读' }}</p>
        </div>
      </header>
      <div class="systems-grid">
        <RouterLink v-for="sys in systemCards" :key="sys.title" :to="sys.to" class="card system-card">
          <div class="system-top">
            <span class="seal" :class="sys.tone">{{ sys.seal }}</span>
            <span v-if="sys.badge" class="system-badge">{{ sys.badge }}</span>
          </div>
          <h3 class="system-title">{{ sys.title }}</h3>
          <p class="system-subtitle">{{ sys.subtitle }}</p>
          <p class="system-desc">{{ sys.desc }}</p>
          <ul class="system-tags">
            <li v-for="h in sys.highlights" :key="h" class="tag">{{ h }}</li>
          </ul>
          <span class="system-cta serif">{{ sys.cta }} <Icon name="chevron" :size="15" /></span>
        </RouterLink>
      </div>
    </section>

    <!-- 3. 高频专项快捷入口区 -->
    <section v-if="quickTopics.length" class="section" aria-labelledby="sec-topics">
      <header class="sec-head">
        <div>
          <h2 id="sec-topics" class="sec-title">高频专项快捷入口</h2>
          <p class="sec-sub">直达常用流年、大运、婚恋、事业与速断专题</p>
        </div>
        <RouterLink v-if="extras.isOn('BAZI')" to="/bazi" class="sec-link">全部 13 个八字专项 <Icon name="chevron" :size="14" /></RouterLink>
      </header>
      <div class="topics-grid">
        <RouterLink v-for="t in quickTopics" :key="t.title" :to="t.to" class="topic-card" :class="t.accent">
          <span class="topic-glyph serif" aria-hidden="true">{{ t.glyph }}</span>
          <div class="topic-body">
            <b class="topic-name serif">{{ t.title }}</b>
            <span class="topic-desc">{{ t.desc }}</span>
          </div>
          <Icon name="chevron" :size="15" class="topic-arrow" />
        </RouterLink>
      </div>
    </section>

    <CloudDivider />

    <!-- 4. 典籍依据与推演原则区 -->
    <section class="section" aria-labelledby="sec-classics">
      <header class="sec-head">
        <div>
          <h2 id="sec-classics" class="sec-title">典籍依据与推演原则</h2>
          <p class="sec-sub">已收录 7 部传统经典原著，每条推论均可回溯至原书篇章</p>
        </div>
        <RouterLink to="/about" class="sec-link">查看完整典籍说明 <Icon name="chevron" :size="14" /></RouterLink>
      </header>

      <div class="classics-grid">
        <article v-for="b in classicBooks" :key="b.title" class="classic-book" :class="{ upcoming: b.upcoming }">
          <span class="book-spine" aria-hidden="true"><i v-for="n in 3" :key="n" /></span>
          <div class="classic-head">
            <span class="seal" :class="b.tone">{{ b.seal }}</span>
            <b class="classic-title serif">{{ b.title }}</b>
            <span v-if="b.upcoming" class="upcoming-pill">解析完成 · 待接入</span>
          </div>
          <p class="classic-author">{{ b.author }}</p>
          <p class="classic-summary">{{ b.summary }}</p>
        </article>
      </div>

      <div class="principles-grid">
        <div v-for="p in PRINCIPLES" :key="p.title" class="principle-item">
          <span class="principle-idx serif" aria-hidden="true">{{ p.tag }}</span>
          <div class="principle-body">
            <b class="principle-title serif">{{ p.title }}</b>
            <p class="principle-desc">{{ p.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 5. 个人快捷区（登录态 / 访客态自适应） -->
    <section class="section" aria-labelledby="sec-personal">
      <header class="sec-head">
        <div>
          <h2 id="sec-personal" class="sec-title">{{ auth.isLoggedIn ? '我的命盘与最近推算' : '保存命盘档案与历史报告' }}</h2>
          <p class="sec-sub">{{ auth.isLoggedIn ? '一键选用已存档案重算，或继续查阅近期报告' : '游客即可免费排盘，登录后自动归档您的命盘与收藏' }}</p>
        </div>
        <RouterLink v-if="auth.isLoggedIn" to="/history" class="sec-link">全部记录 <Icon name="chevron" :size="14" /></RouterLink>
      </header>

      <div v-if="auth.isLoggedIn" class="personal-grid">
        <div class="card personal-card">
          <div class="card-title">
            <span>常用命盘档案</span>
            <span class="spacer" />
            <button type="button" class="btn btn-ghost small-btn" @click="ui.openProfileEditor()">
              <Icon name="plus" :size="15" />新建
            </button>
          </div>
          <p v-if="loadingPersonal && !profiles.length" class="muted small">正在读取档案…</p>
          <div v-else-if="!profiles.length" class="personal-empty">
            <p class="muted small">暂无已保存的命盘档案，可立即新建或在排盘后一键保存。</p>
            <button type="button" class="btn" @click="ui.openProfileEditor()"><Icon name="plus" :size="16" />新建命盘档案</button>
          </div>
          <ul v-else class="personal-list">
            <li v-for="p in profiles" :key="p.id">
              <RouterLink :to="extras.chartEntry({ profileId: String(p.id) }) ?? { path: '/profile', query: { tab: 'profiles' } }" class="personal-row">
                <div class="personal-row-head">
                  <b class="personal-name">{{ p.name }}</b>
                  <span class="tag">{{ RELATION_TEXT[p.relation] }} · {{ GENDER_TEXT[p.gender] }}</span>
                  <span v-if="p.isDefault" class="seal">本人</span>
                </div>
                <div class="personal-meta">
                  <PillarsText :text="profilePillarsText(p)" />
                </div>
              </RouterLink>
            </li>
          </ul>
          <RouterLink v-if="profiles.length" :to="{ path: '/profile', query: { tab: 'profiles' } }" class="card-foot-link">
            管理全部命盘档案 <Icon name="chevron" :size="14" />
          </RouterLink>
        </div>

        <div class="card personal-card">
          <div class="card-title">
            <span>最近推算记录</span>
            <span class="spacer" />
            <RouterLink to="/history" class="btn btn-ghost small-btn">历史与收藏</RouterLink>
          </div>
          <p v-if="loadingPersonal && !records.length" class="muted small">正在读取记录…</p>
          <div v-else-if="!records.length" class="personal-empty">
            <p class="muted small">还没有推算记录，选一个推算体系开始体验吧。</p>
            <RouterLink v-if="extras.isOn('BAZI')" to="/bazi" class="btn btn-primary">开始八字排盘</RouterLink>
          </div>
          <ul v-else class="personal-list">
            <li v-for="r in records" :key="r.id">
              <RouterLink :to="'/report/' + r.id" class="personal-row">
                <div class="personal-row-head">
                  <span class="rec-glyph serif">{{ TOPIC_GLYPH[r.topic] }}</span>
                  <b class="personal-name">{{ r.topicName }}<template v-if="r.targetYear"> · {{ r.targetYear }}</template></b>
                  <span v-if="r.profileName" class="tag">{{ r.profileName }}</span>
                  <span class="spacer" />
                  <span class="rec-time">{{ formatDateTime(r.createdAt) }}</span>
                </div>
                <p v-if="r.summaryText" class="rec-summary">{{ r.summaryText }}</p>
              </RouterLink>
            </li>
          </ul>
          <RouterLink v-if="records.length" to="/history" class="card-foot-link">
            查看全部测算记录与收藏 <Icon name="chevron" :size="14" />
          </RouterLink>
        </div>
      </div>

      <div v-else class="card guest-banner">
        <div class="guest-info">
          <span class="seal gold">免费体验</span>
          <h3 class="guest-title">免登录即可排盘起课，注册后永久留存档案</h3>
          <p class="guest-desc">
            游客态可完整体验干支历法排盘、穷通调候与小六壬起课；登录或注册账号后，临时记录将自动归档，支持多档案管理、笔记收藏与脱敏分享。
          </p>
        </div>
        <div class="guest-actions">
          <RouterLink to="/auth" class="btn btn-primary">登录 / 注册</RouterLink>
          <RouterLink :to="{ path: '/auth', query: { mode: 'register' } }" class="btn">免费注册</RouterLink>
          <RouterLink v-if="extras.isOn('BAZI')" to="/bazi" class="btn btn-ghost">先去排盘</RouterLink>
        </div>
      </div>
    </section>

    <footer class="landing-foot">
      <StudyLinks />
      <p class="foot-brand serif">知微札记 · zhiweizj.site</p>
      <p class="foot-copy muted small">© 2026 知微札记 · zhiweizj.site · 传统历法与古籍研习笔记</p>
      <FooterLinks />
      <!-- ICP 备案号预留：下号后在此填写，例如「闽ICP备xxxxxxxx号」 -->
      <p class="notice">免责声明：本站内容源自传统历法与古籍文献整理，仅供文化研究与研习参考，不构成医疗、投资、婚育或其他任何决策建议。</p>
    </footer>
  </div>
</template>

<style scoped>
.landing { gap: 28px; }

/* 1. Hero */
.hero {
  position: relative;
  overflow: hidden;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 24px;
  padding: 40px 44px;
  border-radius: 14px;
  background: radial-gradient(circle at 82% 45%, #302a22, var(--ink) 72%);
  color: #efe3c8;
  border: 1px solid #3c3429;
  box-shadow: 0 12px 32px rgba(22, 21, 19, 0.14);
}
.hero-bg {
  position: absolute;
  right: -68px;
  top: 50%;
  margin-top: -190px;
  color: var(--gold);
  opacity: 0.13;
  pointer-events: none;
  animation: spin 140s linear infinite;
}
.hero-main { position: relative; z-index: 1; max-width: 680px; display: flex; flex-direction: column; gap: 14px; }
.hero-badge { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.hero-sub { font-size: 12px; letter-spacing: 0.2em; color: var(--gold-l); }
.hero-title { font-size: 36px; line-height: 1.2; letter-spacing: 0.14em; color: #f6ead0; }
.hero-desc { font-size: 15px; line-height: 1.85; color: #c8bca6; }
.hero-desc strong { color: #f4e6c6; font-weight: 600; }
.hero-study { color: var(--gold-l); white-space: nowrap; text-decoration: underline; text-underline-offset: 3px; }
.hero-study:hover { color: #f4e6c6; }
.hero-actions { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; margin-top: 6px; max-width: 640px; }
.mag-wrap { display: flex; width: 100%; }
.hero-actions .cta-primary, .hero-actions .cta-jade, .hero-actions .cta-gold { width: 100%; }

.cta-primary, .cta-jade, .cta-gold {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 46px;
  padding: 0 22px;
  border-radius: 8px;
  font-size: 15px;
  letter-spacing: 0.12em;
  white-space: nowrap;
  transition: transform 0.35s var(--spring), background 0.2s, border-color 0.2s, box-shadow 0.2s;
}
.cta-primary {
  background: linear-gradient(180deg, #b43d31, var(--cinnabar-d));
  border: 1px solid var(--cinnabar);
  color: #fbf1e3;
  box-shadow: inset 0 0 0 2px rgba(166, 52, 41, 0.9), inset 0 0 0 3px rgba(212, 178, 122, 0.45), 0 6px 18px rgba(166, 52, 41, 0.32);
}
.cta-primary:hover { background: linear-gradient(180deg, #bf4235, #942e24); }
.cta-jade {
  background: rgba(46, 107, 94, 0.24);
  border: 1px solid rgba(126, 184, 166, 0.55);
  color: #d7eee6;
}
.cta-jade:hover { background: rgba(46, 107, 94, 0.4); border-color: #96cbb9; }
.cta-pill {
  padding: 0 6px;
  border-radius: 3px;
  border: 1px solid rgba(150, 203, 185, 0.65);
  font-family: var(--sans);
  font-size: 11px;
  letter-spacing: 0.06em;
  line-height: 1.5;
  color: #d7eee6;
}
.cta-gold {
  background: rgba(184, 139, 74, 0.16);
  border: 1px solid rgba(212, 178, 122, 0.5);
  color: #f3dfba;
}
.cta-gold:hover { background: rgba(184, 139, 74, 0.28); border-color: var(--gold-l); }

.hero-side {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  font-size: 18px;
  line-height: 1.55;
  color: var(--gold-l);
  padding: 10px 12px;
  border: 1px solid rgba(184, 139, 74, 0.42);
  border-radius: 4px;
  background: rgba(22, 21, 19, 0.35);
}

/* 通用板块标题 */
.section { display: flex; flex-direction: column; gap: 16px; }
.sec-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.sec-title { font-size: 21px; display: flex; align-items: center; gap: 10px; }
.sec-title::before { content: ""; width: 4px; height: 18px; background: var(--cinnabar); border-radius: 1px; flex: none; }
.sec-sub { margin-top: 4px; font-size: 14px; color: var(--muted); }
.sec-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 14px;
  color: var(--cinnabar);
  white-space: nowrap;
}
.sec-link:hover { color: var(--cinnabar-d); }

/* 2. 三大推算体系 */
.systems-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 16px;
}
.systems-grid .system-card { grid-column: span 2; }
.system-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 22px;
  transition: transform 0.25s var(--ease), border-color 0.2s, box-shadow 0.25s;
}
.system-card:hover {
  transform: translateY(-3px);
  border-color: var(--gold);
  box-shadow: 0 10px 26px rgba(60, 45, 25, 0.09);
}
.system-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.system-badge {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--jade-bg);
  color: var(--jade);
  font-size: 12px;
  font-weight: 600;
}
.system-title { font-size: 20px; color: var(--ink-2); }
.system-subtitle { font-size: 13px; color: #876b41; font-family: var(--serif); letter-spacing: 0.06em; }
.system-desc { font-size: 14px; line-height: 1.75; color: var(--text); }
.system-tags { list-style: none; margin: 4px 0 0; padding: 0; display: flex; flex-wrap: wrap; gap: 6px; }
.system-cta {
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px dashed var(--line);
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 14px;
  color: var(--cinnabar);
  letter-spacing: 0.08em;
}

/* 3. 高频专项快捷入口 */
.topics-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.topic-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border-radius: var(--r);
  background: var(--card);
  border: 1px solid var(--line);
  box-shadow: var(--shadow);
  transition: transform 0.2s var(--ease), border-color 0.2s, background 0.2s;
}
.topic-card:hover {
  transform: translateY(-2px);
  border-color: var(--gold);
  background: #fffdf8;
}
.topic-glyph { white-space: nowrap;

  width: 38px;
  height: 38px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: var(--cinnabar-bg);
  color: var(--cinnabar);
  border: 1px solid rgba(166, 52, 41, 0.22);
  font-size: 17px;
}
.topic-card.gold .topic-glyph {
  background: var(--gold-bg);
  color: #8f6a33;
  border-color: rgba(184, 139, 74, 0.35);
}
.topic-body { min-width: 0; flex: 1; display: flex; flex-direction: column; gap: 2px; }
.topic-name { font-size: 15px; color: var(--text); }
.topic-desc { font-size: 12px; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.topic-arrow { color: var(--faint); flex: none; transition: transform 0.2s, color 0.2s; }
.topic-card:hover .topic-arrow { color: var(--cinnabar); transform: translateX(2px); }

/* 4. 典籍依据与推演原则 */
.classics-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}
.classic-book {
  position: relative;
  padding: 15px 16px 15px 34px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  background: linear-gradient(90deg, #f1e8d4, #f9f3e6 28%, #f7f0e1);
  border: 1px solid #dccdb0;
  border-radius: 3px 8px 8px 3px;
}
.classic-book.upcoming {
  background: linear-gradient(90deg, #f5efe2, #fbf8f1 30%, #f9f4e9);
  border: 1px dashed var(--gold);
}
.book-spine {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 18px;
  border-right: 1px solid #d3c2a1;
  display: flex;
  flex-direction: column;
  justify-content: space-around;
}
.book-spine i { height: 1px; background: #a88c5e; position: relative; }
.book-spine i::after {
  content: "";
  position: absolute;
  right: 3px;
  top: -2px;
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: #8c7045;
}
.classic-head { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 8px; }
.classic-title { font-size: 16px; color: #5b3f1f; }
.upcoming-pill {
  margin-left: auto;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--gold-bg);
  border: 1px solid rgba(184, 139, 74, 0.45);
  color: #7c5c26;
  font-size: 11px;
  white-space: nowrap;
}
.classic-author { font-size: 12px; color: #8a7352; }
.classic-summary { font-size: 13px; line-height: 1.7; color: #3a2e22; }
.seal.ink {
  border-color: var(--ink-3);
  color: var(--ink-3);
  box-shadow: inset 0 0 0 1.5px var(--card), inset 0 0 0 2.2px rgba(42, 39, 35, 0.3);
}

.principles-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.principle-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 14px 16px;
  border-radius: var(--r);
  background: var(--card);
  border: 1px solid var(--line);
}
.principle-idx {
  width: 26px;
  height: 26px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 50%;
  border: 1px solid var(--gold);
  background: var(--gold-bg);
  color: #7c5c26;
  font-size: 12px;
}
.principle-body { min-width: 0; display: flex; flex-direction: column; gap: 4px; }
.principle-title { font-size: 15px; color: var(--text); }
.principle-desc { font-size: 13px; line-height: 1.65; color: var(--muted); }

/* 5. 个人快捷区 */
.personal-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.personal-card { display: flex; flex-direction: column; gap: 12px; }
.personal-card .card-title { margin-bottom: 4px; }
.small-btn { min-height: 32px; padding: 0 10px; font-size: 13px; }
.personal-empty {
  padding: 18px 8px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
}
.personal-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.personal-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 11px 13px;
  border-radius: 8px;
  border: 1px solid var(--line);
  background: #fffdf8;
  transition: border-color 0.2s, background 0.2s;
}
.personal-row:hover { border-color: var(--gold); background: #fffbf2; }
.personal-row-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.personal-name { font-size: 15px; color: var(--text); }
.personal-meta { display: flex; align-items: center; }
.rec-glyph {
  width: 24px;
  height: 24px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 5px;
  background: var(--cinnabar-bg);
  color: var(--cinnabar);
  font-size: 13px;
}
.rec-time { font-size: 12px; color: var(--faint); }
.rec-summary {
  font-size: 13px;
  color: var(--muted);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.card-foot-link {
  margin-top: auto;
  padding-top: 8px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: var(--cinnabar);
}

.guest-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  background: linear-gradient(135deg, #fcfaf3, #f5edd9);
  border-color: #dfd0b2;
}
.guest-info { max-width: 640px; display: flex; flex-direction: column; align-items: flex-start; gap: 8px; }
.guest-title { font-size: 19px; color: var(--ink-2); }
.guest-desc { font-size: 14px; line-height: 1.75; color: #5b4d3c; }
.guest-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }

.landing-foot { margin-top: 4px; display: flex; flex-direction: column; align-items: center; gap: 6px; text-align: center; padding-bottom: 8px; }
.foot-brand { margin: 0; font-size: 15px; letter-spacing: 0.18em; color: var(--ink-2); }
.foot-copy { margin: 0; letter-spacing: 0.04em; }
.landing-foot .foot-link { color: inherit; text-decoration: underline; text-underline-offset: 2px; }
.landing-foot .notice { margin: 8px 0 0; max-width: 52em; }

/* Responsive */
@media (max-width: 1060px) {
  .systems-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .systems-grid .system-card { grid-column: auto; }
  .classics-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .topics-grid, .principles-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 860px) {
  .landing { gap: 20px; }
  .hero { padding: 24px 18px; flex-direction: column; align-items: stretch; }
  .hero-side { display: none; }
  .hero-bg { width: 260px; height: 260px; right: -80px; margin-top: -130px; }
  .hero-title { font-size: 26px; letter-spacing: 0.1em; }
  .hero-desc { font-size: 14px; }
  .hero-actions { display: flex; flex-direction: column; align-items: stretch; gap: 10px; max-width: none; }
  .mag-wrap { width: 100%; }
  .cta-primary, .cta-jade, .cta-gold { width: 100%; min-height: 44px; }
  .systems-grid, .classics-grid, .personal-grid { grid-template-columns: minmax(0, 1fr); }
  .systems-grid .system-card:last-child { grid-column: auto; }
  .topics-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .topic-card { padding: 12px; gap: 10px; }
  .topic-glyph { width: 34px; height: 34px; font-size: 15px; }
  .topic-arrow { display: none; }
  .principles-grid { grid-template-columns: minmax(0, 1fr); }
  .guest-banner { flex-direction: column; align-items: stretch; }
  .guest-actions { width: 100%; }
  .guest-actions .btn { flex: 1; }
}
</style>
