/// <reference types="vite/client" />
interface ImportMetaEnv {
  readonly VITE_API_PROXY_TARGET?: string
  /** 用户站地址，用于拼接公开分享链接，默认 https://zhiweizj.site */
  readonly VITE_SITE_ORIGIN?: string
  /** 留言反馈接口 mock 开关，默认开启；设为 false 时请求真实后端 */
  readonly VITE_FEEDBACK_MOCK?: string
}
interface ImportMeta {
  readonly env: ImportMetaEnv
}
