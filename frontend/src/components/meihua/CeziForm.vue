<script setup lang="ts">
import { computed, reactive, shallowRef } from 'vue'
import type { CeziMeta, CeziRequest } from '@/api/cezi'
import Icon from '@/components/ui/Icon.vue'
import CeziChips from './CeziChips.vue'

const { meta, busy } = defineProps<{ meta: CeziMeta; busy: boolean }>()
const emit = defineEmits<{ submit: [req: CeziRequest] }>()

const MAX_OMENS = 3
const EXCLUSIVE = [['CLEAR', 'RAIN'], ['IN_BAMBOO', 'BESIDE_FRUIT_TREE']]
const text = shallowRef('')
const topic = shallowRef('GENERAL')
const extra = reactive({ style: '', spacing: '', shape: '', direction: '', ownElement: '', datetime: '' })
const omens = shallowRef<string[]>([])
const error = shallowRef('')

const clean = computed(() => text.value.replace(/[\s\p{P}]/gu, ''))
const extraCount = computed(() => Object.values(extra).filter(Boolean).length + omens.value.length)
const groups = computed(() => [
  { key: 'style', label: '书写风格', options: meta.styles },
  { key: 'spacing', label: '笔画疏密', options: meta.spacings },
  { key: 'shape', label: '字的体态', options: meta.shapes },
] as const)
const after = computed(() => [
  { key: 'direction', label: '所见所闻在哪一方', options: meta.directions },
  { key: 'ownElement', label: '本人五行', options: meta.elements },
] as const)

function toggle(code: string) {
  if (omens.value.includes(code)) { omens.value = omens.value.filter((c) => c !== code); return }
  const group = EXCLUSIVE.find((g) => g.includes(code)) ?? []
  const rest = omens.value.filter((c) => !group.includes(c))
  if (rest.length < MAX_OMENS) omens.value = [...rest, code]
}
const full = computed(() => omens.value.length >= MAX_OMENS)
function reset() {
  for (const k of Object.keys(extra) as (keyof typeof extra)[]) extra[k] = ''
  omens.value = []
}

function submit() {
  const t = clean.value
  if (!t) { error.value = '请先输入一个汉字'; return }
  if (!/^[\u4e00-\u9fff]+$/.test(t)) { error.value = '请只输入汉字，不要带字母或数字'; return }
  if (t.length > 3) { error.value = '一次最多 3 个字'; return }
  error.value = ''
  const req: CeziRequest = { text: t, topic: topic.value }
  for (const k of Object.keys(extra) as (keyof typeof extra)[]) if (extra[k]) req[k] = extra[k]
  if (omens.value.length) req.omens = omens.value
  emit('submit', req)
}
</script>

<template>
  <section class="card bench" aria-labelledby="cz-title">
    <h2 id="cz-title" class="card-title">测字<span class="spacer" /><span class="muted small hint">依《梅花易数》卷四、卷五拆字古法</span></h2>
    <form class="fields" novalidate @submit.prevent="submit">
      <div class="field entry">
        <label for="cz-text">想测的字 <span>（1–3 个汉字，以一字为宜）</span></label>
        <input id="cz-text" v-model="text" class="input glyph-input serif" maxlength="12" placeholder="清" autocomplete="off" @input="error = ''" />
      </div>
      <CeziChips v-model="topic" :options="meta.topics" label="研习专题" none="" />

      <details class="more">
        <summary>
          <Icon name="chevron" :size="15" class="chev" />
          <span>书写情况与外应（可选）</span>
          <span v-if="extraCount" class="tag">已选 {{ extraCount }} 项</span>
        </summary>
        <div class="more-body">
          <CeziChips v-for="g in groups" :key="g.key" v-model="extra[g.key]" :options="g.options" :label="g.label" />
          <div class="field">
            <span class="label">书写时的所见所闻（最多 {{ MAX_OMENS }} 项）</span>
            <div class="omens" role="group" aria-label="书写时的所见所闻">
              <button v-for="o in meta.omens" :key="o.code" type="button" :aria-pressed="omens.includes(o.code)"
                :disabled="full && !omens.includes(o.code)" @click="toggle(o.code)">{{ o.label }}</button>
            </div>
          </div>
          <CeziChips v-for="g in after" :key="g.key" v-model="extra[g.key]" :options="g.options" :label="g.label" />
          <div class="field">
            <label for="cz-time">书写时间（北京时间，留空即当前时刻）</label>
            <input id="cz-time" v-model="extra.datetime" type="datetime-local" class="input time" />
          </div>
          <button v-if="extraCount" type="button" class="btn clear" @click="reset">清空已选</button>
        </div>
      </details>

      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      <div class="actions">
        <button type="submit" class="btn btn-primary go" :disabled="busy">{{ busy ? '拆解中…' : '拆字' }}</button>
      </div>
    </form>
  </section>
</template>

<style scoped>
.bench, .fields { display: flex; flex-direction: column; gap: 16px; }
.card-title { margin-bottom: 0; }
.hint { font-family: var(--sans); letter-spacing: 0; font-weight: 400; }
.glyph-input { width: 260px; max-width: 100%; height: 76px; font-size: 38px; letter-spacing: 0.2em; text-align: center;
  background: linear-gradient(var(--cinnabar-bg), var(--cinnabar-bg)) center / 100% 1px no-repeat, linear-gradient(var(--cinnabar-bg), var(--cinnabar-bg)) center / 1px 100% no-repeat, #fffefb; }
.more { border: 1px dashed var(--line-2); border-radius: var(--r-s); background: #fbf8f0; }
.more summary { cursor: pointer; list-style: none; display: flex; align-items: center; gap: 8px; min-height: 44px; padding: 0 14px; font-family: var(--serif); color: #5b4a35; }
.more summary::-webkit-details-marker { display: none; }
.chev { transition: transform 0.2s; color: var(--gold); }
.more[open] .chev { transform: rotate(90deg); }
.more-body { display: flex; flex-direction: column; gap: 14px; padding: 4px 14px 16px; }
.omens { display: flex; flex-wrap: wrap; gap: 8px; }
.omens button { min-height: 36px; padding: 0 12px; border: 1px solid var(--line-2); border-radius: 18px; background: #fffefb; color: #5b4a35; font-size: 13px; }
.omens button[aria-pressed="true"] { border-color: var(--jade); background: var(--jade-bg); color: var(--jade); font-weight: 600; }
.omens button:disabled { opacity: 0.45; cursor: not-allowed; }
.time { max-width: 280px; min-height: 42px; font-size: 16px; }
.clear { align-self: flex-start; }
.actions { display: flex; justify-content: flex-end; padding-right: 72px; }
.go { min-height: 46px; min-width: 160px; font-family: var(--serif); font-size: 16px; letter-spacing: 0.3em; text-indent: 0.3em; }
@media (max-width: 860px) { .hint { display: none; } .actions { padding-right: 0; } .go, .glyph-input { width: 100%; } }
</style>
