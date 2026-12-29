/// <reference types="vite/client" />
interface ImportMetaEnv {
  readonly VITE_API_PROXY_TARGET?: string
  /** 用户站地址，用于拼接公开分享链接，默认 https://zhiweizj.site */
  readonly VITE_SITE_ORIGIN?: string
  /** 未就绪接口是否使用 mock，默认 true；设为 false 请求真实后端 */
  readonly VITE_ADMIN_MOCK?: string
}
interface ImportMeta {
  readonly env: ImportMetaEnv
}
