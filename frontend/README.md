# Foresight 观象 · 前端

Vue 3 + TypeScript + Vite + Vue Router + Pinia + axios。

## 运行

```bash
npm install
npm run dev       # http://localhost:5173
npm run build     # vue-tsc --noEmit + vite build
npm run preview   # http://localhost:4173
```

## 配置（.env）

- `VITE_USE_MOCK=true`：默认使用 Mock 数据。页面右上角的「Mock / 后端」按钮可随时切换，切换结果保存在 localStorage。
- `VITE_API_PROXY_TARGET=http://localhost:8080`：开发与预览时 `/api` 代理到的后端地址。

Mock 演示账号：`demo / 123456`。Mock 排盘会按输入的公历/农历年月日时（含闰月、时辰不详、真太阳时经度校正）推算四柱，便于在后端就绪前体验自动换算；报告结论仍为演示样例。

## 目录

- `src/api`：契约类型、axios 封装、接口函数、Mock 适配器
- `src/stores`：auth、meta、reading、ui
- `src/components`：layout、ui、form、chart、report、profile
- `src/views`：首页、登录注册、报告、个人中心、分享、典籍说明

## 八字合盘

页面路由 `/hepan`（`src/views/HepanView.vue`，组件在 `src/components/hepan/`，状态在 `src/stores/hepan.ts`）。最近一次结果与续看凭证保存在 localStorage，切换页签和重新打开不扣次。Mock 模式不支持，需连接真实后端。BAZI 板块开关调用点见 `backend/README.md`。
