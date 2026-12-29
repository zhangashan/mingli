<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  FEEDBACK_STATUS_LABEL, FEEDBACK_TYPE_LABEL, codePointLength, feedbackApi,
  type FeedbackType, type MyFeedbackItem,
} from '@/api/feedback'
import { formatTime } from '@/api/retention'
import { useAuthStore } from '@/stores/auth'

const CONTENT_MAX = 1000
const CONTACT_MAX = 100
const TYPES: FeedbackType[] = ['SUGGESTION', 'BUG', 'OTHER']

const auth = useAuthStore()
const type = ref<FeedbackType>('SUGGESTION')
const content = ref('')
const contact = ref('')
const submitting = ref(false)
const error = ref('')
const success = ref('')
const mine = ref<MyFeedbackItem[]>([])
const mineError = ref('')

const contentLen = computed(() => codePointLength(content.value.trim()))
const contactLen = computed(() => codePointLength(contact.value.trim()))

async function loadMine() {
  if (!auth.isLoggedIn) return
  mineError.value = ''
  try { mine.value = await feedbackApi.mine() } catch (e) { mineError.value = e instanceof Error ? e.message : '加载失败' }
}
onMounted(loadMine)

async function submit() {
  error.value = ''
  success.value = ''
  const text = content.value.trim()
  if (!text) { error.value = '请填写留言内容'; return }
  if (codePointLength(text) > CONTENT_MAX) { error.value = '留言内容不能超过 1000 字'; return }
  if (codePointLength(contact.value.trim()) > CONTACT_MAX) { error.value = '联系方式不能超过 100 字'; return }
  submitting.value = true
  try {
    const body: { type: FeedbackType; content: string; contact?: string } = { type: type.value, content: text }
    if (contact.value.trim()) body.contact = contact.value.trim()
    await feedbackApi.submit(body)
    success.value = '留言已提交，感谢你的反馈。'
    content.value = ''
    contact.value = ''
    await loadMine()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '提交失败，请稍后再试'
  } finally { submitting.value = false }
}
</script>

<template>
  <div class="page feedback-page">
    <div class="page-head">
      <h1>留言反馈</h1>
      <p class="muted">留言仅站方可见，不会公开展示。</p>
    </div>

    <form class="card fb-form" novalidate @submit.prevent="submit">
      <fieldset class="types">
        <legend>留言类型</legend>
        <label v-for="t in TYPES" :key="t" class="type" :class="{ on: type === t }">
          <input v-model="type" type="radio" name="feedback-type" :value="t" />
          <span>{{ FEEDBACK_TYPE_LABEL[t] }}</span>
        </label>
      </fieldset>

      <label class="field">
        <span class="label">留言内容</span>
        <textarea v-model="content" rows="7" placeholder="请描述你的建议或遇到的问题" aria-describedby="fb-count"></textarea>
        <span id="fb-count" class="count" :class="{ over: contentLen > CONTENT_MAX }">{{ contentLen }} / {{ CONTENT_MAX }}</span>
      </label>

      <label class="field">
        <span class="label">联系方式（选填）</span>
        <input v-model="contact" type="text" placeholder="选填，便于我们回复你" autocomplete="off" />
        <span class="count" :class="{ over: contactLen > CONTACT_MAX }">{{ contactLen }} / {{ CONTACT_MAX }}</span>
      </label>

      <p v-if="error" class="msg err" role="alert">{{ error }}</p>
      <p v-if="success" class="msg ok" role="status" data-testid="feedback-success">{{ success }}</p>
      <button type="submit" class="btn primary" :disabled="submitting">{{ submitting ? '提交中…' : '提交留言' }}</button>
      <p class="muted small">每位用户、每台设备或每个 IP 每天最多提交 5 条。</p>
    </form>

    <section v-if="auth.isLoggedIn" class="card mine" aria-label="我的留言">
      <h2>我的留言</h2>
      <p v-if="mineError" class="msg err">{{ mineError }}</p>
      <p v-else-if="!mine.length" class="muted">还没有留言。</p>
      <ul v-else class="mine-list">
        <li v-for="m in mine" :key="m.id" class="mine-item">
          <div class="row">
            <span class="tag">{{ FEEDBACK_TYPE_LABEL[m.type] }}</span>
            <span class="status" :class="m.status === 'HANDLED' ? 'done' : ''">{{ FEEDBACK_STATUS_LABEL[m.status] }}</span>
            <span class="muted small time">{{ formatTime(m.createdAt) }}</span>
          </div>
          <p class="text">{{ m.content }}</p>
          <p v-if="m.contact" class="muted small">联系方式：{{ m.contact }}</p>
        </li>
      </ul>
    </section>
    <p v-else class="muted small guest-tip">登录后可以在这里查看自己的留言和处理状态。<RouterLink to="/auth">去登录</RouterLink></p>
  </div>
</template>

<style scoped>
.feedback-page { display: flex; flex-direction: column; gap: 16px; max-width: 760px; }
.fb-form, .mine { display: flex; flex-direction: column; gap: 14px; padding: 18px; min-width: 0; }
.types { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 8px; }
.types legend { font-size: 14px; margin-bottom: 8px; padding: 0; }
.type { display: inline-flex; align-items: center; gap: 6px; padding: 6px 14px; border: 1px solid var(--line); border-radius: 999px; cursor: pointer; }
.type.on { border-color: var(--cinnabar); color: var(--cinnabar); }
.field { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.label { font-size: 14px; }
textarea, input[type='text'] { width: 100%; box-sizing: border-box; font: inherit; padding: 10px; border: 1px solid var(--line); border-radius: var(--r-s); background: var(--card); color: inherit; }
textarea { resize: vertical; }
.count { align-self: flex-end; font-size: 12px; color: var(--muted); }
.count.over { color: var(--cinnabar); }
.msg { margin: 0; }
.err { color: var(--cinnabar); }
.ok { color: #2e7d32; }
.btn.primary { align-self: flex-start; }
.mine h2 { font-size: 18px; margin: 0; }
.mine-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.mine-item { border-top: 1px solid var(--line); padding-top: 10px; min-width: 0; }
.row { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.tag { font-size: 12px; padding: 2px 8px; border-radius: 999px; background: rgba(0, 0, 0, 0.05); }
.status { font-size: 12px; color: var(--gold, #a67c2d); }
.status.done { color: #2e7d32; }
.time { margin-left: auto; }
.text { margin: 6px 0 0; white-space: pre-wrap; overflow-wrap: anywhere; }
.guest-tip { margin: 0; }
</style>
