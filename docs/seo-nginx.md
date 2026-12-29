# SEO 静态页与 Nginx 部署说明

## 1. 方案

`frontend/seo/` 是一套独立的 vite-ssg 应用。`npm run build` 先照常构建 SPA，再把 SEO 页面预渲染成纯静态 HTML，合并到 `dist/`。现有 `frontend/src/`、`index.html`、`vite.config.ts` 均未改动。

| 路径 | 内容 | 页数 |
| --- | --- | --- |
| `/gua/` | 六十四卦索引 + 详情 | 65 |
| `/jiazi/` | 六十甲子索引 + 详情 | 61 |
| `/term/` | 术语索引 + 词条 | 42 |
| `/books/` | 古籍导读索引 + 详情 | 9 |

同时生成 `/sitemap.xml`、`/robots.txt`、`/og-cover.png`。每页输出为 `<路径>/index.html`，规范地址带结尾斜杠。

## 2. 构建与维护

```bash
cd frontend
npm ci
npm run build        # SPA + SEO 静态页
npm run seo:build    # 只重新生成 SEO 静态页（需已有 dist/）
npm run build:spa    # 只构建 SPA
```

- vite-ssg 28 要求 Node 20 及以上。
- 自撰文案在 `frontend/seo/content/`，页面组装在 `frontend/seo/pages.mjs`。
- 古籍原文和对照表抽取自 `backend/src/main/resources/rules`，快照为 `frontend/seo/data/classics.json`。后端相关数据变更后执行 `npm run seo:extract`。
- `frontend/seo/check.mjs` 在构建末尾检查元信息、站内链接和禁用词，不通过则构建失败。
- 备案号目前留空。下发后在 `frontend/seo/app/App.vue` 的 `<footer>` 内补上。
- SPA 页脚（`frontend/src/components/layout/StudyLinks.vue`）和首页简介区用普通 `<a href>` 链接到静态页。不要改成 `RouterLink`，否则会被 SPA 的兜底路由重定向到首页。

## 3. Nginx 配置

现有配置 `try_files $uri $uri/ /index.html;` 已经能访问这些静态页。建议在原 HTTPS `server` 块中、`location /` 之前加入下列片段，其余证书、`/api/`、`/assets/` 配置保持不变。

先把仓库中的 `docs/nginx/snippets/zhiweizj-security-headers.conf` 复制到 `/etc/nginx/snippets/`。片段内容：

```nginx
add_header Strict-Transport-Security "max-age=31536000; includeSubDomains" always;
add_header Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'" always;
add_header X-Frame-Options DENY always;
add_header X-Content-Type-Options nosniff always;
add_header Referrer-Policy strict-origin-when-cross-origin always;
```

在 `server` 块中加入：

```nginx
# server 级安全响应头（替换原来逐条书写的 add_header）
include snippets/zhiweizj-security-headers.conf;

gzip on;
gzip_types text/css application/javascript application/xml text/xml text/plain image/svg+xml;

# 站点地图与 robots
location = /sitemap.xml {
    default_type application/xml;
    add_header Cache-Control "public, max-age=3600";
    include snippets/zhiweizj-security-headers.conf;
    try_files $uri =404;
}
location = /robots.txt {
    default_type text/plain;
    add_header Cache-Control "public, max-age=3600";
    include snippets/zhiweizj-security-headers.conf;
    try_files $uri =404;
}

# 分享封面
location = /og-cover.png {
    add_header Cache-Control "public, max-age=604800";
    include snippets/zhiweizj-security-headers.conf;
    try_files $uri =404;
}

# SEO 静态页：优先返回预渲染文件；不存在的地址返回 404，避免软 404
location ~ ^/(gua|jiazi|term|books)(/|$) {
    absolute_redirect off;
    add_header Cache-Control "public, max-age=600, must-revalidate";
    include snippets/zhiweizj-security-headers.conf;
    try_files $uri $uri/ $uri.html =404;
}

# 私有页面不收录
location ~ ^/(admin|profile|history|invite|auth|register|report|reading|share)(/|$) {
    add_header X-Robots-Tag "noindex, nofollow" always;
    add_header Cache-Control "no-cache, no-store, must-revalidate";
    include snippets/zhiweizj-security-headers.conf;
    try_files $uri /index.html;
}

# 其余路径：静态文件优先，找不到再回退 SPA
location / {
    add_header Cache-Control "no-cache, no-store, must-revalidate";
    include snippets/zhiweizj-security-headers.conf;
    try_files $uri $uri/ $uri.html /index.html;
}
```

说明：

- 访问 `/gua` 这类不带斜杠的目录时，Nginx 会 301 到 `/gua/`，与 canonical 一致。
- `location` 内写了 `add_header` 后不会继承 `server` 级的响应头，所以每个这样的 `location` 都 `include` 了同一份安全头片段。原有的 `/assets/` 若自带 `add_header`，也要加上这一行。SEO 页只有 JSON-LD 和内联样式，与该 CSP 兼容。
- 缓存策略：带哈希的 `/assets/` 缓存一年；SEO 页面缓存 10 分钟，过期后用 ETag 校验；sitemap 和 robots 缓存 1 小时；SPA 入口不缓存。若前面有 CDN，发布后刷新这四个目录和 sitemap。
- 修改后执行 `nginx -t && nginx -s reload`。

上线检查：

```bash
curl -I https://zhiweizj.site/gua/01-qian/   # 200
curl -I https://zhiweizj.site/gua            # 301 -> /gua/
curl -I https://zhiweizj.site/gua/none/      # 404
curl -I https://zhiweizj.site/bazi           # 200，SPA
curl https://zhiweizj.site/robots.txt
curl -sI https://zhiweizj.site/auth | grep -iE 'strict-transport|content-security|x-frame|x-content-type|referrer-policy'   # 应有 5 行
```

- [ ] 每个自带 `add_header` 的 `location` 都已 `include snippets/zhiweizj-security-headers.conf;`
- [ ] 对 `/`、`/auth`、`/gua/` 和任一 `/assets/` 文件执行 `curl -I`，均返回 HSTS、CSP、X-Frame-Options、X-Content-Type-Options、Referrer-Policy 五项

## 4. robots.txt

禁止抓取 `/api/`、`/admin`、`/profile`、`/history`、`/invite`、`/auth`、`/register`、`/report/`、`/reading/`、`/share/`，并声明 `Sitemap: https://zhiweizj.site/sitemap.xml`。列表在 `frontend/seo/build.mjs` 的 `PRIVATE` 中维护。robots.txt 只约束守规矩的爬虫，不能代替鉴权。

## 5. 提交站点地图

两个平台的验证文件（HTML 或 XML）放进 `frontend/public/` 后重新构建即可；也可以把验证用的 meta 标签加到 `frontend/index.html`。

**百度搜索资源平台**（https://ziyuan.baidu.com）

1. 添加站点 `https://zhiweizj.site` 并完成验证。
2. 在「普通收录 → sitemap」提交 `https://zhiweizj.site/sitemap.xml`。
3. 若账号暂无 sitemap 配额，改用「API 提交」或手动提交。API token 只保存在服务器环境变量中，不要写进仓库。
4. 用「Robots」工具和「抓取诊断」确认页面可抓取。

**Bing Webmaster Tools**（https://www.bing.com/webmasters）

1. 添加并验证站点。
2. 在 Sitemaps 中提交 `https://zhiweizj.site/sitemap.xml`。
3. 用 URL Inspection 抽查几个页面。后续如需更快收录，可接入 IndexNow。
