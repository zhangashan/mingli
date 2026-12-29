<script setup lang="ts">
import { ref } from 'vue'
import { favoriteApi, type FavoriteKind } from '@/api/retention'
import { toast } from '@/composables/useToast'

const props = defineProps<{ kind: FavoriteKind; content: string; title?: string | null; module?: string | null; sourceLabel?: string | null; refKey?: string | null }>()
const done = ref(false)
const busy = ref(false)

async function save() {
  if (busy.value || done.value || !props.content?.trim()) return
  busy.value = true
  try {
    await favoriteApi.add({
      kind: props.kind,
      content: props.content.trim().slice(0, 5000),
      title: props.title ?? null,
      module: props.module ?? null,
      sourceLabel: props.sourceLabel ?? null,
      refKey: props.refKey ?? null,
    })
    done.value = true
    toast(props.kind === 'CLASSIC' ? '已收藏这段古籍原文' : '已收藏这条结论', 'success')
  } catch {
    /* 错误提示由请求层统一处理 */
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <button type="button" class="save-fav" :class="{ done }" :disabled="busy || done" @click.stop="save">
    {{ done ? '已收藏' : kind === 'CLASSIC' ? '收藏原文' : '收藏结论' }}
  </button>
</template>

<style scoped>
.save-fav { flex: none; min-height: 30px; padding: 0 10px; border: 1px solid var(--line-2); border-radius: 14px; background: var(--card);
  color: var(--muted); font-size: 12px; white-space: nowrap; }
.save-fav:hover:not(:disabled) { color: var(--cinnabar); border-color: var(--cinnabar); }
.save-fav.done { color: var(--cinnabar); border-color: rgba(166, 52, 41, 0.4); background: #fbf1ec; }
@media (max-width: 860px) { .save-fav { min-height: 36px; } }
</style>
