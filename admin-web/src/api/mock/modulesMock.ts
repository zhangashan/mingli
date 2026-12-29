import type { ModuleKey, ModuleSwitch, ModuleUpdateRequest } from '../modules'
import { MODULE_KEYS, MODULE_NAMES, isModuleKey } from '../modules'
import { delay, loadJson, nowIso } from './mockUtil'

const KEY = 'zhiwei.admin.mock.modules'

function seed(): ModuleSwitch[] {
  return MODULE_KEYS.map((key) => ({ key, name: MODULE_NAMES[key], enabled: true, updatedAt: null, updatedBy: null }))
}

function read(): ModuleSwitch[] {
  const stored = loadJson<ModuleSwitch[]>(KEY, seed)
  // 补齐缺失板块，默认开启
  return MODULE_KEYS.map((key) => stored.find((m) => m.key === key) ?? { key, name: MODULE_NAMES[key], enabled: true, updatedAt: null, updatedBy: null })
}

export const modulesMock = {
  async list(): Promise<ModuleSwitch[]> {
    await delay()
    return read()
  },
  async update(key: ModuleKey, data: ModuleUpdateRequest): Promise<ModuleSwitch> {
    await delay(300)
    if (!isModuleKey(key)) throw new Error('未知板块：' + String(key))
    const all = read()
    const item = all.find((m) => m.key === key)!
    item.enabled = !!data.enabled
    item.updatedAt = nowIso()
    item.updatedBy = 'admin'
    // 不吞掉存储异常，便于保存失败时页面回滚
    localStorage.setItem(KEY, JSON.stringify(all))
    return { ...item }
  },
}
