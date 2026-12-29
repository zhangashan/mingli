# 知微札记 · 独立管理后台（admin-web）

独立部署的运营管理后台前端，与用户站 `frontend/` 分离，共用同一 Spring Boot 后端（`/api/v1`）。

## 技术栈

- Vue 3 + TypeScript + Vite 6 + Pinia + Vue Router 4 + Element Plus（按需引入）+ ECharts（按需引入）+ axios
- 版本与用户站 `frontend/` 对齐（Vue 3.5 / Vite 6 / TypeScript 5.7 / vue-tsc 3）

## 本地开发

```bash
cd admin-web
npm ci
npm run dev        # http://localhost:5175 （strictPort，端口被占用时直接报错）
npm run build      # vue-tsc --noEmit && vite build，产物在 dist/
npm run preview    # http://localhost:4175
```

开发时 `/api` 由 Vite 代理到 `http://localhost:8080`，可用环境变量 `VITE_API_PROXY_TARGET` 修改。

| 变量 | 说明 | 默认 |
|---|---|---|
| `VITE_API_PROXY_TARGET` | 开发/预览代理的后端地址 | `http://localhost:8080` |
| `VITE_SITE_ORIGIN` | 用户站地址，用于「公开分享」列表的查看链接 | `https://zhiweizj.site` |


## 页面

| 路由 | 页面 | 说明 |
|---|---|---|
| `/login` | 管理员登录 | 调用 `POST /api/v1/auth/login`，再以 `GET /api/v1/users/me` 校验 `role === 'ADMIN'`，非管理员不保留登录态 |
| `/stats` | 流量看板 | 迁移自用户站 `/admin?tab=stats` |
| `/users` | 用户与防刷 | 迁移自用户站 `/admin?tab=users`：搜索、状态筛选、重置密码、解绑设备、封禁/解封；「详情」打开用户详情抽屉 |
| 用户详情抽屉 | — | 剩余次数、调整次数（必须填原因）、次数流水、被谁邀请、邀请了谁、注销标记 |
| `/quota` | 次数与邀请 | 用户次数列表、邀请记录，可打开用户详情抽屉 |
| `/site-config` | 站点配置 | 注册初始免费次数（默认 99）、游客每日次数（默认 3）、邀请奖励次数（默认 10）、联系作者微信二维码上传（预览，PNG/JPG/WebP，≤ 2 MB） |
| `/gift-codes` | 礼品码管理 | 创建（通用 / 一次性 / 多次，赠送次数、可用总次数、有效期）、列表、筛选、停用（二次确认）、兑换记录 |
| `/reports` | 数据报表 | 注册量、各板块测算量、邀请转化、次日/7 日/30 日留存、礼品码兑换；日期范围选择；ECharts 按需引入 |
| `/modules` | 功能开关 | 6 个板块（八字排盘、梅花易数、穷通调候、六爻纳甲、小六壬起课、《三命通会》）独立开关；关闭前二次确认，保存失败回滚 |
| `/content` | 公告与分享 | 迁移自用户站 `/admin?tab=content`：公告/维护/注册开关、公开分享列表与下架 |
| `/admin?tab=...` | — | 兼容旧地址，重定向到对应页面 |

## 登录与鉴权

- 后端没有单独的管理员登录接口，管理员使用普通登录接口 `POST /api/v1/auth/login`。
- 登录态为 JWT，请求头 `Authorization: Bearer <accessToken>`，保存在 localStorage 键 `zhiwei.admin.accessToken`。
- 所有 `/api/v1/admin/**` 接口由后端 `AdminController.requireAdmin` 校验：未登录返回 401/40101，账号被禁用返回 403/40303，非管理员返回 403/40300。
- 前端路由守卫：无 token 跳 `/login`；`/users/me` 返回的角色不是 `ADMIN` 时清除登录态并回到登录页。接口返回 40101 时清除 token 并跳登录页。
- 前端校验只用于界面控制，真正的权限控制在后端。

## 接口

所有接口均调用真实后端（后端 `feature/admin-backend` 7bba143 已实现礼品码、报表、二维码、注销、板块开关与流水分页）。原先的本地 mock 层（`src/api/mock/`、`VITE_ADMIN_MOCK`）和「接口未就绪（mock）」标记已删除。接口清单见 [docs/admin-api-contract.md](docs/admin-api-contract.md)。

## 接口契约说明（已全部上线）

通用约定沿用 `docs/api-contract.md`：前缀 `/api/v1`，响应 `{ code, message, data }`，管理员 JWT 鉴权；分页请求 `page` 从 0 开始（与现有 `/admin/users` 一致）、`size` 默认 20，分页响应 `{ list, page, size, total }`（下文记为 `Page<T>`）；时间格式 `YYYY-MM-DDTHH:mm:ss+08:00`。

次数与邀请、次数流水、注销标记、二维码、礼品码、报表、功能开关的接口清单与状态见 [docs/admin-api-contract.md](docs/admin-api-contract.md)。其中次数与邀请（含次数配置、用户详情中的次数、流水与邀请关系）已按 `docs/api-contract.md` 第 6 节接入真实接口。

### 用户详情扩展

| 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|
| GET | `/admin/users/{id}/quota/ledger` | query：`page`、`size`，按时间倒序 | `Page<{ id, userId, change, balanceAfter, source, reason, operator, createdAt }>`；`source` 取值 `REGISTER` / `INVITE_REWARD` / `GIFT_CODE` / `CONSUME` / `ADMIN_ADJUST`；`operator` 为管理员账号，系统行为为 null |
| GET | `/admin/users/{id}/cancellation` | — | `{ userId, cancelled, cancelledAt, reason, operator }` |
| PUT | `/admin/users/{id}/cancellation` | `{ cancelled: boolean, reason }`，`reason` 必填 | 更新后的注销标记。仅作运营标记，不删除数据 |

### 联系作者微信二维码

| 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|
| GET | `/admin/site-config/contact-qr` | — | `{ url: string \| null, updatedAt: string \| null }` |
| POST | `/admin/site-config/contact-qr` | `multipart/form-data`，字段 `file`；PNG/JPG/WebP，≤ 2 MB | 上传后的 `{ url, updatedAt }` |
| DELETE | `/admin/site-config/contact-qr` | — | `{ url: null, updatedAt }` |

用户站展示二维码还需要一个公开读取接口（例如在 `/site/public-config` 中增加 `contactQrUrl`），需后端一并考虑。

### 礼品码

| 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|
| GET | `/admin/gift-codes` | query：`keyword?`、`type?`、`status?`、`page`、`size` | `Page<GiftCode>` |
| POST | `/admin/gift-codes` | `{ type, code?, grantQuota, maxRedemptions, validFrom, validTo, remark?, quantity? }` | `GiftCode[]`（批量生成时返回多个） |
| POST | `/admin/gift-codes/{id}/disable` | — | 停用后的 `GiftCode` |
| GET | `/admin/gift-codes/{id}/redemptions` | query：`page`、`size` | `Page<{ id, giftCodeId, code, userId, username, nickname, grantQuota, redeemedAt }>` |

- `GiftCode = { id, code, type, grantQuota, maxRedemptions, redeemedCount, validFrom, validTo, status, remark, createdBy, createdAt }`
- `type`：`UNIVERSAL` 通用（多人可兑，每人一次）、`SINGLE` 一次性（总共一次，`maxRedemptions` 固定 1）、`MULTI` 多次（限定总次数，每人一次）。
- `maxRedemptions`：可兑换总次数，通用码不限时为 null。
- `status`：`ACTIVE` / `DISABLED` / `EXPIRED` / `EXHAUSTED`。
- `code` 留空由后端生成；`quantity` 为一次生成的数量（默认 1，自定义码时为 1）。
- `validFrom` / `validTo` 为 null 表示不限制。

### 数据报表

| 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|
| GET | `/admin/reports/overview` | query：`from`、`to`（`YYYY-MM-DD`，含当天） | `ReportOverview` |

```ts
ReportOverview = {
  from, to,
  registrations: { total, daily: { date, count }[] },
  readings: { total, byModule: { module, moduleName, count }[], daily: { date, count }[] },
  inviteConversion: { registrations, invitedRegistrations, inviters, conversionRate },   // conversionRate 0–1
  retention: {
    summary: { nextDay, day7, day30 },                                                  // 0–1，无法统计时 null
    cohorts: { date, cohortSize, nextDay, day7, day30 }[]                               // 未到期为 null
  },
  giftRedemptions: { total, quotaGranted, daily: { date, count }[] }
}
```

## 部署（独立二级域名）

建议部署到独立二级域名，例如 `admin.zhiweizj.site`，构建产物 `admin-web/dist/` 放到服务器目录（示例 `/var/www/zhiweizj-admin`）。
Nginx 只允许白名单 IP 访问；接口只放行 `/api/v1/admin/**`、`/api/v1/auth/**`、`/api/v1/users/me`（精确匹配）三类，其余 `/api/` 请求一律返回 404；放行的接口反向代理到同一后端 `127.0.0.1:8080`。

后端环境文件中的 `CORS_ALLOWED_ORIGINS` 必须同时包含主站与后台域名，修改后重启后端：

```bash
CORS_ALLOWED_ORIGINS=https://zhiweizj.site,https://admin.zhiweizj.site
```

```nginx
server {
    listen 80;
    server_name admin.zhiweizj.site;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name admin.zhiweizj.site;

    ssl_certificate     /etc/nginx/ssl/admin.zhiweizj.site.pem;
    ssl_certificate_key /etc/nginx/ssl/admin.zhiweizj.site.key;

    # 仅允许白名单 IP 访问（按实际办公/运维出口 IP 修改）
    allow 203.0.113.10;
    allow 198.51.100.0/24;
    deny  all;

    root /var/www/zhiweizj-admin;
    index index.html;
    client_max_body_size 4m;   # 二维码上传，Nginx 默认 1m 不够

    include snippets/zhiweizj-admin-security-headers.conf;

    # 1) 当前用户信息：只精确匹配 /api/v1/users/me
    location = /api/v1/users/me {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 2) 登录 / 退出：/api/v1/auth/**
    location ^~ /api/v1/auth/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 3) 后台接口：/api/v1/admin/**
    location ^~ /api/v1/admin/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 4) 已上传的联系二维码图片（公开只读）
    location = /api/v1/site/contact-qr {
        limit_except GET { deny all; }
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 其他所有 /api/ 请求一律 404
    location /api/ {
        return 404;
    }

    location /assets/ {
        expires 30d;
        # 本 location 内出现 add_header 后，server 级的 add_header 不再继承，因此再次 include
        add_header Cache-Control "public, immutable";
        include snippets/zhiweizj-admin-security-headers.conf;
    }

    # 前端路由 history 模式
    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

说明：
- `location =` 精确匹配优先；`^~` 前缀匹配优先于正则 location，因此三类放行路径不会被后面的规则覆盖；其余 `/api/` 落到 `location /api/ { return 404; }`。
- 后台前端只会请求 `/api/v1/auth/login`、`/api/v1/auth/logout`、`/api/v1/users/me` 和 `/api/v1/admin/**`，另用 `/api/v1/site/contact-qr` 显示二维码图片。
- 安全响应头（HSTS、CSP、防嵌入等）放在公共片段中。部署前把 `docs/nginx/snippets/zhiweizj-admin-security-headers.conf` 复制到 `/etc/nginx/snippets/`。`/assets/` 内设置了 `Cache-Control`，因此在该 location 内再次 `include`，避免静态资源丢失这些头。上线后在浏览器开发者工具确认无 CSP 报错。
- 用户站 Nginx 必须对 `/api/v1/admin` 返回 404，否则可以绕过后台域名的 IP 白名单（见《后端交接与部署文档》6.3）。
- `client_max_body_size` 设为 `4m`，否则上传超过 1MB 的二维码会被 Nginx 以 413 拒绝。
- 后端只在请求来自 `TRUSTED_PROXIES`（默认同机回环地址）时采信 `X-Real-IP`、`X-Forwarded-For` 与 `X-Forwarded-Proto`。
- 用户站 Nginx 可将旧地址 `/admin` 301 到 `https://admin.zhiweizj.site/`（由部署方决定）。

## 与 feature/quota-invite 的合并说明

`feature/quota-invite` 已合入 main（ea90d2c）。本分支已 rebase 到 ea90d2c：
- 用户站 `frontend/src/views/AdminView.vue`（含 quota-invite 新增的「次数与邀请」页签）保持删除。
- quota-invite 在用户站新增、只给后台使用的代码已删除：`frontend/src/components/admin/*`、`frontend/src/composables/useAdminList.ts`，以及 `frontend/src/api/quota.ts` 中的 `adminQuotaApi` 与后台专用类型。
- 用户站用户侧的次数与邀请功能（剩余次数、邀请码、我的邀请等）原样保留。
- 「次数与邀请」后台功能在 `admin-web` 的 `/quota` 与用户详情抽屉中实现，并已接入真实接口。

留言反馈（`/feedback`）和签到配置（站点配置页）已接入留存后端 1148115 的真实接口，mock 已删除。契约见 docs/admin-api-contract.md 第 11、12 节。
