# Foresight 观象 · 前端

Vue 3 + TypeScript + Vite + Vue Router + Pinia + axios。

## 运行

```bash
npm install
npm run dev       # http://localhost:5174
npm run build     # vue-tsc --noEmit + vite build
npm run preview   # http://localhost:4173
```

## 配置（.env）

- `VITE_USE_MOCK=true`：仅在开发环境（`npm run dev`）启用 Mock 数据，默认关闭，生产构建恒为关闭。页面上没有切换入口，也不再读取 localStorage 中的 `foresight.mode`。
- `VITE_API_PROXY_TARGET=http://localhost:8080`：开发与预览时 `/api` 代理到的后端地址。

Mock 演示账号：`demo / 123456`。Mock 排盘会按输入的公历/农历年月日时（含闰月、时辰不详、真太阳时经度校正）推算四柱，便于在后端就绪前体验自动换算；报告结论仍为演示样例。

## 目录

- `src/api`：契约类型、axios 封装、接口函数、Mock 适配器
- `src/stores`：auth、meta、reading、ui
- `src/components`：layout、ui、form、chart、report、profile
- `src/views`：首页、登录注册、报告、个人中心、分享、典籍说明

## 八字深度报告

- 入口在报告页专题栏首位「深度报告 · 导出 PDF」，页面 `/deep-report`（`src/views/DeepReportView.vue`），接口封装 `src/api/deepReport.ts`。
- `http.ts` 新增 `download()`，下载 PDF 时复用原有的鉴权、次数不足和错误提示处理。
- 每份消耗次数在后台「次数与邀请」的次数配置中修改。
- 后端 PDF 库（OpenHTMLToPDF，LGPL）、字体（Noto Serif SC / 思源宋体，SIL OFL）及 BAZI 板块开关接入点见 `backend/README.md`。
- Mock 模式不支持此功能。


## 八字合盘

页面路由 `/hepan`（`src/views/HepanView.vue`，组件在 `src/components/hepan/`，状态在 `src/stores/hepan.ts`）。最近一次结果与续看凭证保存在 localStorage，切换页签和重新打开不扣次。Mock 模式不支持，需连接真实后端。BAZI 板块开关调用点见 `backend/README.md`。
