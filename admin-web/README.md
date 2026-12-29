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
| `VITE_ADMIN_MOCK` | 后端尚未提供的接口是否使用本地 mock；`false` 时改为请求真实后端 | `true` |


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

## Mock 开关

- `src/api/mockFlag.ts` 中的 `ADMIN_MOCK_ENABLED` 统一控制后端尚未提供的接口：默认 `true` 走 `src/api/mock/` 下的本地 mock，构建时设置 `VITE_ADMIN_MOCK=false` 则请求真实后端。
- 已上线的接口（登录、流量看板、用户列表、重置密码、解绑、封禁、公告配置、分享）始终走真实后端。
- mock 数据保存在浏览器 localStorage（键前缀 `zhiwei.admin.mock.`），刷新后保留；清除这些键即可恢复初始样本。
- 使用 mock 的页面和区块在界面上标注「接口未就绪（mock）」，顶部栏也会显示该标记。
- api 层按下面的契约定义了路径与 TS 类型，真实接口就绪后只需关闭开关（若字段不同，只需调整对应 api 文件）。

## 待后端提供的接口（建议契约）

通用约定沿用 `docs/api-contract.md`：前缀 `/api/v1`，响应 `{ code, message, data }`，管理员 JWT 鉴权；分页请求 `page` 从 0 开始（与现有 `/admin/users` 一致）、`size` 默认 20，分页响应 `{ list, page, size, total }`（下文记为 `Page<T>`）；时间格式 `YYYY-MM-DDTHH:mm:ss+08:00`。

### 次数与邀请（feature/quota-invite，以其最终契约为准）

| 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|
| GET | `/admin/quota-config` | — | `{ initialFreeQuota, guestDailyQuota, inviteRewardQuota }`（默认 99 / 3 / 10） |
| PUT | `/admin/quota-config` | `{ initialFreeQuota, guestDailyQuota, inviteRewardQuota }`，均为 ≥ 0 整数 | 保存后的配置 |
| GET | `/admin/quotas` | query：`keyword?`、`page`、`size` | `Page<{ userId, username, nickname, remaining, totalGranted, totalUsed, inviteeCount, updatedAt }>` |
| GET | `/admin/users/{id}/quota` | — | `{ userId, remaining, totalGranted, totalUsed, updatedAt }` |
| POST | `/admin/users/{id}/quota/adjust` | `{ delta, reason }`：`delta` 非 0 整数，正数增加、负数扣减；`reason` 必填 | 调整后的用户次数；扣减后小于 0 时返回 400 |
| GET | `/admin/users/{id}/invites` | — | `{ userId, invitedBy: { userId, username, nickname, invitedAt } \| null, invitees: InviteRecord[], inviteeCount }` |
| GET | `/admin/invites` | query：`keyword?`、`page`、`size` | `Page<InviteRecord>` |

`InviteRecord = { id, inviter: { userId, username, nickname }, invitee: { userId, username, nickname }, rewardQuota, createdAt }`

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

    add_header X-Frame-Options DENY always;
    add_header X-Content-Type-Options nosniff always;
    add_header Referrer-Policy no-referrer always;
    add_header X-Robots-Tag "noindex, nofollow" always;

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

    # 其他所有 /api/ 请求一律 404
    location /api/ {
        return 404;
    }

    location /assets/ {
        expires 30d;
        # 本 location 内出现 add_header 后，server 级的 add_header 不再继承，因此在此重复声明安全头
        add_header Cache-Control "public, immutable";
        add_header X-Frame-Options DENY always;
        add_header X-Content-Type-Options nosniff always;
        add_header Referrer-Policy no-referrer always;
        add_header X-Robots-Tag "noindex, nofollow" always;
    }

    # 前端路由 history 模式
    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

说明：
- `location =` 精确匹配优先；`^~` 前缀匹配优先于正则 location，因此三类放行路径不会被后面的规则覆盖；其余 `/api/` 落到 `location /api/ { return 404; }`。
- 后台前端只会请求 `/api/v1/auth/login`、`/api/v1/auth/logout`、`/api/v1/users/me` 和 `/api/v1/admin/**`。
- `/assets/` 内设置了 `Cache-Control`，因此在该 location 内重复声明了 server 级的安全响应头，避免静态资源丢失这些头。
- 如后端依据 `X-Forwarded-For` 记录来源 IP，请确认后端只信任本机 Nginx。
- 用户站 Nginx 可将旧地址 `/admin` 301 到 `https://admin.zhiweizj.site/`（由部署方决定）。

## 与 feature/quota-invite 的合并说明

「次数与邀请」（`feature/quota-invite`）会给用户站 `/admin` 新增「次数与邀请」页签。本分支已经从用户站删除了 `frontend/src/views/AdminView.vue` 和 `/admin` 路由，因此 quota-invite 合入 main 之后，本分支 rebase 到新 main 时，用户站的 `AdminView.vue` 会出现冲突（一边删除、一边修改）。

处理办法：
1. 冲突中用户站的 `frontend/src/views/AdminView.vue` 保持删除，不恢复用户站 `/admin` 页面；quota-invite 在用户站其他文件中新增的 `/admin` 入口链接也一并去掉。
2. 把 quota-invite 在用户站 `/admin` 中新增的「次数与邀请」功能迁到 `admin-web` 的 `/quota`（`src/views/QuotaInviteView.vue`）以及用户详情抽屉（`src/components/UserDetailDrawer.vue`）。
3. 接口路径统一使用 `admin-web/src/api/quota.ts` 中的 `QUOTA_ENDPOINTS`，按 quota-invite 的最终契约校正 `src/api/quota.ts` 中的类型；后端接口可用后将 `VITE_ADMIN_MOCK` 设为 `false`，并确认页面不再显示 mock 标记。
