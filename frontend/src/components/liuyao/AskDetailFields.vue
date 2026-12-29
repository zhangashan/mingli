<script setup lang="ts">
import { computed, watch } from 'vue'
import type { LiuyaoDominantValue } from '@/api'
import Icon from '@/components/ui/Icon.vue'
import JellySwitch from '@/components/ui/JellySwitch.vue'
import { DOMINANT_HINT, DOMINANT_VALUES, HORIZONS, askDetailParams, emptyAskDetail, type AskDetail } from './liuyao'

const { subscenes, topicTitle } = defineProps<{ subscenes: string[]; topicTitle: string }>()
const model = defineModel<AskDetail>({ required: true })

const patch = (p: Partial<AskDetail>) => { model.value = { ...model.value, ...p } }
const filled = computed(() => Object.keys(askDetailParams(model.value)).length)
const major = computed({ get: () => model.value.isMajorMatter, set: (v: boolean) => patch({ isMajorMatter: v }) })
const hint = computed(() => (model.value.dominantValue ? DOMINANT_HINT[model.value.dominantValue] + '；再点一次取消' : '按所问之事的主事时段四选一'))

watch(() => [topicTitle, subscenes], () => {
  if (model.value.subscene && !subscenes.includes(model.value.subscene)) patch({ subscene: '' })
})
const toggleDominant = (v: LiuyaoDominantValue) => patch({ dominantValue: model.value.dominantValue === v ? '' : v })
const valueOf = (e: Event) => (e.target as HTMLSelectElement).value
</script>

<template>
  <details class="ask">
    <summary>
      <Icon name="chevron" :size="15" class="chev" />
      <span class="serif ask-title">细化问事（可选）</span>
      <span v-if="filled" class="tag filled">已填 {{ filled }} 项</span>
    </summary>
    <div class="ask-body">
      <p class="muted small ask-note">填写后可匹配更多细分规则；留空也可照常装卦。</p>
      <div class="grid-2 ask-grid">
        <div class="field">
          <label for="ly-subscene">细分场景</label>
          <select id="ly-subscene" class="select" :value="model.subscene" :disabled="!subscenes.length" @change="patch({ subscene: valueOf($event) })">
            <option value="">{{ subscenes.length ? '不指定（据问题或专题推断）' : topicTitle + '专题暂无细分场景' }}</option>
            <option v-for="s in subscenes" :key="s" :value="s">{{ s }}</option>
          </select>
        </div>
        <div class="field">
          <label for="ly-horizon">时间跨度</label>
          <select id="ly-horizon" class="select" :value="model.horizon" @change="patch({ horizon: valueOf($event) as AskDetail['horizon'] })">
            <option value="">不指定</option>
            <option v-for="h in HORIZONS" :key="h" :value="h">{{ h }}</option>
          </select>
        </div>
        <div class="field">
          <span id="ly-dominant-label" class="label">主事四值</span>
          <div class="seg block" role="group" aria-labelledby="ly-dominant-label">
            <button v-for="v in DOMINANT_VALUES" :key="v" type="button" :aria-pressed="model.dominantValue === v" @click="toggleDominant(v)">{{ v }}</button>
          </div>
          <p class="muted small">{{ hint }}</p>
        </div>
        <div class="field">
          <span class="label" aria-hidden="true">是否重大事项</span>
          <div class="row major"><JellySwitch v-model="major" label="是否重大事项" /><span class="muted small">{{ major ? '是，按重大事项参看' : '未标注' }}</span></div>
        </div>
      </div>
      <button v-if="filled" type="button" class="btn btn-ghost clear" @click="model = emptyAskDetail()">清空细化项</button>
    </div>
  </details>
</template>

<style scoped>
.ask { border: 1px dashed var(--line-2); border-radius: var(--r-s); background: #fbf8f0; min-width: 0; }
.ask summary { cursor: pointer; list-style: none; display: flex; align-items: center; gap: 8px; min-height: 46px; padding: 0 14px; color: #5b4a35; }
.ask summary::-webkit-details-marker { display: none; }
.chev { transition: transform 0.2s; color: var(--gold); flex: none; }
.ask[open] .chev { transform: rotate(90deg); }
.filled { color: #8f6a33; background: var(--gold-bg); }
.ask-body { display: flex; flex-direction: column; gap: 12px; padding: 2px 14px 14px; }
.seg button { min-height: 36px; padding: 0 8px; }
.major { min-height: 42px; padding-left: 4px; }
.clear { align-self: flex-start; font-size: 13px; color: var(--muted); }
@media (max-width: 860px) { .ask-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
