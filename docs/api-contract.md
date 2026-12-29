# Foresight API 契约与数据库草案（v1.0 定稿）

> 前后端共用。后端：Spring Boot 3（JDK 17）+ MySQL 8，代码在 `G:\Foresight\backend`。前端：Vue 3 + TypeScript（Vite + Vue Router + Pinia），代码在 `G:\Foresight\frontend`。
> 配套：`rule-engine-and-prd.md`（产品与口径）、`rule-schema.md`（规则结构）。
> 修改契约须先更新本文并通知对方。

---

## 1. 通用约定

| 项 | 约定 |
|---|---|
| 基础路径 | `/api/v1` |
| 数据格式 | 请求与响应均为 `application/json; charset=utf-8` |
| 字段命名 | JSON 字段一律 camelCase；枚举值一律大写下划线 |
| 时间格式 | 日期 `YYYY-MM-DD`，时间 `HH:mm`，日期时间 `YYYY-MM-DDTHH:mm:ss+08:00`（北京时间） |
| 时区 | 所有出生时间按北京时间（UTC+8）理解 |
| 分页 | 请求参数 `page`（从 1 开始，默认 1）、`size`（默认 20，最大 100）；响应 `{ list, page, size, total }` |
| 空值 | 无值字段返回 `null`，不省略字段；数组无数据返回 `[]` |

### 1.1 统一返回包装

所有接口（包括错误）都返回：

```json
{ "code": 0, "message": "ok", "data": { } }
```

- 成功：`code = 0`，`message = "ok"`。
- 失败：`code` 为非 0 业务错误码，`message` 为可直接展示给用户的中文说明，`data` 为 `null`；参数校验失败时 `data` 可为 `{ "errors": [ { "field": "birth.date", "reason": "日期格式错误" } ] }`。

### 1.2 HTTP 状态码与业务错误码

| HTTP | code | 含义 |
|---|---|---|
| 200 | 0 | 成功 |
| 400 | 40001 | 参数校验失败 |
| 400 | 40002 | 历法日期不存在（如农历日期无效、闰月不存在） |
| 400 | 40003 | 八字非法（干支组合不存在，如“甲丑”） |
| 400 | 40004 | 开启真太阳时但未提供出生地 |
| 400 | 40005 | 直接输入八字时缺少性别 |
| 400 | 40006 | 邀请码无效 |
| 401 | 40101 | 未登录或 JWT 无效/过期 |
| 401 | 40102 | 用户名或密码错误 |
| 401 | 40103 | 游客令牌无效或过期 |
| 403 | 40301 | 无权访问该资源（属于他人） |
| 403 | 40304 | 登录用户测算次数不足 |
| 403 | 40305 | 游客当日测算次数已用完 |
| 404 | 40401 | 资源不存在 |
| 409 | 40901 | 用户名已存在 |
| 422 | 42201 | 该专项暂不支持（如传入十二宫、迁移等范围外主题） |
| 429 | 42901 | 请求过于频繁 |
| 500 | 50001 | 服务器内部错误 |
| 500 | 50002 | 规则库加载或校验失败 |

### 1.3 鉴权

**登录用户：JWT**
- 请求头：`Authorization: Bearer <accessToken>`
- 登录、注册成功返回 `accessToken`，有效期 7 天（配置项）。过期返回 401 / 40101，前端清除本地 token 并跳转登录。
- 密码使用 BCrypt 存储。

**游客：`X-Guest-Token`**
- 前端首次以游客身份访问前调用 `POST /api/v1/guest/session` 获取 `guestToken`，保存在 localStorage。
- 之后游客请求带请求头 `X-Guest-Token: <guestToken>`。有效期 30 天，每次使用顺延。
- 同一请求同时带 JWT 和 `X-Guest-Token` 时，**以 JWT 为准**，忽略游客令牌。
- 排盘、专项推算接口允许匿名调用（既无 JWT 也无游客令牌）：正常返回结果，但 `saved = false`、`recordId = null`，不保存记录。

**资源归属**
- 档案、记录属于用户或游客。访问他人资源返回 403 / 40301；资源不存在返回 404 / 40401。

---

## 2. 公共数据结构

### 2.1 出生信息 `BirthInput`

```json
{
  "calendarType": "SOLAR",
  "gender": "MALE",
  "solarDate": "1998-12-23",
  "lunarYear": null,
  "lunarMonth": null,
  "lunarDay": null,
  "lunarLeapMonth": false,
  "birthTime": "20:30",
  "hourUnknown": false,
  "pillars": null,
  "birthYear": null
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| calendarType | enum | `SOLAR` 公历 / `LUNAR` 农历 / `PILLARS` 直接输入八字 |
| gender | enum | `MALE` / `FEMALE`，必填 |
| solarDate | string | `SOLAR` 时必填 |
| lunarYear / lunarMonth / lunarDay | int | `LUNAR` 时必填，lunarMonth 1–12 |
| lunarLeapMonth | bool | `LUNAR` 时该月是否闰月，默认 false |
| birthTime | string | `HH:mm`，北京时间；`hourUnknown = true` 时可为 null |
| hourUnknown | bool | 时辰不详，默认 false；为 true 时只排三柱 |
| pillars | object | `PILLARS` 时必填：`{ "year": "戊寅", "month": "甲子", "day": "甲辰", "hour": "甲戌" }`；时辰不详时 `hour` 为 null |
| birthYear | int | `PILLARS` 时可选，用于把大运、流年对应到公历年份 |

### 2.2 排盘选项 `ChartOptions`

```json
{
  "trueSolarTime": false,
  "birthplace": null,
  "childrenSchool": "ZHENQUAN_GUANSHA"
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| trueSolarTime | bool | 默认 false（按北京时间） |
| birthplace | object/null | `trueSolarTime = true` 时必填：`{ "code": "520100", "name": "贵州省贵阳市", "longitude": 106.71 }`。`code` 取自出生地列表接口；若前端直接传 `longitude` 也可，后端优先使用 `longitude` |
| childrenSchool | enum | `ZHENQUAN_GUANSHA`（《子平真诠》官煞派，默认）/ `DITIAN_SHISHANG`（《滴天髓》食伤派） |

`ChartOptions` 整体可省略，省略时使用默认值；登录用户省略时使用其偏好设置。

### 2.3 命盘 `Chart`

```json
{
  "pillars": {
    "year":  { "gan": "戊", "zhi": "寅", "ganZhi": "戊寅", "ganTenGod": "偏财", "hiddenStems": [ { "gan": "甲", "tenGod": "比肩", "weight": "MAIN" }, { "gan": "丙", "tenGod": "食神", "weight": "MIDDLE" }, { "gan": "戊", "tenGod": "偏财", "weight": "RESIDUAL" } ], "naYin": "城头土", "palace": "祖基" },
    "month": { "gan": "甲", "zhi": "子", "ganZhi": "甲子", "ganTenGod": "比肩", "hiddenStems": [], "naYin": "海中金", "palace": "父母" },
    "day":   { "gan": "甲", "zhi": "辰", "ganZhi": "甲辰", "ganTenGod": "日主", "hiddenStems": [], "naYin": "覆灯火", "palace": "夫妻" },
    "hour":  { "gan": "甲", "zhi": "戌", "ganZhi": "甲戌", "ganTenGod": "比肩", "hiddenStems": [], "naYin": "山头火", "palace": "子女" }
  },
  "dayMaster": "甲",
  "gender": "MALE",
  "zodiac": "虎",
  "threePillarsOnly": false,
  "calendar": {
    "solarDateTime": "1998-12-23T20:30:00+08:00",
    "lunarText": "一九九八年冬月初五 戌时",
    "beijingTime": "1998-12-23T20:30:00+08:00",
    "trueSolarTimeApplied": false,
    "trueSolarDateTime": null,
    "birthplace": null,
    "lateZiDayPolicy": "NO_CHANGE"
  },
  "monthCommand": { "monthZhi": "子", "solarTerm": "大雪", "daysAfterTerm": 12, "rulingStem": "癸" },
  "luck": {
    "direction": "FORWARD",
    "startAgeText": "4年5月5天13时",
    "startDateTime": "2003-05-29T09:30:00+08:00",
    "decades": [
      { "index": 1, "ganZhi": "乙丑", "startYear": 2003, "endYear": 2012, "startAge": 5, "ganTenGod": "劫财" }
    ]
  },
  "features": {
    "dayMasterStrength": "STRONG",
    "strengthScore": 62,
    "pattern": "建禄月劫",
    "usefulGod": null,
    "favorable": [],
    "unfavorable": [],
    "relations": [ { "type": "CHONG", "positions": ["month", "hour"], "members": ["子", "午"], "resolved": false } ]
  }
}
```

说明：
- `weight`：`MAIN` 本气 / `MIDDLE` 中气 / `RESIDUAL` 余气。
- `palace` 为八字宫分：年“祖基”、月“父母”、日“夫妻”、时“子女”（F2 第 1511 行），不是紫微十二宫。
- `hourUnknown = true` 时 `pillars.hour = null`，`threePillarsOnly = true`。
- `luck.direction`：`FORWARD` 顺排 / `BACKWARD` 逆排。直接输入八字且未提供 `birthYear` 时，`startYear`、`endYear`、`startDateTime` 为 null，只返回干支与 `startAge`。
- `features` 中的 `pattern`、`usefulGod` 等由特征层计算，Phase 1 可返回 null。
- `relations.type`：`HE` 天干五合 / `LIUHE` 六合 / `SANHE` 三合 / `SANHUI` 三会 / `CHONG` 冲 / `XING` 刑 / `HAI` 害；`resolved` 表示是否被会合或冲解。

### 2.4 来源引用 `Citation`

```json
{
  "book": "子平真诠（某知名大师评注）",
  "chapter": "九、论用神成败救应",
  "lineStart": 958,
  "lineEnd": 958,
  "quote": "官逢财印，又无刑冲破害，官格成也",
  "note": null
}
```

- `book`：`原注滴天髓` 或 `子平真诠（某知名大师评注）`（源书《子平真诠评注》的对外写法，其余模块见 2.7）。
- `lineStart`/`lineEnd`：对应原始 Markdown 文件的行号。
- `quote`：原文摘录，保留原字，不改错字；其中涉及的现代书名、人名按 2.7 替换。现代著作的 `quote` 为 null，见 2.8。
- `note`：补充说明，例如“《子平真诠》（某知名大师评注）转述《滴天髓》（某知名大师评注）”；无则为 null。
- `source`：三命通会、梅花易数、小六壬等模块的引文另带此字段，取值见 2.7；子平与穷通宝鉴的引文不输出。

### 2.5 报告结论 `Conclusion`

```json
{
  "ruleId": "ZPZQ-09-ZG-CHENG-001",
  "title": "官格成",
  "text": "月令正官，得财生或印护，又无刑冲破害，官格成。",
  "polarity": "POSITIVE",
  "level": null,
  "tags": ["格局", "官格"],
  "school": "ANY",
  "citations": [ { "book": "子平真诠（某知名大师评注）", "chapter": "九、论用神成败救应", "lineStart": 958, "lineEnd": 958, "quote": "官逢财印，又无刑冲破害，官格成也", "note": null } ]
}
```

- `polarity`：`POSITIVE` / `NEUTRAL` / `NEGATIVE` / `CAUTION`。
- `level`：仅流年等需要等级的结论使用，`GOOD` / `FAIR` / `MIXED` / `CAUTION`；其他为 null。
- `school`：`ANY` / `ZHENQUAN_GUANSHA` / `DITIAN_SHISHANG`。
- `citations` 至少一条。

### 2.6 报告 `Report`

```json
{
  "topic": "MARRIAGE",
  "topicName": "婚姻",
  "targetYear": null,
  "childrenSchool": "ZHENQUAN_GUANSHA",
  "ruleSetVersion": "0.1.0",
  "summary": { "level": null, "text": "……" },
  "sections": [
    { "key": "palace", "title": "夫妻宫（日支）", "conclusions": [] },
    { "key": "star", "title": "妻星", "conclusions": [] }
  ],
  "notices": []
}
```

- `topic`：`OVERALL` / `YEAR` / `MARRIAGE` / `CHILDREN` / `CAREER` / `WEALTH` / `PARENTS` / `SIBLINGS` / `HEALTH` / `PERSONALITY`。其他值返回 422 / 42201。
- `notices`：提示文字数组，例如“时辰不详，时柱相关结论未计算”“女命子女以食伤为子星”“本专项暂无匹配的文档规则”。
- 流年报告额外返回：

```json
"yearInfo": {
  "year": 2026,
  "ganZhi": "丙午",
  "decade": { "ganZhi": "丁卯", "startYear": 2023, "endYear": 2032 },
  "trend": [ { "year": 2024, "ganZhi": "甲辰", "level": "MIXED" }, { "year": 2025, "ganZhi": "乙巳", "level": "FAIR" } ]
}
```

### 2.7 出处匿名化输出口径

接口输出对现代资料的书名、作者和内部文件名做统一替换。替换只发生在输出层，内部规则、回源校验和入库记录保持原样；历史记录与分享页同样按本节输出。名单与替换规则集中在 `backend/src/main/resources/rules/anonymize.json`。

| 模块 | 来源 | `book` 输出 | `source` 输出 |
|---|---|---|---|
| 八字 | 《子平真诠评注》 | `子平真诠（某知名大师评注）` | 不输出 |
| 八字 | 原注滴天髓、滴天髓阐微、渊海子平 | 保留原名，如 `原注滴天髓` | 不输出 |
| 穷通宝鉴 | 《穷通宝鉴评注》 | `穷通宝鉴（某知名大师评注）` | 不输出 |
| 三命通会 | 《三命通会》（原内部文件 `sanming_wan_utf8.txt`、`sanming_pdf_clean.txt`） | `《三命通会》` | `《三命通会》（万民英）` |
| 梅花易数 | 邵雍原典（原 `梅花易数-宋-邵雍.txt`） | `《梅花易数》` | `《梅花易数》（邵雍）` |
| 梅花易数 | 卦辞（原 `卦辞.txt`；目前仅用于内部校验，接口暂不输出，此处为预留映射） | `《周易·卦辞》` | `《周易》` |
| 梅花易数 | 现代参考资料 | `《不知名著作》` | `不知名著作` |
| 小六壬 | 《小六壬马前课》（`GET /xiaoliuren/meta` 的 `book` 及各引文） | `不知名著作` | 引文为 `《不知名著作·章节》` |
| 六爻 | 现代文献 | `不知名著作` | `《不知名著作》` |
| 六爻 | 古籍 | 保留原名，如 `增删卜易` | 保留原名，如 `《增删卜易》` |

- 评注本在 `book` 中不带外层书名号，由前端展示时加书名号；在 `text`、`plainText`、`quote`、`note` 等文字中写作 `《子平真诠》（某知名大师评注）`、`《滴天髓》（某知名大师评注）`、`《穷通宝鉴》（某知名大师评注）`。
- 徐乐吾等现代人名输出为 `某知名大师`；同一段文字出现多位时，按首次出现顺序记为 `某知名大师（甲）`、`某知名大师（乙）`……。沈孝瞻、刘基、任铁樵、徐大升、万民英、邵雍等古人保留原名。
- 「汇刊本」等现代出版物名称改为「他本」并去掉页码。梅花附注中的「第N节课」、课程页码等讲课痕迹删除，正文中的「讲义」改为中性表述。
- 各模块输出均不出现内部 `.txt` 文件名。六爻保留的古籍合集如需输出 `sourceFile`，写作 `六爻古籍合集`。
- 用户输入的回显（如 `question`、姓名）不改写。匿名化不改变字段结构。调用方不要再按旧书名或内部文件名做判断。

### 2.8 现代著作不输出原文

- 范围：`anonymize.json` 的 `titles` 所列现代著作，即对外显示为「不知名著作」的梅花现代参考资料、小六壬全部内容和六爻现代文献。古籍以及已进入公有领域的评注本（`annotatedTitles`，如子平真诠、穷通宝鉴的评注）不受影响，`quote` 照常输出。
- 引文：所有接口（含 divine、reference、历史记录、分享页）中，现代来源条目的 `quote`、`sourceQuote` 一律为 null。`book`、`source`、`chapter`、行号及六爻 `page` / `pageType` 保留。六爻现代条目 `ocr` 为 `false`，不输出 `ocrNotice`。
- 正文：与现代原文重合较多的 `text`、`plainText`、`title`、`condition` 及速查数据，在输出层换成自行改写的文案，与现代原文不存在连续 12 个汉字的重合（比对时忽略标点、空白和数字）。改写表为 `backend/src/main/resources/rules/modern-rewrite.json`。
- 小六壬的 `text`（含 `summary.text`）原先就是原文，现全部输出改写后的要义，可能与 `plainText` 相同。六爻正文若与原文相同且无改写稿，输出 `plainText`。
- 规则编号、条件、评分与判断逻辑不变；内部引文仅保留在资源文件中用于启动回源校验。各 version 接口的引文计数仍按内部校验数统计。
- 前端对现代来源显示「出处：不知名著作（原文不予展示）」，不渲染空的引文块。

---

## 3. 接口列表

| 模块 | 方法与路径 | 鉴权 | 说明 |
|---|---|---|---|
| 游客 | `POST /guest/session` | 无 | 创建游客令牌 |
| 游客 | `POST /guest/claim` | JWT + X-Guest-Token | 登录后归档游客数据 |
| 认证 | `POST /auth/register` | 无（可带 X-Guest-Token） | 注册并登录 |
| 认证 | `POST /auth/login` | 无（可带 X-Guest-Token） | 登录 |
| 认证 | `POST /auth/logout` | JWT | 退出（前端清除 token 即可，后端可直接返回成功） |
| 用户 | `GET /users/me` | JWT | 个人信息 |
| 用户 | `PUT /users/me` | JWT | 修改昵称、偏好 |
| 用户 | `PUT /users/me/password` | JWT | 修改密码 |
| 基础数据 | `GET /meta/birthplaces` | 无 | 出生地列表（省市与经度） |
| 基础数据 | `GET /meta/topics` | 无 | 专项列表 |
| 基础数据 | `GET /meta/rules/version` | 无 | 当前规则库版本 |
| 排盘 | `POST /charts/calculate` | 可选 | 排盘，不保存记录 |
| 档案 | `GET /profiles` | JWT 或游客 | 档案列表 |
| 档案 | `POST /profiles` | JWT 或游客 | 新建档案 |
| 档案 | `GET /profiles/{id}` | JWT 或游客 | 档案详情（含命盘） |
| 档案 | `PUT /profiles/{id}` | JWT 或游客 | 修改档案 |
| 档案 | `DELETE /profiles/{id}` | JWT 或游客 | 删除档案 |
| 档案 | `PUT /profiles/{id}/default` | JWT | 设为本人默认命盘 |
| 推算 | `POST /readings` | 可选 | 专项推算并保存记录 |
| 推算 | `POST /readings/batch` | 可选 | 一次推算多个专项（如总览 + 各专项），每个专项各存一条记录 |
| 记录 | `GET /readings` | JWT 或游客 | 历史记录 |
| 记录 | `GET /readings/{id}` | JWT 或游客 | 记录详情 |
| 记录 | `DELETE /readings/{id}` | JWT 或游客 | 删除记录 |
| 收藏 | `PUT /readings/{id}/favorite` | JWT | 收藏 / 取消收藏 |
| 分享 | `POST /readings/{id}/share` | JWT | 生成分享链接 |
| 分享 | `DELETE /readings/{id}/share` | JWT | 取消分享 |
| 分享 | `GET /share/{shareToken}` | 无 | 查看分享报告 |

### 3.1 游客

**`POST /guest/session`**
响应：
```json
{ "code": 0, "message": "ok", "data": { "guestToken": "g_8f2c...", "expiresAt": "2027-01-27T01:30:00+08:00" } }
```

**`POST /guest/claim`**（请求头同时带 JWT 与 X-Guest-Token）
- 把该游客令牌下的档案、测算记录转移到当前用户名下，然后使游客令牌失效。
- 幂等：同一游客令牌重复归档，返回相同结果，不产生重复数据。
- 注册、登录接口如果请求中带有有效的 `X-Guest-Token`，后端自动执行同样的归档，并在响应中返回 `claimed`。
响应：
```json
{ "code": 0, "message": "ok", "data": { "claimedProfiles": 2, "claimedRecords": 5 } }
```

### 3.2 认证与用户

**`POST /auth/register`**
```json
{ "username": "yusheng", "password": "******", "nickname": "雨生" }
```
- `username`：4–32 位字母、数字、下划线；`password`：6–64 位；`nickname` 可选，默认同用户名。
- 用户名已存在：409 / 40901。
- 可选 `inviteCode`，响应含 `inviteApplied`，详见第 6 节。

响应：
```json
{ "code": 0, "message": "ok", "data": { "accessToken": "eyJ...", "expiresAt": "2027-01-04T01:30:00+08:00", "user": { "id": 1, "username": "yusheng", "nickname": "雨生" }, "claimed": { "claimedProfiles": 0, "claimedRecords": 1 } } }
```
未带游客令牌时 `claimed` 为 null。

**`POST /auth/login`**：`{ "username": "...", "password": "..." }`，响应同注册。错误：401 / 40102。

**`GET /users/me`**
```json
{
  "code": 0, "message": "ok",
  "data": {
    "id": 1,
    "username": "yusheng",
    "nickname": "雨生",
    "createdAt": "2026-12-28T01:30:00+08:00",
    "preferences": { "trueSolarTime": false, "birthplace": null, "childrenSchool": "ZHENQUAN_GUANSHA" },
    "defaultProfile": {
      "id": 10,
      "name": "本人",
      "gender": "MALE",
      "pillarsText": "戊寅 甲子 甲辰 甲戌",
      "birthText": "农历一九九八年冬月初五 戌时"
    }
  }
}
```
没有默认档案时 `defaultProfile` 为 null。

**`PUT /users/me`**：`{ "nickname": "...", "preferences": { "trueSolarTime": false, "birthplace": null, "childrenSchool": "DITIAN_SHISHANG" } }`，字段可选，只更新传入的字段。响应同 `GET /users/me`。

**`PUT /users/me/password`**：`{ "oldPassword": "...", "newPassword": "..." }`。

### 3.3 基础数据

**`GET /meta/birthplaces`**：返回省市列表
```json
{ "code": 0, "message": "ok", "data": [ { "code": "520000", "name": "贵州省", "children": [ { "code": "520100", "name": "贵阳市", "longitude": 106.71 } ] } ] }
```

**`GET /meta/topics`**
```json
{ "code": 0, "message": "ok", "data": [ { "topic": "OVERALL", "name": "命盘总览", "requiresYear": false, "supportsSchool": false }, { "topic": "YEAR", "name": "流年运势", "requiresYear": true, "supportsSchool": false }, { "topic": "CHILDREN", "name": "子女", "requiresYear": false, "supportsSchool": true } ] }
```

**`GET /meta/rules/version`**：`{ "version": "0.1.0", "ruleCount": 24, "loadedAt": "..." }`

### 3.4 排盘

**`POST /charts/calculate`**
请求：
```json
{
  "birth": { "calendarType": "LUNAR", "gender": "MALE", "lunarYear": 1998, "lunarMonth": 11, "lunarDay": 5, "lunarLeapMonth": false, "birthTime": "20:30", "hourUnknown": false },
  "options": { "trueSolarTime": false, "birthplace": null, "childrenSchool": "ZHENQUAN_GUANSHA" }
}
```
响应：`data` 为 `Chart`（2.3）。此接口不保存记录。

### 3.5 命盘档案

档案对象 `Profile`：
```json
{
  "id": 10,
  "name": "本人",
  "relation": "SELF",
  "gender": "MALE",
  "birth": { "calendarType": "LUNAR", "gender": "MALE", "lunarYear": 1998, "lunarMonth": 11, "lunarDay": 5, "lunarLeapMonth": false, "birthTime": "20:30", "hourUnknown": false, "pillars": null, "birthYear": null },
  "options": { "trueSolarTime": false, "birthplace": null, "childrenSchool": "ZHENQUAN_GUANSHA" },
  "pillarsText": "戊寅 甲子 甲辰 甲戌",
  "birthText": "农历一九九八年冬月初五 戌时",
  "isDefault": true,
  "remark": null,
  "createdAt": "2026-12-28T01:30:00+08:00",
  "updatedAt": "2026-12-28T01:30:00+08:00"
}
```
- `relation`：`SELF` / `FAMILY` / `FRIEND` / `OTHER`。

| 接口 | 请求 | 响应 data |
|---|---|---|
| `GET /profiles?keyword=&page=&size=` | — | 分页 `Profile` 列表 |
| `POST /profiles` | `{ name, relation, birth, options, remark }` | `Profile` |
| `GET /profiles/{id}` | — | `{ ...Profile, "chart": Chart }` |
| `PUT /profiles/{id}` | 同新建 | `Profile`（修改出生信息后重新排盘） |
| `DELETE /profiles/{id}` | — | `null` |
| `PUT /profiles/{id}/default` | — | `Profile`；同一用户只有一个默认档案，且 `relation` 自动设为 `SELF` |

游客也可以建立档案（归属于游客令牌），登录后随归档转移。

### 3.6 专项推算

**`POST /readings`**
请求：
```json
{
  "profileId": null,
  "birth": { "calendarType": "SOLAR", "gender": "MALE", "solarDate": "1998-12-23", "birthTime": "20:30", "hourUnknown": false },
  "options": { "trueSolarTime": false, "birthplace": null, "childrenSchool": "ZHENQUAN_GUANSHA" },
  "topic": "YEAR",
  "targetYear": 2026,
  "save": true
}
```
- `profileId` 与 `birth` 二选一；同时传时以 `birth` 为准。使用 `profileId` 且未传 `options` 时，使用档案保存的选项。
- `topic = YEAR` 时 `targetYear` 必填（公历年份，1900–2100）；其他专项忽略该字段。
- `save` 默认 true；匿名调用时无论何值都不保存。

响应：
```json
{
  "code": 0, "message": "ok",
  "data": {
    "recordId": 101,
    "saved": true,
    "chart": { },
    "report": { },
    "createdAt": "2026-12-28T01:30:00+08:00"
  }
}
```
`chart` 为 `Chart`，`report` 为 `Report`。

**`POST /readings/batch`**
请求同上，但用 `"topics": ["OVERALL", "MARRIAGE", "CHILDREN"]` 代替 `topic`；包含 `YEAR` 时需 `targetYear`。
响应：`{ "chart": Chart, "results": [ { "recordId": 101, "saved": true, "report": Report } ] }`，顺序与 `topics` 一致。

### 3.7 历史记录、收藏、分享

**`GET /readings?topic=&profileId=&favorite=&from=&to=&page=&size=`**
列表项：
```json
{ "id": 101, "topic": "YEAR", "topicName": "流年运势", "targetYear": 2026, "childrenSchool": "ZHENQUAN_GUANSHA", "profileId": 10, "profileName": "本人", "pillarsText": "戊寅 甲子 甲辰 甲戌", "summaryText": "……", "favorite": false, "createdAt": "2026-12-28T01:30:00+08:00" }
```

**`GET /readings/{id}`**：返回与 `POST /readings` 相同的 `data`，另加 `favorite`、`shareToken`。历史报告按保存时的内容返回，不因规则库更新而改变。

**`PUT /readings/{id}/favorite`**：`{ "favorite": true }`。

**`POST /readings/{id}/share`**：`{ "showBirthDate": false }`（默认 false）。响应：`{ "shareToken": "s_...", "shareUrl": "/share/s_..." }`。

**`GET /share/{shareToken}`**：返回 `{ "chart": Chart, "report": Report, "birthVisible": false }`；`birthVisible = false` 时 `chart.calendar` 中的日期时间字段为 null，只保留四柱。

### 3.8 六爻（规则库 liuyao-1.1.0）

| 方法与路径 | 鉴权 | 说明 |
|---|---|---|
| `POST /liuyao/divine` | 可选 | 起卦推演，结果不落库 |
| `GET /meta/liuyao/topics` | 无 | 专题列表 |
| `GET /meta/liuyao/version` | 无 | 规则库版本与统计 |
| `GET /meta/liuyao/reference` | 无 | 速查资料、方法说明与体系分歧 |

本节列出 1.1.0 新增字段与输出口径。

**体系**

| `school` 代码 | `schoolName` |
|---|---|
| `STANDARD`（缺省） | `通行口径` |
| `ZHU_CHENBIN` | `某知名大师体系` |

- 枚举代码保持不变，仅供程序使用；界面展示用 `schoolName` / `schoolLabel`。
- 结论的 `school` / `schoolLabel`：`COMMON` 通行、`STANDARD` 通行口径、`ZHU_CHENBIN` 某知名大师体系、`OTHER` 一家之说。

**`POST /liuyao/divine` 新增请求字段**（均可选；取值非法返回 400 / 40001）

| 字段 | 类型 | 说明 |
|---|---|---|
| `subscene` | string | 细分场景，可选值见 `GET /meta/liuyao/topics` 各项的 `subscenes`。缺省时在本专题的场景中推断：先看取用（改取非世爻时，含「行人」场景的专题取「行人」），再按 `question` 关键词匹配，否则取专题默认场景。填了 `question` 但匹配不上时，只保留专题本身固有的默认场景 |
| `dominantValue` | string | 主事四值：`年` / `月` / `日` / `时` |
| `isMajorMatter` | boolean | 是否重大事项 |
| `horizon` | string | 时间跨度：`一日内` / `数日` / `一日至一月` / `一月至一年` / `一年以上` / `近期` / `远期`。前三项同时匹配「近期」规则，「一月至一年」「一年以上」同时匹配「远期」规则 |

未提供 `dominantValue`、`isMajorMatter`、`horizon` 时，依赖这些条件的第三批规则不触发。

**响应 `context`**：本次实际采用的问事情境。

```json
"context": { "subscenes": ["讨账"], "subsceneSource": "REQUEST", "dominantValue": "月", "isMajorMatter": false, "horizon": "一日至一月" }
```

- `subscenes`：采用的细分场景，可为多个或空数组。
- `subsceneSource`：`REQUEST` 请求指定 / `QUESTION` 由问句推断 / `TOPIC` 按专题确定 / `NONE` 无场景。
- `dominantValue`、`isMajorMatter`、`horizon`：未提供时为 null。

**结论（Conclusion）附加字段**：仅第三批条目输出，基线条目省略；无值的附加字段同样省略。

| 字段 | 类型 | 说明 |
|---|---|---|
| `book` | string | 书名，不带书名号；口径见 2.7 |
| `page` / `pageType` | string | 出处位置，如 `12`、`12-13`（`PDF` 页码）或 `L5-18`（`LINE` 行号） |
| `chapter` | string | 篇章 |
| `ocr` / `ocrNotice` | boolean / string | 是否据扫描本识别及相应提示；现代条目 ocr 为 false、不输出 ocrNotice |
| `lineage` | string | 所属一家，现代人物为 `某知名大师` |
| `relation` | string | 与已有规则的关系：`new` 新增 / `variant` 变体 / `alternative` 另说 |
| `relatedTo` | string[] | 关联规则编号，无关联时为空数组 |
| `relatedTitles` | string[] | 关联规则标题，与 `relatedTo` 一一对应，供界面展示 |
| `note` | string | 说明 |
| `conflicts` | string[] | 所属体系分歧点（对应 reference 中 `conflicts[].point`），无则省略 |
| `boardSide` | string | `MAIN` 主卦 / `CHANGED` 变卦 |

`relation = alternative`、带 `conflicts` 或属不重旺衰一家的条目列入 `sections.alternatives`。

**`GET /meta/liuyao/topics`**：每项新增 `subscenes`（string[]），没有细分场景时为空数组。

**`GET /meta/liuyao/reference`**：新增 `conflicts` 数组，每项 `{ point, note, ruleIds, ruleTitles }`。`ruleIds` 为该分歧涉及的规则编号，`ruleTitles` 为一一对应的标题。`methodNotes` 中的条目同上述结论结构。

**`GET /meta/liuyao/version`**：新增 `moduleStats`（各模块 `{ total, evaluable, reference }`）和 `triggerMapping`（触发词映射统计 `{ rules, mapped, degraded, exactOccurrences, recombinedOccurrences, degradedReasons }`，`degradedReasons` 以规则编号为键）。

**文字口径**（除 2.7 外）

- 现代文字中「占卜」作「占断」、「算命」作「推演」，以「古卜」指代流派时改称「该派」；现代条目的引文为 null（见 2.8）；古籍原文（`quote`、`sourceQuote`）不改这些用词。
- `text`、`plainText`、`note`、`condition` 等显示文字中不出现规则编号。`ruleId`、`relatedTo`、`conflicts[].ruleIds` 等标识字段保留，前端展示时改用 `relatedTitles`、`ruleTitles`。

---

## 4. MySQL 核心表结构草案

数据库：`foresight`，字符集 `utf8mb4`，排序规则 `utf8mb4_0900_ai_ci`。建议使用 Flyway 管理迁移脚本，放在 `backend\src\main\resources\db\migration`。

```sql
CREATE TABLE users (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  username        VARCHAR(32)  NOT NULL UNIQUE,
  password_hash   VARCHAR(100) NOT NULL,
  nickname        VARCHAR(32)  NOT NULL,
  pref_true_solar TINYINT(1)   NOT NULL DEFAULT 0,
  pref_birthplace_code VARCHAR(12) NULL,
  pref_children_school VARCHAR(20) NOT NULL DEFAULT 'ZHENQUAN_GUANSHA',
  default_profile_id BIGINT NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE guest_sessions (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  guest_token  VARCHAR(64) NOT NULL UNIQUE,
  claimed_by_user_id BIGINT NULL,
  claimed_at   DATETIME NULL,
  expires_at   DATETIME NOT NULL,
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_seen_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_guest_claimed (claimed_by_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE bazi_profiles (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id         BIGINT NULL,
  guest_session_id BIGINT NULL,
  name            VARCHAR(32) NOT NULL,
  relation        VARCHAR(10) NOT NULL DEFAULT 'OTHER',
  gender          VARCHAR(6)  NOT NULL,             -- MALE / FEMALE
  calendar_type   VARCHAR(8)  NOT NULL,             -- SOLAR / LUNAR / PILLARS
  solar_date      DATE NULL,
  lunar_year      SMALLINT NULL,
  lunar_month     TINYINT NULL,
  lunar_day       TINYINT NULL,
  lunar_leap_month TINYINT(1) NOT NULL DEFAULT 0,
  birth_time      TIME NULL,
  hour_unknown    TINYINT(1) NOT NULL DEFAULT 0,
  input_pillars   VARCHAR(16) NULL,                 -- 直接输入八字，如 "戊寅 甲子 甲辰 甲戌"
  birth_year      SMALLINT NULL,
  true_solar_time TINYINT(1) NOT NULL DEFAULT 0,
  birthplace_code VARCHAR(12) NULL,
  birthplace_name VARCHAR(64) NULL,
  longitude       DECIMAL(6,2) NULL,
  children_school VARCHAR(20) NOT NULL DEFAULT 'ZHENQUAN_GUANSHA',
  year_pillar     CHAR(2) NOT NULL,
  month_pillar    CHAR(2) NOT NULL,
  day_pillar      CHAR(2) NOT NULL,
  hour_pillar     CHAR(2) NULL,                     -- 时辰不详为 NULL
  solar_datetime  DATETIME NULL,                    -- 换算后的公历北京时间
  chart_json      JSON NOT NULL,                    -- 排盘结果快照（Chart）
  is_default      TINYINT(1) NOT NULL DEFAULT 0,
  remark          VARCHAR(255) NULL,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_profile_user (user_id),
  KEY idx_profile_guest (guest_session_id),
  CONSTRAINT chk_profile_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE fortune_records (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id         BIGINT NULL,
  guest_session_id BIGINT NULL,
  profile_id      BIGINT NULL,                      -- 从档案发起时记录
  topic           VARCHAR(16) NOT NULL,             -- OVERALL / YEAR / MARRIAGE / ...
  target_year     SMALLINT NULL,
  children_school VARCHAR(20) NOT NULL DEFAULT 'ZHENQUAN_GUANSHA',
  gender          VARCHAR(6) NOT NULL,
  input_json      JSON NOT NULL,                    -- BirthInput + ChartOptions 原文
  pillars_text    VARCHAR(16) NOT NULL,
  chart_json      JSON NOT NULL,                    -- Chart 快照
  report_json     JSON NOT NULL,                    -- Report 快照（含 citations）
  summary_text    VARCHAR(500) NULL,
  rule_set_version VARCHAR(20) NOT NULL,
  favorite        TINYINT(1) NOT NULL DEFAULT 0,
  share_token     VARCHAR(64) NULL UNIQUE,
  share_show_birth TINYINT(1) NOT NULL DEFAULT 0,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_record_user_time (user_id, created_at),
  KEY idx_record_guest (guest_session_id),
  KEY idx_record_profile (profile_id),
  CONSTRAINT chk_record_owner CHECK ((user_id IS NULL) <> (guest_session_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE birthplaces (
  code       VARCHAR(12) PRIMARY KEY,
  parent_code VARCHAR(12) NULL,
  name       VARCHAR(64) NOT NULL,
  longitude  DECIMAL(6,2) NULL,
  sort_order INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

说明：
- `user_id` 与 `guest_session_id` 二选一，表示归属。归档时把游客数据的 `guest_session_id` 置空、`user_id` 设为当前用户，并在 `guest_sessions.claimed_by_user_id` 记录归档去向，保证幂等。
- 规则库以 JSON 文件形式放在 `backend\src\main\resources\rules`，不入库；记录中保存 `rule_set_version` 与报告快照。
- 删除档案不删除历史记录，`fortune_records.profile_id` 保留原值但不再关联展示名称。

---

## 5. 前端请求封装约定

- axios 实例 baseURL `/api/v1`（开发环境通过 Vite 代理到后端）。
- 请求拦截器：有 JWT 时加 `Authorization`；否则有游客令牌时加 `X-Guest-Token`。
- 响应拦截器：`code === 0` 返回 `data`；`40101` 清除 JWT 并跳转登录；`40103` 清除游客令牌并重新申请；其他错误用 `message` 提示。
- 游客首次需要保存记录前调用 `POST /guest/session`。
- 登录或注册成功后，如果本地有游客令牌，后端已自动归档；前端清除游客令牌并刷新档案与记录列表。


## 6. 测算次数与邀请

### 6.1 扣次规则

- 计次接口：`POST /readings`、`POST /readings/batch`、`POST /readings/sanming`（未带 `chartId` 时）、`POST /xiaoliuren/divine`、`POST /meihua/divine`、`POST /liuyao/divine`。每次新提交扣 1 次，一次 batch 只扣 1 次。
- 不计次：`/charts/calculate` 排盘预览、meta 与参考接口、查看已保存记录、带 `chartId` 的三命查询（须为本人记录）。
- 先计算结果，成功后才扣次；参数错误或计算失败不扣。八字记录落库与扣次在同一事务内。
- 管理员与普通用户一样计次。
- 游客：设备标识与 IP（IPv6 按 /64）各自计数，但上限分开：每个设备每日 `quota_guest_daily`（默认 3）次，每个出口 IP 每日 `quota_guest_ip_daily`（默认 30）次，任一维度用尽即停止；未带设备标识时只按 IP 上限。同一运营商、办公网出口 IP 下的多个游客共用 IP 上限，而不是每设备的 3 次。按 Asia/Shanghai 自然日 0 点重置。

`POST /xiaoliuren/divine` 现在也校验携带的凭证，无效凭证返回 401。

| 头 | 方向 | 说明 |
|---|---|---|
| `X-Device-Id` | 请求 | 16–128 位可见 ASCII；游客计数与邀请防刷使用 |
| `X-Quota-Remaining` | 响应 | 本次扣次后的剩余次数，未扣次时不返回 |
| `X-Reading-Pass` | 双向 | 八字续看凭证。`POST /readings`、`/readings/batch`、计次的 `/readings/sanming` 及 `GET /readings/{id}` 返回 |

续看凭证为 HMAC 签名，绑定调用者（用户或游客设备）与命盘（四柱、性别、出生时间）。在同一结果内切换专题、大运、流年、子女流派时携带则免扣，余额为 0 也可用。新提交的测算不要携带。凭证无效或命盘不同时按新测算处理。

### 6.2 用户接口

用户身份只取自 JWT，这些接口不接受用户 ID。

- `GET /quota`：`{ kind: "USER"|"GUEST", enabled, remaining, guestDailyLimit, resetAt, initialQuota, inviteReward }`。
- `GET /quota/ledger?page=1&size=20`（需登录）：分页 `{ id, delta, balanceAfter, reason, reasonText, ref, note, createdAt }`。reason 为 `INITIAL_GRANT` / `READING` / `INVITE_REWARD` / `ADMIN_ADJUST`。后台调整的备注与操作人只对管理员可见。
- `GET /quota/invites`（需登录）：`{ inviteCode, inviteUrl, invitePath, rewardPerInvite, invitedCount, rewardsEarned, invitees: [{ name, status, reward, registeredAt }] }`。只统计成功发放的邀请，用户名脱敏，最多返回最近 100 条。
- `GET /invites/check?code=`（公开）：`{ valid }`，不透露邀请人信息。超限返回 429 / 42901。
- `POST /auth/register` 新增可选 `inviteCode`。响应 `inviteApplied`：`null` 未填写，`true` 邀请生效，`false` 已注册但不满足奖励条件。

### 6.3 邀请规则

- 邀请码为 10 位 SecureRandom 字符，大小写不敏感，注册时生成；存量用户在服务启动时补发。
- 邀请链接形如 `https://zhiweizj.site/register?invite=CODE`。
- **无效邀请码（含邀请人已被禁用）拒绝本次注册**（400 / 40006），用户修改或清空后可重新提交。这样可避免笔误导致邀请关系丢失。
- 同手机号、同设备的重复注册沿用既有 409 拒绝。若注册本身成功但不满足奖励条件，账号照常创建，邀请关系记为未发放，不给奖励。原因：`SELF_INVITE`、`SAME_DEVICE`（与邀请人注册或登录使用过的设备相同）、`DUPLICATE_DEVICE`、`DUPLICATE_PHONE`、`BALANCE_LIMIT`。后台解绑设备不会清除设备历史。

### 6.4 后台接口

均需 ADMIN。分页与其他后台接口一致，从 0 开始，返回 `{ items, total, page, size }`。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin/quota-config` | `{ initialQuota, guestDailyQuota, guestIpDailyQuota, inviteReward }` |
| PUT | `/admin/quota-config` | 可只传部分字段，写审计 `UPDATE_QUOTA_CONFIG` |
| GET | `/admin/quotas?keyword=&page=&size=` | 按用户名、昵称、手机号、邀请码搜索；含 `remaining`、`invitedCount`、`invitedBy` |
| GET | `/admin/users/{id}/quota` | `{ user, rewardsEarned, inviter, ledger }`，ledger 为最近 50 条 |
| POST | `/admin/users/{id}/quota/adjust` | `{ delta, reason }`，delta 为 ±100000 内非零整数，reason 必填且不超过 200 字，调整后不得为负。写审计 `ADJUST_QUOTA` |
| GET | `/admin/users/{id}/invites?keyword=` | 该用户邀请的人，含注册时间与发放结果 |
| GET | `/admin/invites?keyword=` | 全站邀请关系搜索 |

### 6.5 配置

| 配置键 | 默认 | 范围 | 生效范围 |
|---|---|---|---|
| `quota_initial`（API `initialQuota`） | 99 | 0–100000 | 新注册用户的初始次数，不回溯已有用户 |
| `quota_guest_daily`（API `guestDailyQuota`） | 3 | 0–1000 | 游客每个设备每日次数，立即生效；0 表示游客不能测算 |
| `quota_guest_ip_daily`（API `guestIpDailyQuota`） | 30 | 0–100000 | 游客每个出口 IP（IPv6 按 /64）每日次数，立即生效；0 表示游客不能测算 |
| `quota_invite_reward`（API `inviteReward`） | 10 | 0–10000 | 每成功邀请 1 人给邀请人的奖励，被邀请人不额外获得 |

| 环境变量 | 配置项 | 默认 | 说明 |
|---|---|---|---|
| `QUOTA_ENABLED` | `app.quota.enabled` | true | 扣次总开关，关闭后所有测算不扣次（主要供测试） |
| `QUOTA_PASS_TTL` | `app.quota.pass-ttl` | 24h | 八字续看凭证有效期 |
| `INVITE_BASE_URL` | `app.quota.invite-base-url` | 生产 `https://zhiweizj.site`，开发为空 | 邀请链接前缀；为空时前端用当前域名拼接 |
| `RATE_LIMIT_INVITE_CHECK_PER_MIN` | `app.security.rate-limit.invite-check-per-minute` | 10 | 每 IP 每分钟邀请码校验次数（含带邀请码的注册） |

表结构见迁移 `V6__quota_and_invites.sql`。

---

## 7. 留存功能（测算历史、收藏、个人笔记、每日签到、干支历与节气）

迁移：`V40__retention.sql`、`V41__retention_hepan.sql`（留存功能使用 V40–V49 区间）。

身份只取自 JWT 或 `X-Guest-Token`，接口不接受用户 ID。除签到与后台配置外，登录用户与游客均可使用，且只能读写自己的数据：访问他人数据返回 403 / 40301，数据不存在返回 404 / 40401，未携带任何身份返回 401 / 40101。游客登录或注册后，其测算历史、收藏与笔记随游客归档转移到该用户。

### 7.1 测算历史

- 自动记录：`POST /readings`、`POST /readings/batch`（每个专项一条）、`POST /readings/sanming`、`POST /meihua/divine`、`POST /liuyao/divine`、`POST /xiaoliuren/divine` 成功后各记一条，保存输入摘要、结果摘要与结果快照；八字与穷通另保存 `recordId` 作为结果引用（原记录删除后 `recordId` 置为 null，历史仍可凭快照打开）。匿名调用不记录。记录失败不影响测算结果与扣次。
- 每人最多保留最近 500 条，超出时淘汰最旧的记录，并删除挂在其上的笔记。
- `module`：`BAZI` 八字 / `SANMING` 三命通会 / `QIONGTONG` 穷通调候 / `MEIHUA` 梅花易数 / `LIUYAO` 六爻 / `XIAOLIUREN` 小六壬 / `HEPAN` 合盘。
- **`HEPAN` 待接通**：枚举、存储字段 `partyASummary` / `partyBSummary`（甲乙两方输入摘要）与前端展示已预留；合盘接口 `POST /readings/hepan` 在 feature/hepan 分支，自动记录需在合并后接入。合盘的 `X-Reading-Pass` 绑定甲乙两张盘，重新打开合盘历史时补发该双盘凭证也待合并后接通；当前打开 HEPAN 历史只返回快照，不返回凭证。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/history?module=&page=&size=` | 分页 `{ list, page, size, total }`，按时间倒序。列表项 `{ id, module, moduleName, topic, title, inputSummary, resultSummary, recordId, hasNote, partyASummary, partyBSummary, createdAt }` |
| GET | `/history/{id}` | 重新打开：返回保存时的快照 `{ ...列表项, recordAvailable, input, result, readingPass, createdAt }`，不重新计算、不扣次数。八字、穷通、三命会按现有机制补发 `X-Reading-Pass`（响应头与 `readingPass` 字段），可继续切换专题而不重复扣次。结果按输出匿名化口径返回 |
| DELETE | `/history/{id}` | 删除该条历史及其笔记 |

### 7.2 收藏

收藏某条结论或某段古籍原文，内容为快照文本。同一类型、相同内容重复收藏时返回已有收藏。每人最多 1000 条。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/favorites?kind=&page=&size=` | 分页列表，`kind` 为 `CONCLUSION` 结论 / `CLASSIC` 古籍原文 |
| POST | `/favorites` | `{ kind, module?, title?, content, sourceLabel?, refKey?, historyId? }`，`content` 必填，最多 5000 字；`historyId` 须为本人历史。响应为收藏 `{ id, kind, module, title, content, sourceLabel, refKey, historyId, createdAt }` |
| GET | `/favorites/{id}` | 收藏详情 |
| DELETE | `/favorites/{id}` | 取消收藏 |

### 7.3 个人笔记

给一条测算历史（`HISTORY`）或一份命盘档案（`PROFILE`）写的私密笔记，仅本人可见。纯文本，最多 2000 字（按 Unicode 字符计），不支持 HTML：后端按原文保存并拒绝控制字符，前端只用文本插值展示。同一对象只保留一条笔记。删除历史或档案时一并删除其笔记。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/notes?targetType=&page=&size=` | 分页列表，列表项 `{ id, targetType, targetId, targetTitle, targetExists, content, createdAt, updatedAt }` |
| GET | `/notes/target/{targetType}/{targetId}` | 该对象的笔记，没有时 `data` 为 null |
| PUT | `/notes/target/{targetType}/{targetId}` | `{ content }`，新建或覆盖；内容为空白时删除笔记并返回 null |
| GET | `/notes/{id}` | 笔记详情 |
| PUT | `/notes/{id}` | `{ content }`，修改 |
| DELETE | `/notes/{id}` | 删除 |

### 7.4 每日签到

仅登录用户，游客返回 401 / 40101。按北京时间自然日每天一次；签到记录与次数入账在同一事务内，`(user_id, checkin_date)` 唯一约束保证并发时也只成功一次。奖励写入 `quota_ledger`，`reason = CHECKIN`（`reasonText` 为“每日签到”）。连续签到天数：昨天签过则加 1，否则从 1 开始。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/checkin?month=YYYY-MM` | `{ enabled, reward, checkedInToday, streak, today, monthCheckins, monthDates, remaining }` |
| POST | `/checkin` | `{ date, reward, streak, remaining }`。今日已签到返回 409 / 40907；签到关闭返回 403 / 40308 |

### 7.5 干支历与节气

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/almanac?date=YYYY-MM-DD&time=HH:mm` | 公开。`date` 缺省为今天（北京时间）。返回 `{ date, weekday, lunarText, lunarYearGanzhi, lunarMonth, lunarDay, leapMonth, zodiac, year, month, day, currentTerm, nextTerm, previousTerm, yearTerms, monthDays, note }`，干支为 `{ ganZhi, gan, zhi }`，节气为 `{ name, time, jie }`。年柱以立春为界，月柱以节为界，日柱以 0 点为界；当天按当前时刻、其他日期按 12:00 判断所在节气，可用 `time` 指定。使用项目现有 6tail lunar 与 CalendarEngine。不包含神煞、宜忌、吉凶。日期超出 1900–2100 或格式错误返回 400 / 40001 |

### 7.6 后台签到配置

需 ADMIN，命名与校验方式参考 `/admin/quota-config`。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin/checkin-config` | `{ checkinReward, checkinEnabled }`，默认 `1`、`true` |
| PUT | `/admin/checkin-config` | 可只传部分字段；`checkinReward` 只接受整数（JSON 整数或整数字符串），范围 0–1000；小数（如 1.5、"1.5"、2.0）、超出范围（-1、1001）或非数字返回 400 / 40001。接口按原始 JSON 校验，不会把小数截断为整数。写审计 `UPDATE_CHECKIN_CONFIG` |

新增错误码：409 / 40907 今天已经签到过了；403 / 40308 签到功能暂未开放。

### 7.7 游客留存数据清理

- 定时任务每天 03:15（北京时间）执行一次，可用 `app.retention.guest-cleanup-cron` 调整，`app.retention.guest-cleanup-enabled=false` 可关闭。
- 游客 30 天没有活动时，删除该游客的测算历史、收藏与笔记。「活动」以现有游客会话字段 `guest_sessions.last_seen_at` 判定：游客每次带令牌发起非只读请求都会刷新它，与游客令牌 30 天有效期顺延的口径一致。
- 若游客会话已被现有过期清理删除但仍残留游客数据，则按数据自身最近时间判断（笔记取 `updated_at`，历史与收藏取 `created_at`）。
- 只删除仍归属游客（`user_id` 为空）的数据；已登录账号的数据不受影响，游客登录后已转移到账号的数据也不会被清理。
- 不需要新的数据库迁移。

## 8. 留言反馈（私信式，不公开展示）

数据库迁移 `V50__feedback.sql`：表 `feedback`（id、user_id 游客为空、guest_device_id、ip、type、content、contact、status、admin_note、handled_by、handled_at、created_at），索引 `(user_id, id)`、`(status, created_at)`、`(guest_device_id, created_at)`、`(ip, created_at)`、`(created_at)`；另有锁表 `feedback_rate_lock`（单行 `global`），提交事务先对该行 `SELECT ... FOR UPDATE`，再统计当日条数并写入，保证并发提交不会超出每日上限。

`content`、`contact` 列宽为 VARCHAR(2000)、VARCHAR(200)：业务上限仍是 1000 / 100 个码点，放宽列宽是为了容纳 emoji 等补充平面字符（每个码点占 2 个 UTF-16 单元）。

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/feedback` | 登录用户和游客都可用。请求 `{ type, content, contact? }`。`type` 为 `SUGGESTION` / `BUG` / `OTHER`。`content` 纯文本，去掉首尾空白后按码点计 1–1000 字；`contact` 选填，最多 100 字。两者都拒绝控制字符（换行、回车、制表除外）、零宽字符、双向控制符及其他不可见格式字符（含 BOM、软连字符）。HTML 按纯文本保存。返回 `{ id, type, status: "NEW", createdAt }` |
| GET | `/feedback/mine` | 仅登录用户。返回自己最近 200 条留言 `[{ id, type, content, contact, status, createdAt, handledAt }]`，按 id 倒序，不返回 `admin_note`、`handled_by`。游客或未登录返回 401 |
| GET | `/admin/feedback` | 需 ADMIN。参数 `status`（NEW/HANDLED）、`type`、`keyword`（匹配内容、联系方式、用户名，最长 64 字符）、`from`、`to`（`YYYY-MM-DD` 或 ISO 日期时间，按北京时间，日期含当天）、`page`（从 0 开始）、`size`（默认 20，最大 100）。返回 `{ list, items, total, page, size }`，每项含 `submitter`：登录用户为用户名，游客为「游客」+ 脱敏设备号（前 3 位 + `***` + 后 3 位） |
| GET | `/admin/feedback/{id}` | 需 ADMIN。单条详情，含 `adminNote`、`handledBy`、`handledByName`、`handledAt`、`ip`。不存在返回 404 / 40401 |
| PUT | `/admin/feedback/{id}` | 需 ADMIN。请求 `{ status?, adminNote? }`。改为 `HANDLED` 时写入 `handled_by`、`handled_at`；改回 `NEW` 时清空二者；`adminNote` 传空串表示清空，最多 1000 字并做同样的字符过滤。每次修改写审计日志 `UPDATE_FEEDBACK`（只记录状态变化和备注是否变化，不记录留言或备注原文） |

后台接口鉴权与现有后台接口一致：普通登录用户返回 403 / 40301 并记安全审计 `ADMIN_DENIED`；游客或未登录返回 401 / 40101。

限流（北京时间自然日）：

- 同一登录用户每天最多 5 条。
- 同一设备（`X-Device-Id`，登录用户和游客都计入）每天最多 5 条。
- 同一 IP 每天最多 5 条；IPv6 按 /64 网段归并，与现有次数限流口径一致。
- 全站每天最多 2000 条，可用 `app.feedback.global-daily-limit` 调整。取值说明：单 IP 每天 5 条，2000 条约相当于 400 个不同 IP 各自用满，足以覆盖正常反馈量；同时限制了刷库和后台被垃圾留言淹没的规模。
- 超出任一上限返回 429 / 42902。

日志只记录留言 ID、类型和提交者类别（user/guest），不记录 `content` 和 `contact` 原文。

新增错误码：429 / 42902 留言提交超出每日上限。校验失败沿用 400 / 40001。已全仓核对，42902 未被本分支及同事分支使用。
