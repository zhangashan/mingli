/**
 * 按用户开放内容类别（后台）。契约：docs/content-user-grants-api.md 第 2 节。
 * - GET /admin/users/{id}/content-grants → { userId, username, categories, allCategories }
 * - PUT /admin/users/{id}/content-grants body { categories } 整体覆盖，返回同上结构
 */
import { request } from './http'

export interface GrantCategory {
  key: string
  name: string
  /** 该类别涉及的板块键 */
  modules: string[]
  /** 该类别全局是否隐藏 */
  hidden: boolean
}

export interface UserContentGrants {
  userId: number
  username: string
  /** 该用户已被单独开放的类别键 */
  categories: string[]
  /** 全部类别 */
  allCategories: GrantCategory[]
}

type Raw = Record<string, unknown>
const obj = (v: unknown): Raw => (v && typeof v === 'object' ? (v as Raw) : {})

function normalize(userId: number, raw: unknown): UserContentGrants {
  const o = obj(raw)
  const categories = Array.isArray(o.categories)
    ? o.categories.filter((k): k is string => typeof k === 'string').map((k) => k.trim().toUpperCase())
    : []
  const allCategories: GrantCategory[] = Array.isArray(o.allCategories)
    ? o.allCategories.map((c) => {
        const r = obj(c)
        return {
          key: String(r.key ?? '').toUpperCase(),
          name: typeof r.name === 'string' && r.name ? r.name : String(r.key ?? ''),
          modules: Array.isArray(r.modules) ? r.modules.filter((m): m is string => typeof m === 'string') : [],
          hidden: r.hidden === true,
        }
      }).filter((c) => c.key)
    : []
  return {
    userId: typeof o.userId === 'number' ? o.userId : userId,
    username: typeof o.username === 'string' ? o.username : '',
    categories,
    allCategories,
  }
}

const endpoint = (userId: number) => '/admin/users/' + encodeURIComponent(String(userId)) + '/content-grants'

export const contentUserGrantsApi = {
  get: async (userId: number): Promise<UserContentGrants> =>
    normalize(userId, await request<unknown>({ method: 'GET', url: endpoint(userId) })),
  /** 整体覆盖：提交后该用户的开放集合恰好等于 categories；[] 表示全部收回。 */
  save: async (userId: number, categories: string[]): Promise<UserContentGrants> =>
    normalize(
      userId,
      await request<unknown>({
        method: 'PUT',
        url: endpoint(userId),
        data: { categories: Array.from(new Set(categories.map((k) => k.trim().toUpperCase()))) },
      }),
    ),
}
