/** 功能开关（板块启停）：按 docs/api-contract.md 7.6 真实接口实现。 */
import { request } from './http'

export const MODULE_ENDPOINTS = {
  list: '/admin/modules',
  update: (key: ModuleKey) => `/admin/modules/${key}`,
} as const

export type ModuleKey = 'BAZI' | 'MEIHUA' | 'QIONGTONG' | 'LIUYAO' | 'XIAOLIUREN' | 'SANMING'

export const MODULE_KEYS: readonly ModuleKey[] = ['BAZI', 'MEIHUA', 'QIONGTONG', 'LIUYAO', 'XIAOLIUREN', 'SANMING']

export const MODULE_NAMES: Record<ModuleKey, string> = {
  BAZI: '八字排盘',
  MEIHUA: '梅花易数',
  QIONGTONG: '穷通调候',
  LIUYAO: '六爻纳甲',
  XIAOLIUREN: '小六壬起课',
  SANMING: '《三命通会》',
}

export interface ModuleSwitch {
  key: ModuleKey
  name: string
  enabled: boolean
  updatedAt: string | null
  /** 更新人（管理员账号），从未修改过时为 null */
  updatedBy: string | null
}

export interface ModuleUpdateRequest {
  enabled: boolean
}

export function isModuleKey(v: unknown): v is ModuleKey {
  return typeof v === 'string' && (MODULE_KEYS as readonly string[]).includes(v)
}

export const modulesApi = {
  list: (): Promise<ModuleSwitch[]> =>
    request<ModuleSwitch[]>({ method: 'GET', url: MODULE_ENDPOINTS.list }),
  update: (key: ModuleKey, data: ModuleUpdateRequest): Promise<ModuleSwitch> =>
    request<ModuleSwitch>({ method: 'PUT', url: MODULE_ENDPOINTS.update(key), data }),
}
