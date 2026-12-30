# 按用户开放内容类别：接口契约

适用：后台管理端（admin-web）与前台（frontend）对接「按用户开放内容类别」。后端实现位于 backend/。

## 1. 生效规则

某内容类别对某访问者**显示**，当且仅当：

- 全局开关 `/api/v1/admin/content-switches` 中该类别为**显示**（hidden = false），**并且**
- 该访问者是**已登录用户**，且管理员已为该用户单独开放该类别。

其他约定：

- 所有用户默认不开放任何类别。新建用户、未配置过的用户都看不到这些类别。
- 未登录访客（无登录态、仅游客令牌 X-Guest-Token、登录态无效或已过期）一律视为未授权，**全部类别隐藏**。
- 全局开关设为隐藏的类别，即使给某用户开放了，该用户也看不到。
- 全局开关本身的存储、`/api/v1/admin/content-switches` 接口及其行为不变。
- 有效隐藏集合 = 全局隐藏的类别 ∪ 该用户未被开放的类别。匿名时 = 全部类别。
- 类别键沿用现有 11 个：SHENSHA、CHILD_SHA、DEATH_DATE、FEMALE_NEGATIVE、KIN_HARM、GAMBLING_FINANCE、HEALTH、FETAL_SEX、MODERN_ANNOTATION、DISASTER、OTHER。

统一响应包装沿用现有格式：`{ "code": 0, "message": "ok", "data": ... }`。错误码沿用现有：未登录 401 / 40101，非管理员 403 / 40300，资源不存在 404 / 40401，参数错误 400。

## 2. 管理端接口（仅管理员）

均需管理员登录态 `Authorization: Bearer <管理员 JWT>`。未登录返回 401，普通用户返回 403 / 40300。

### 2.1 查询某用户的开放情况

`GET /api/v1/admin/users/{id}/content-grants`

`data`：

```json
{
  "userId": 12,
  "username": "alice",
  "categories": ["SHENSHA", "HEALTH"],
  "allCategories": [
    { "key": "SHENSHA", "name": "神煞", "modules": ["BAZI", "LIUYAO"], "hidden": false },
    { "key": "HEALTH", "name": "健康", "modules": ["BAZI"], "hidden": true }
  ]
}
```

- `categories`：该用户已被单独开放的类别键，按类别定义顺序排列；未开放过时为 `[]`。
- `allCategories`：全部类别，按定义顺序。`name` 为类别名称，`modules` 为该类别涉及的板块键（与内容开关列表的 modules[].module 一致），`hidden` 为该类别**全局**是否隐藏。
- 某类别对该用户实际是否可见 = `hidden == false` 且 `key` 在 `categories` 中。后台可据此提示「全局已隐藏，开放后仍不可见」。
- 用户不存在：404 / 40401。

### 2.2 整体覆盖某用户的开放集合

`PUT /api/v1/admin/users/{id}/content-grants`

请求体：

```json
{ "categories": ["SHENSHA", "HEALTH"] }
```

- 整体覆盖：提交后该用户的开放集合**恰好等于** `categories`。传 `[]` 表示收回该用户的全部开放。
- 类别键大小写不敏感，首尾空白忽略；重复项去重。
- `categories` 缺失或为 null：400。含未知类别键：400，不做任何修改。
- 成功返回与 2.1 相同结构的最新结果。
- 每次成功覆盖写入管理员审计日志：action = `UPDATE_CONTENT_GRANTS`，targetType = `USER`，targetId = 用户 id，detail 形如 `categories=[]->[SHENSHA,HEALTH]`（按类别定义顺序）。集合没有变化时不写审计。
- 用户不存在：404 / 40401。
- 修改立即生效，无需用户重新登录。

### 2.3 列出开放了某类别的用户（可选）

`GET /api/v1/admin/content-grants?category=SHENSHA&page=1&size=20`

- `category` 必填；缺失或未知：400。
- `page` 从 1 开始，默认 1；`size` 默认 20，最大 100。
- `data` 为现有分页结构 `{ list, page, size, total }`，`list` 按开放时间倒序：

```json
{
  "list": [
    { "userId": 12, "username": "alice", "category": "SHENSHA", "grantedBy": "admin", "createdAt": "2026-12-31 00:30:00" }
  ],
  "page": 1,
  "size": 20,
  "total": 1
}
```

## 3. 前台：当前访问者的有效隐藏集合

### 3.1 公开配置（推荐前台使用）

`GET /api/v1/site/public-config`

- 字段不变，仍返回 `hiddenContentCategories`（字符串数组，按类别定义顺序）。
- **含义变化**：现在返回的是**当前访问者的有效隐藏集合**。
  - 请求带有效的用户登录态（`Authorization: Bearer <用户 JWT>`）：返回 全局隐藏 ∪ 该用户未开放的类别。
  - 匿名、仅游客令牌、登录态无效或过期：返回**全部类别**。此接口不会因为登录态无效而报 401。
- 因此古籍导读静态页 `seo-content-switches.js` 若继续调用本接口且不带登录态，会按匿名处理（全部隐藏）。若要让已开放的登录用户看到对应摘录，请求时需带上用户 JWT。
- 登录、退出、或管理员修改开放后，前台应重新拉取。

### 3.2 当前用户内容可见性（新增，可选）

`GET /api/v1/user/content-visibility`

不要求登录。`data`：

```json
{
  "loggedIn": true,
  "hiddenContentCategories": ["CHILD_SHA", "DEATH_DATE"],
  "visibleContentCategories": ["SHENSHA", "HEALTH"],
  "grantedCategories": ["SHENSHA", "HEALTH", "DISASTER"]
}
```

- `hiddenContentCategories`：与 3.1 在同一登录态下的结果一致。
- `visibleContentCategories`：全部类别中不在有效隐藏集合里的类别。
- `grantedCategories`：管理员为该用户单独开放的类别（不考虑全局开关）；匿名时为 `[]`。
- 登录态无效时按匿名处理，不返回 401。

前台只需二选一：继续用 `public-config.hiddenContentCategories`，或改用 `/api/v1/user/content-visibility`。两者语义一致。

## 4. 内容输出

以下输出都按当前访问者的有效隐藏集合过滤：八字、三命通会、穷通宝鉴、六爻、梅花、测字、小六壬、合盘、深度报告（预览与 PDF）、紫微解读，以及元数据接口（/api/v1/meta/**、梅花测字选项、小六壬选项）。

- 历史记录：`GET /api/v1/readings/{id}`、`GET /api/v1/readings`（列表摘要）、`GET /api/v1/history`、`GET /api/v1/history/{id}` 在读取时按**当前**访问者的有效隐藏集合再过滤一次。已保存的数据本身不改写。
- 分享页 `GET /api/v1/share/{shareToken}` 是公开链接，不绑定查看者身份，一律按**匿名**处理，全部类别隐藏。
- 小六壬 / 测字中整个专题因类别隐藏而被拒绝的规则不变（403 / 40306），判断依据改为当前访问者的有效隐藏集合。

## 5. 部署

新增 Flyway 迁移 `V54__user_content_grants.sql`，创建表 `user_content_grants`（user_id、category、granted_by、created_at，唯一键 user_id + category）。应用启动时由 Flyway 自动执行。迁移不写入任何开放记录，因此上线后所有用户默认不开放，未登录访客看到的这些类别全部隐藏。

## 6. 古籍导读摘录（SEC-05）

### 6.1 查询当前用户可见的带类别摘录

`GET /api/v1/site/seo-excerpts?page=%2Fbooks%2Fyuanhaiziping%2F`

可选请求头 `Authorization: Bearer <用户 JWT>`。使用第 1 节的有效隐藏集合过滤。

- 一条摘录的**所有**类别都可见时才返回；任一类别在有效隐藏集合中，整条不返回，也不返回被隐藏条目的数量。
- 匿名、仅游客令牌（`X-Guest-Token`）、登录态无效、过期、已撤销，以及账号被禁用或注销：HTTP 200，`loggedIn: false`，`excerpts: []`，不返回 401。
- 只返回带类别的摘录。不带类别（`categories: []`）的公开摘录已保留在静态页中，本接口不返回。
- 页面没有摘录，或数据文件 `backend/src/main/resources/seo/excerpts.json` 不存在、无法读取：HTTP 200，空列表。
- 响应头：`Cache-Control: private, no-store`，`Vary: Authorization`。授权或全局开关修改后，下一次请求立即生效。
- 维护模式下与其他内容接口一样返回 503；沿用全站 API 限流。

`data`：

```json
{
  "page": "/books/yuanhaiziping/",
  "loggedIn": true,
  "excerpts": [
    {
      "id": "yuanhaiziping-0",
      "title": "日德",
      "text": "日德有五：甲寅、戊辰、丙辰、庚辰、壬戌日是也。",
      "categories": ["SHENSHA"],
      "source": "《渊海子平》"
    }
  ]
}
```

- `page`：规范化后的页面路径。
- `loggedIn`：是否识别为有效的登录用户。
- `excerpts`：当前用户可见的带类别摘录，按数据文件顺序。`id` 与静态页占位 `data-excerpt-id` 一致；`source` 为出处，默认取所在页的书名；两个都没有时为空字符串。

**page 参数**

- 必填，只能出现一次，最长 200 个字符；须以 `/books/` 开头，后接 1–4 段路径。每段以字母或数字开头，只含字母、数字、`_`、`-`。
- 规范化：去掉首尾空白，转为小写，补上结尾 `/`，去掉结尾的 `index.html`。例如 `/books/yuanhaiziping`、`/books/yuanhaiziping/index.html`、`/books/YuanHaiZiPing/` 都规范化为 `/books/yuanhaiziping/`。
- 缺失、重复、超长，或包含 `..`、反斜杠、`%`、连续斜杠、完整 URL、查询串、锚点、控制字符等：HTTP 400 / 40001，匿名请求同样校验。
- 前端使用 `encodeURIComponent(location.pathname)` 传入，不要带域名前缀、查询串或锚点。
- `page` 只用于匹配内存中的数据，不会据此读取文件。

### 6.2 数据文件格式

位置：`backend/src/main/resources/seo/excerpts.json`，UTF-8。由前端 `frontend/seo/build.mjs`（`npm run build` 或 `npm run seo:build`）自动生成，格式与 `docs/seo-excerpts-api-proposal.md` 一致。文件打包进后端，成功加载后缓存；更新后需重新打包并部署后端。

```json
{
  "version": 1,
  "generatedBy": "frontend/seo/build.mjs",
  "categories": ["SHENSHA"],
  "pages": [
    {
      "page": "/books/yuanhaiziping/",
      "book": "渊海子平",
      "excerpts": [
        {
          "id": "yuanhaiziping-0",
          "title": "日德",
          "text": "日德有五：甲寅、戊辰、丙辰、庚辰、壬戌日是也。",
          "categories": ["SHENSHA"]
        }
      ]
    }
  ]
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| version | 是 | 格式版本，当前只支持 1；其他版本不下发任何摘录 |
| generatedBy、顶层 categories | 否 | 生成来源及类别汇总，仅供参考；后端不据此判断权限 |
| pages | 是 | 导读页数组，顺序即生成顺序 |
| pages[].page | 是 | 页面路径，如 `/books/yuanhaiziping/` |
| pages[].book | 否 | 书名，用于生成响应中的 `source` |
| pages[].excerpts | 是 | 该页全部摘录，可包含不带类别的公开条目 |
| pages[].excerpts[].id | 是 | 全文件唯一，1–100 字符，以字母或数字开头，只含字母、数字、`_`、`.`、`:`、`-`。现由「页面路径最后一段-序号」生成，从 0 开始且计入不带类别的条目 |
| pages[].excerpts[].title、text | 是 | 摘录标题和正文（纯文本） |
| pages[].excerpts[].categories | 是 | 第 1 节的内容类别键数组；空数组表示公开条目，本接口跳过 |
| pages[].excerpts[].source | 否 | 单条出处；省略时使用所在页的书名 |

- 条目缺少类别、含未知类别、id 重复或字段无效时，后端跳过该条并记录警告。
- 若条目 `id` 恰好与后端内容控制登记表中的条目相同，后端会把登记的类别一并加入过滤条件。现有导出 id 不与之重复。
- 自动测试使用 `backend/src/test/resources/seo-fixtures/excerpts.json`，通过配置项 `app.seo.excerpts-location` 指定；默认值为 `classpath:seo/excerpts.json`。生产环境无需配置。

### 6.3 前端要求与发布顺序

1. SSG 构建（`frontend/seo/pages.mjs`、`frontend/seo/ziwei.mjs`、`frontend/seo/build.mjs`）不把带类别的「旧说摘录」写入静态 HTML，包括标题、正文、结构化数据（JSON-LD）、初始状态、注释及随站点公开的文件。只保留空占位 `<dt data-excerpt-slot="" data-excerpt-id="...">` 和对应的 `<dd>`；无类别的公开摘录可保留。
2. 含受控原文的 `excerpts.json` 或源 JSON 不能复制到前端公开目录。
3. `frontend/public/seo-content-switches.js` 在用户已登录时携带 `Authorization: Bearer <用户 JWT>`，以 `cache: 'no-store'` 请求本接口，按 `id` 使用 `textContent` 填充占位（不要用 `innerHTML`）。
4. 未登录、退出登录、切换账号、请求失败或返回空列表时，清空动态插入的受控条目。页面从缓存恢复、重新获得焦点或登录状态变化时重新请求。分享页保持匿名处理。
5. `frontend/seo/check.mjs` 检查生成的静态页中不含受控摘录的标题和正文。
6. 发布时先构建前端以生成最新的 `excerpts.json`，再打包后端，两者一起发布。旧的已生成静态页和 CDN 缓存可能仍含原文，需重新构建静态页并刷新缓存。
