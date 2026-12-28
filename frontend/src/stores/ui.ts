import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import type { BirthInput, ChartOptions, Profile } from '@/api'
import { readStore, writeStore } from '@/utils/storage'

export interface ProfileDraft {
  profile?: Profile
  birth?: BirthInput
  options?: ChartOptions
}

export const useUiStore = defineStore('ui', () => {
  const saved = readStore('foresight.ui', { collapsed: false, width: 248, order: [] as string[] })
  const collapsed = ref(saved.collapsed)
  const width = ref(saved.width)
  const order = ref<string[]>(saved.order)
  const drawerOpen = ref(false)
  const profileEditor = ref<ProfileDraft | null>(null)
  const dataVersion = ref(0)

  watch([collapsed, width, order], () => writeStore('foresight.ui', { collapsed: collapsed.value, width: width.value, order: order.value }), { deep: true })

  const openProfileEditor = (draft: ProfileDraft = {}) => {
    profileEditor.value = draft
  }
  const bump = () => dataVersion.value++

  return { collapsed, width, order, drawerOpen, profileEditor, dataVersion, openProfileEditor, bump }
})
