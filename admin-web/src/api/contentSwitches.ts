/** 内容显示控制：hidden 为 true 时隐藏该类别。 */
import { request } from './http'

export interface ContentModuleCount {
  module: string
  name: string
  count: number
}

export interface ContentSwitch {
  key: string
  name: string
  description: string
  hidden: boolean
  count: number
  modules: ContentModuleCount[]
  updatedAt: string | null
  updatedBy: string | null
}

export const contentSwitchesApi = {
  list: (): Promise<ContentSwitch[]> => request<ContentSwitch[]>({ method: 'GET', url: '/admin/content-switches' }),
  update: (key: string, hidden: boolean): Promise<ContentSwitch> =>
    request<ContentSwitch>({ method: 'PUT', url: '/admin/content-switches/' + encodeURIComponent(key), data: { hidden } }),
}
