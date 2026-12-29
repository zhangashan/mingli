# 知微札记 · 独立管理后台（admin-web）

独立部署的运营管理后台前端，与用户站 `frontend/` 分离，共用同一 Spring Boot 后端（`/api/v1`）。

## 技术栈

- Vue 3 + TypeScript + Vite 6 + Pinia + Vue Router 4 + Element Plus + axios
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
| `/users` | 用户与防刷 | 迁移自用户站 `/admin?tab=users`：搜索、状态筛选、重置密码、解绑设备、封禁/解封 |
| `/quota` | 次数与邀请 | 预留位置，待「次数与邀请」后端接口合入后实现 |
| `/content` | 公告与分享 | 迁移自用户站 `/admin?tab=content`：站点配置、公开分享列表与下架 |
| `/admin?tab=...` | — | 兼容旧地址，重定向到对应页面 |

## 登录与鉴权

- 后端没有单独的管理员登录接口，管理员使用普通登录接口 `POST /api/v1/auth/login`。
- 登录态为 JWT，请求头 `Authorization: Bearer <accessToken>`，保存在 localStorage 键 `zhiwei.admin.accessToken`。
- 所有 `/api/v1/admin/**` 接口由后端 `AdminController.requireAdmin` 校验：未登录返回 401/40101，账号被禁用返回 403/40303，非管理员返回 403/40300。
- 前端路由守卫：无 token 跳 `/login`；`/users/me` 返回的角色不是 `ADMIN` 时清除登录态并回到登录页。接口返回 40101 时清除 token 并跳登录页。
- 前端校验只用于界面控制，真正的权限控制在后端。

## 部署（独立二级域名）

建议部署到独立二级域名，例如 `admin.zhiweizj.site`，构建产物 `admin-web/dist/` 放到服务器目录（示例 `/var/www/zhiweizj-admin`）。
Nginx 只允许白名单 IP 访问，并把 `/api/` 反向代理到同一后端 `127.0.0.1:8080`。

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

    # 后台接口与登录接口代理到同一后端
    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /assets/ {
        expires 30d;
        add_header Cache-Control "public, immutable";
    }

    # 前端路由 history 模式
    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

说明：
- 后台接口实际前缀是 `/api/v1/admin/**`，登录为 `/api/v1/auth/login`、当前用户为 `/api/v1/users/me`，因此反代整个 `/api/`。
- 如后端依据 `X-Forwarded-For` 记录来源 IP，请确认后端只信任本机 Nginx。
- 用户站 Nginx 可将旧地址 `/admin` 301 到 `https://admin.zhiweizj.site/`（由部署方决定）。
