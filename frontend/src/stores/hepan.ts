import { defineStore } from 'pinia'
import { ref, shallowRef } from 'vue'
import { hepanApi, type HepanRequest, type HepanResult } from '@/api/hepan'
import { session } from '@/api/session'
import { fromInput, toInput } from '@/components/hepan/draft'
import { readStore, removeStore, scopedKey, writeStore } from '@/utils/storage'

interface Saved {
  request: HepanRequest
  result: HepanResult
  pass: string | null
  owner: string
}

const KEY = scopedKey('hepan')
const owner = () => (session.accessToken ? 'u:' + session.accessToken.slice(-16) : 'g')

function fresh(s: Saved | null): s is Saved & { pass: string } {
  return !!s?.pass && s.owner === owner() && Number(s.pass.split('.')[0]) * 1000 > Date.now() + 60_000
}

export const useHepanStore = defineStore('hepan', () => {
  const stored = readStore<Saved | null>(KEY, null)
  const saved = shallowRef<Saved | null>(stored && stored.owner === owner() ? stored : null)
  const loading = ref(false)

  function canResume(request: HepanRequest): boolean {
    return fresh(saved.value) && JSON.stringify(saved.value.request) === JSON.stringify(request)
  }

  async function submit(request: HepanRequest): Promise<void> {
    if (loading.value) return
    loading.value = true
    let pass: string | null = null
    try {
      const result = await hepanApi.compare(request, {
        readingPass: canResume(request) ? saved.value!.pass : null,
        onReadingPass: (p) => (pass = p),
      })
      saved.value = { request, result, pass, owner: owner() }
      writeStore(KEY, saved.value)
    } finally {
      loading.value = false
    }
  }

  /** 从测算历史重新打开：沿用快照与绑定两张盘的续看凭证，不发请求、不扣次。 */
  function restore(request: HepanRequest, result: HepanResult, pass: string | null) {
    const normalized = { partyA: toInput(fromInput(request.partyA)), partyB: toInput(fromInput(request.partyB)) }
    saved.value = { request: normalized, result, pass, owner: owner() }
    writeStore(KEY, saved.value)
  }

  /** 回到页面时丢弃其他登录身份留下的结果。 */
  function sync() {
    if (saved.value && saved.value.owner !== owner()) {
      saved.value = null
      removeStore(KEY)
    }
  }

  return { saved, loading, canResume, submit, restore, sync }
})
