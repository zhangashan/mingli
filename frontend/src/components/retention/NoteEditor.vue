<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { noteApi, type NoteTarget } from '@/api/retention'
import { toast } from '@/composables/useToast'

const props = defineProps<{ targetType: NoteTarget; targetId: number; compact?: boolean }>()
const emit = defineEmits<{ saved: [] }>()
const MAX = 2000
const text = ref('')
const noteId = ref<number | null>(null)
const busy = ref(false)
const loaded = ref(false)
const count = computed(() => Array.from(text.value).length)

async function load() {
  loaded.value = false
  try {
    const n = await noteApi.of(props.targetType, props.targetId)
    noteId.value = n?.id ?? null
    text.value = n?.content ?? ''
  } catch {
    noteId.value = null
    text.value = ''
  } finally {
    loaded.value = true
  }
}
watch(() => [props.targetType, props.targetId], load, { immediate: true })

async function save() {
  if (count.value > MAX) { toast('笔记不能超过2000字', 'error'); return }
  busy.value = true
  try {
    const n = await noteApi.save(props.targetType, props.targetId, text.value)
    noteId.value = n?.id ?? null
    toast(n ? '笔记已保存' : '笔记已清空', 'success')
    emit('saved')
  } catch { /* handled */ } finally { busy.value = false }
}
async function remove() {
  if (!noteId.value) { text.value = ''; return }
  busy.value = true
  try {
    await noteApi.remove(noteId.value)
    noteId.value = null
    text.value = ''
    toast('笔记已删除', 'success')
    emit('saved')
  } catch { /* handled */ } finally { busy.value = false }
}
</script>

<template>
  <div class="note-editor">
    <label class="lbl">个人笔记 <span class="muted small">（仅自己可见，纯文本，最多 2000 字）</span></label>
    <textarea v-model="text" :rows="compact ? 3 : 6" :disabled="!loaded" maxlength="4000" placeholder="写下自己的理解或待查之处…" />
    <div class="bar">
      <span class="small" :class="count > MAX ? 'over' : 'muted'">{{ count }} / {{ MAX }}</span>
      <span class="spacer" />
      <button v-if="noteId" type="button" class="btn btn-sm" :disabled="busy" @click="remove">删除笔记</button>
      <button type="button" class="btn btn-sm btn-primary" :disabled="busy || !loaded || count > MAX" @click="save">保存笔记</button>
    </div>
  </div>
</template>

<style scoped>
.note-editor { display: flex; flex-direction: column; gap: 8px; min-width: 0; }
.lbl { font-size: 14px; }
textarea { width: 100%; box-sizing: border-box; resize: vertical; padding: 10px 12px; border: 1px solid var(--line-2); border-radius: var(--r-s);
  background: #fffdf8; font: inherit; line-height: 1.7; }
.bar { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.spacer { flex: 1; }
.over { color: var(--cinnabar); }
.btn-sm { min-height: 34px; padding: 0 12px; font-size: 14px; }
</style>
