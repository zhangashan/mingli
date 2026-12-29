/// <reference types="vite/client" />
interface ImportMetaEnv {
  readonly VITE_API_PROXY_TARGET?: string
  /** 用户站地址，用于拼接公开分享链接，默认 https://zhiweizj.site */
  readonly VITE_SITE_ORIGIN?: string
}
interface ImportMeta {
  readonly env: ImportMetaEnv
}
