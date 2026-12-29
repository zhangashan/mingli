import type { ContactQr } from '../contactQr'
import { delay, loadJson, nowIso, saveJson } from './mockUtil'

const KEY = 'zhiwei.admin.mock.contactQr'

function readAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(new Error('读取图片失败'))
    reader.readAsDataURL(file)
  })
}

export const contactQrMock = {
  async get(): Promise<ContactQr> {
    await delay()
    return loadJson<ContactQr>(KEY, () => ({ url: null, updatedAt: null }))
  },
  async upload(file: File): Promise<ContactQr> {
    await delay(300)
    const next: ContactQr = { url: await readAsDataUrl(file), updatedAt: nowIso() }
    saveJson(KEY, next)
    return next
  },
  async remove(): Promise<ContactQr> {
    await delay()
    const next: ContactQr = { url: null, updatedAt: nowIso() }
    saveJson(KEY, next)
    return next
  },
}
