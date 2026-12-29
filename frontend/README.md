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

- `VITE_USE_MOCK=true`：仅在开发环境（`npm run dev`）启用 Mock 数据，默认关闭，生产构建恒为关闭。页面上没有切换入口，也不再读取 localStorage 中的 `foresight.mode`。
- `VITE_API_PROXY_TARGET=http://localhost:8080`：开发与预览时 `/api` 代理到的后端地址。

Mock 演示账号：`demo / 123456`。Mock 排盘会按输入的公历/农历年月日时（含闰月、时辰不详、真太阳时经度校正）推算四柱，便于在后端就绪前体验自动换算；报告结论仍为演示样例。

## 目录

- `src/api`：契约类型、axios 封装、接口函数、Mock 适配器
- `src/stores`：auth、meta、reading、ui
- `src/components`：layout、ui、form、chart、report、profile
- `src/views`：首页、登录注册、报告、个人中心、分享、典籍说明
