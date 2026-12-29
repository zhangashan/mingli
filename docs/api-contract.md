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
| 504 | 50401 | 深度报告生成超时（不扣次） |
| 400 | 40007 | 礼品码无效或不可用 |
| 403 | 40300 | 需要管理员权限 |
| 403 | 40302 | 注册已关闭 |
| 403 | 40303 | 账号已被禁用，请联系管理员 |
| 403 | 40306 | 该功能暂未开放 |
| 403 | 40307 | 账号已注销，无法继续使用 |
| 403 | 40308 | 签到功能暂未开放 |
| 403 | 40309 | 不能调整自己账号的次数 |
| 409 | 40902 | 该手机号已注册，请直接登录或更换手机号 |
| 409 | 40903 | 当前设备已注册过账号，每个设备仅限注册一个账号，请直接登录 |
| 409 | 40904 | 命盘档案数量已达上限 |
| 409 | 40905 | 只能删除草稿状态的公告，已发布的公告请先下线 |
| 409 | 40906 | 当前公告状态不允许该操作 |
| 409 | 40907 | 今天已经签到过了 |
| 413 | 41301 | 提交的内容过长（请求体超过 64 KB） |
| 429 | 42902 | 今天已提交 5 条留言，请明天再试 |
| 503 | 50301 | 系统正在维护中，请稍后再试。 |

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
| 合盘 | `POST /readings/hepan` | 可选（用档案时需 JWT 或游客） | 八字合盘，不保存记录 |
| 记录 | `GET /readings` | JWT 或游客 | 历史记录 |
| 记录 | `GET /readings/{id}` | JWT 或游客 | 记录详情 |
| 记录 | `DELETE /readings/{id}` | JWT 或游客 | 删除记录 |
| 收藏 | `PUT /readings/{id}/favorite` | JWT | 收藏 / 取消收藏 |
| 分享 | `POST /readings/{id}/share` | JWT | 生成分享链接 |
| 分享 | `DELETE /readings/{id}/share` | JWT | 取消分享 |
| 分享 | `GET /share/{shareToken}` | 无 | 查看分享报告 |
| 深度报告 | `POST /readings/deep-report/preview` | 可选 | 预览八字深度报告（第 7 节） |
| 深度报告 | `POST /readings/deep-report/quote` | 可选 | 查询导出费用与免扣状态 |
| 深度报告 | `POST /readings/deep-report/pdf` | 可选 | 生成并下载 PDF |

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

### 3.9 八字合盘（hepan-1.0.0）

**`POST /readings/hepan`**

请求：
```json
{
  "partyA": { "profileId": null, "birth": { "calendarType": "SOLAR", "gender": "FEMALE", "solarDate": "1995-06-18", "birthTime": "09:30", "hourUnknown": false }, "options": { "trueSolarTime": false, "birthplace": null } },
  "partyB": { "profileId": 10, "birth": null, "options": null }
}
```
- `partyA`（甲方）、`partyB`（乙方）均必填。每方 `profileId` 与 `birth` 二选一，同时传以 `birth` 为准；两方可混用两种方式。
- 使用档案且未传 `options` 时沿用档案选项。档案须属于调用者，否则 403 / 40301 或 404 / 40401。
- `birth.gender` 仍为排盘必填，两方性别任意组合，对照逻辑不区分性别。
- 某一方校验失败时，错误 `message` 前加「甲方：」或「乙方：」，`errors[].field` 前加 `partyA.` 或 `partyB.`。

响应 `data`：
```json
{
  "ruleSetVersion": "hepan-1.0.0",
  "partyA": { "side": "A", "label": "甲方", "profileId": null, "profileName": null, "chart": { } },
  "partyB": { "side": "B", "label": "乙方", "profileId": 10, "profileName": "朋友", "chart": { } },
  "sections": [
    {
      "key": "RELATIONS", "title": "干支合冲刑害", "intro": "……", "emptyText": null,
      "items": [
        {
          "type": "CHONG", "title": "地支六冲",
          "facts": ["甲方日支子与乙方日支午：子午相冲"],
          "links": [ { "type": "CHONG", "members": [ { "side": "A", "position": "day", "value": "子" }, { "side": "B", "position": "day", "value": "午" } ] } ],
          "sourced": true,
          "conclusion": "……", "plainText": "……",
          "ruleIds": ["ZPZQ-07-CHONGJI-107"],
          "citations": [ { "book": "子平真诠（某知名大师评注）", "chapter": "七、论刑冲会合解法", "lineStart": 775, "lineEnd": 775, "quote": "……", "note": null } ],
          "note": null
        }
      ]
    }
  ],
  "notices": ["……"]
}
```

| section.key | 内容 | item.type |
|---|---|---|
| `DAY_MASTER` | 日主五行生克 | `SAME` / `GENERATE_A_TO_B` / `GENERATE_B_TO_A` / `CONTROL_A_TO_B` / `CONTROL_B_TO_A` |
| `RELATIONS` | 两盘四柱间的干支关系，每类合并为一条 | `HE` / `LIUHE` / `SANHE` / `CHONG` / `XING` / `HAI` |
| `TEN_GODS` | 先「甲方日主在乙方的十神」，后反之 | 十神名 |
| `TIAO_HOU` | 各自首选调候用神是否见于对方天干或地支本气 | `PROVIDED` / `NOT_PROVIDED` |
| `USEFUL_GOD` | 对方日主五行在本方喜忌中的类别 | `USEFUL` / `FAVORABLE` / `UNFAVORABLE` / `IDLE` / `UNKNOWN` |
| `PALACE` | 两方日支关系 | `LIUHE` / `CHONG` / `XING` / `HAI` / `SANHE` / `SAME` / `NONE` |

- `sourced = true`：必有 `conclusion`、`plainText`、`ruleIds`（现有规则库的规则 id，调候为 `QT-MATRIX-*`）和 `citations`。`quote` 为该规则引文的原文或其连续片段。
- `sourced = false`：规则库无可用依据，只列 `facts`；`conclusion`、`plainText` 为 null，`ruleIds`、`citations` 为空，`note` 说明原因。
- `links` 与 `facts` 按下标对应（仅 `RELATIONS`、`PALACE`）。`SANHE` 要求两盘合并后三字齐全，且任一方单独不齐；`PALACE` 中的 `SANHE` 表示两日支同属一组。
- 没有关系时 `items` 为空，`emptyText` 给出说明。
- 不输出分数、等级或吉凶评级。引文出处按 2.7 输出。不写入 `fortune_records`；每次新提交成功后自动记入测算历史（`HEPAN`，见 11.1）。

扣次：每次新提交扣 1 次（流水 `ref = hepan`），计算成功后才扣，并在响应头返回 `X-Reading-Pass`。该凭证绑定调用者与这一组命盘（区分甲乙顺序），携带后对同一组再次请求免扣。它与单盘凭证互不通用。详见 6.1。

板块开关：归属 `BAZI` 板块，`HepanController` 在扣次之前调用 `ModuleSwitchService.require(BAZI)`，关闭时返回 403 / 40306。成功后记一条 BAZI 测算事件。

### 3.10 梅花易数 · 测字（规则库 meihua-1.1.0）

依据《梅花易数》卷四、卷五测字部分，纯规则匹配输出。属梅花易数板块（`module` 为 `MEIHUA`），两个接口都受 MEIHUA 板块开关控制（关闭时 403 / 40306），`POST /meihua/cezi` 成功后记一条 MEIHUA 测算事件。测字暂不记入测算历史。`/meta/meihua/version` 的条数统计仍只计起卦规则，测字条数见 `GET /meihua/cezi/meta`。

| 方法与路径 | 鉴权 | 说明 |
|---|---|---|
| `GET /meihua/cezi/meta` | 无 | 版本、条数与全部可选项，不计次 |
| `POST /meihua/cezi` | 可选 | 测字，结果不落库，计次 1 次（见 6.1） |

**可选项** `data`：`{ruleSetVersion, module, source, counts, topics, styles, spacings, shapes, omens, directions, elements, disclaimer}`。选项为 `{code, label}`，`topics[]` 另有 `ruleCount`（该专题可由字形或书写特征直接匹配的实务条目数）。`counts` 为 `{core, coreEvaluable, dict, practice, practiceEvaluable, total, withheld, active}`。

**请求**（除 `text` 外均可省略）

| 字段 | 说明 |
|---|---|
| `text` | 1–3 个汉字（U+4E00–U+9FFF），忽略空白与标点；重复的字只分析一次 |
| `topic` | 缺省 `GENERAL`。`GENERAL` 综合、`PLANNING` 求谋、`WEALTH` 求财、`CAREER` 功名学业、`MARRIAGE` 婚恋、`HOUSEHOLD` 家宅、`TRAVELER` 出行行人、`LOST_ITEM` 失物、`DISPUTE` 纠纷、`HEALTH` 健康调养、`VISIT` 访人、`CHILDBIRTH` 六甲（后两项受内容显示控制，见第 17 节） |
| `style` | 书写风格：`NEAT` 端正、`STEADY` 稳重、`REFINED` 清秀、`VIGOROUS` 刚健、`LIGHT` 轻快、`ROUND` 圆润、`CURSIVE` 连笔草书、`UNEVEN` 高低不齐、`LOOSE` 潦草、`BROKEN` 笔画有缺损 |
| `spacing` | 笔画疏密：`JOINED` 笔画相连、`SPACED` 稀疏开阔 |
| `shape` | 字形体态，给出时据此定主五行：`SLENDER` 瘦长、`SQUARE` 方正、`PLUMP` 丰满、`STURDY` 敦厚、`TAPERED_TOP` 上尖下阔 |
| `omens` | 字符串数组，最多 3 项；`CLEAR` 与 `RAIN` 互斥，`IN_BAMBOO` 与 `BESIDE_FRUIT_TREE` 互斥。`HAPPY_TALK` 闻欢声笑语、`SAD_TALK` 闻忧愁言语、`MAGPIE` 闻喜鹊声、`ROOSTER` 闻鸡鸣、`HORSE` 闻马嘶、`QING` 闻敲击声、`WATER` 闻水声、`BREAKING` 闻破碎声、`FLOWER_CARRIED` 见人持花、`WINE_CARRIED` 见人携酒、`FRUIT` 见到果子、`PAINTING` 见到图画、`FISH` 见到鱼、`PEAR` 见到梨、`SEAL` 见到印章、`SCALE` 见到秤、`BROKEN_VESSEL` 见破损器物、`CLEAR` 天晴、`RAIN` 下雨、`IN_BAMBOO` 在竹林间、`BESIDE_FRUIT_TREE` 在果树旁、`NIB_FALLEN` 笔头落地、`INK_BREAK` 墨迹中断、`INCOMPLETE` 字未写全 |
| `direction` | 外应方位：`FRONT` 前方、`BACK` 后方、`LEFT` 左方、`RIGHT` 右方 |
| `ownElement` | 本人五行 `WOOD` / `FIRE` / `EARTH` / `METAL` / `WATER`，用于匹配字与人的生克条目 |
| `datetime` | 北京时间，如 `2026-12-29T10:00`，缺省为当前时刻；23 时后按次日 |

非法字符、字数超限或未知选项返回 400（40001），不扣次。

```json
{ "text": "银", "topic": "WEALTH", "style": "NEAT", "omens": ["MAGPIE"], "datetime": "2026-12-29T10:00" }
```

**响应** `data`

| 字段 | 说明 |
|---|---|
| `ruleSetVersion` / `module` / `input` / `topic` / `topicTitle` / `castTime` | 基本信息 |
| `lunarInfo` | 与 `POST /meihua/divine` 相同的历法信息 |
| `context` | `{season, seasonName, timeOfDay (DAY\|NIGHT), hourName, dayStemElement, hourElement, daySpirit, choices[]}`，`choices` 为已选项的中文名 |
| `glyphs[]` | 拆字分析 |
| `topicReadings[]` | 所选专题命中的条目，`GENERAL` 时为空 |
| `generalReadings[]` | 通论条目；由字形命中的每字最多 8 条 |
| `waiying[]` | 外应条目 |
| `references[]` | 时令旺相、卦位等参考 |
| `methodNotes[]` | 不能由字形自动判定的方法说明 |
| `notes[]` / `notice` / `disclaimer` | 推算口径、提示（无则 null）、免责声明 |

`glyphs[]` 每项：`{glyph, classical, strokes, radical, structure, structureName, parts[], element, trigrams[], numberTrigram, sixSpirits[], glyphReadings[], radicalImages[]}`

- `classical` 为检索字诀所用的繁体字，与输入相同时为 null。`structure` 取 `SINGLE` / `LEFT_RIGHT` / `TOP_BOTTOM` / `SEMI_ENCLOSED` / `ENCLOSED`。
- `element`：`{element, elementName, basis, shares[{element, elementName, count}], state, stateName, changSheng, evidence}`。主五行依次按所选体态、五行本字、带五行含义的部首、相对常见字平均水平最突出的笔画类别取定。原文旺相表不列「死」，未列时 `state` 为 null、`stateName` 为「原表未列」。
- `trigrams[]`（字形取卦，最多 3 个）与 `numberTrigram`（总笔画除八取余配先天卦数）：`{code, number, name, symbol, elementName, nature, image, basis, references[]}`。
- `sixSpirits[]`：`{code, name, basis}`。

条目 `CeziEntry`：`{ruleId, glyph, title, level, category, basis, plainText, citations[]}`。`glyph` 仅在多字输入且条目归属某一字时有值。`ruleId` 供定位，前端不展示。

**续看**：响应头返回 `X-Reading-Pass`，绑定调用者、`input`、`castTime` 与全部可选项。携带该凭证、把 `datetime` 设为返回的 `castTime`、只改 `topic` 时免扣。

**口径**

- 出处统一为「《梅花易数》（邵雍）」，`volume` 为卷四或卷五，`lineStart` / `lineEnd` 为 null；属古籍，经 2.7 输出层后原样展示 `quote`。`input`、`glyph`、`classical` 不做改写。
- 三份规则原件共 650 条。其中神煞名目、刑狱灾祸、孕产推断、六亲刑克、贬损人格等 42 条列在 `rules/cezi/cezi_integration.json` 的 `withheld` 中，现已标注内容类别并默认输出（`counts.withheld` 为 0），可由内容显示控制隐藏；其余条目加载时做红线扫描。另有 `rules/content/cezi.json` 的 14 条补录。
- `HEALTH`：常规条目只输出调养倾向，`level` 为 `REFERENCE`，病症类条目保留出处但 `quote` 为 null 并以 `note` 说明，其后随附带原文的 `SUP-CZ-*` 补录；不输出通论、外应、字诀、偏旁取象和六神之形。
- 字形数据来源与许可见 `rules/meihua/chars/README.txt`、`UNICODE-LICENSE.txt`。笔画多少等数量阈值为工程约定。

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

- 计次接口：`POST /readings`、`POST /readings/batch`、`POST /readings/sanming`（未带 `chartId` 时）、`POST /readings/hepan`、`POST /xiaoliuren/divine`、`POST /meihua/divine`、`POST /meihua/cezi`（计为 meihua）、`POST /liuyao/divine`。每次新提交扣 1 次，一次 batch 只扣 1 次。
- 不计次：`/charts/calculate` 排盘预览、meta 与参考接口、查看已保存记录、带 `chartId` 的三命查询（须为本人记录）。
- 先计算结果，成功后才扣次；参数错误或计算失败不扣。八字记录落库与扣次在同一事务内。
- 管理员与普通用户一样计次。
- 游客：设备标识与 IP（IPv6 按 /64）各自计数，但上限分开：每个设备每日 `quota_guest_daily`（默认 3）次，每个出口 IP 每日 `quota_guest_ip_daily`（默认 30）次，任一维度用尽即停止；未带设备标识时只按 IP 上限。同一运营商、办公网出口 IP 下的多个游客共用 IP 上限，而不是每设备的 3 次。按 Asia/Shanghai 自然日 0 点重置。

`POST /xiaoliuren/divine` 现在也校验携带的凭证，无效凭证返回 401。

| 头 | 方向 | 说明 |
|---|---|---|
| `X-Device-Id` | 请求 | 16–128 位可见 ASCII；游客计数与邀请防刷使用 |
| `X-Quota-Remaining` | 响应 | 本次扣次后的剩余次数，未扣次时不返回 |
| `X-Reading-Pass` | 双向 | 续看凭证。`POST /readings`、`/readings/batch`、计次的 `/readings/sanming`、`/readings/hepan`、`POST /meihua/cezi` 、深度报告接口及 `GET /readings/{id}`、`GET /history/{id}` 返回 |

续看凭证为 HMAC 签名，绑定调用者（用户或游客设备）与命盘（四柱、性别、出生时间）。在同一结果内切换专题、大运、流年、子女流派时携带则免扣，余额为 0 也可用。新提交的测算不要携带。凭证无效或命盘不同时按新测算处理。测字的凭证绑定输入的字、时间与可选项，切换专题免扣（见 3.10）。

合盘凭证绑定调用者与甲乙两张命盘（含顺序），只对同一组合盘的再次请求免扣，不能用于单盘推算；单盘凭证也不能用于合盘。前端切换对照页签不发请求，重新打开页面直接展示本地保存的结果。

### 6.2 用户接口

用户身份只取自 JWT，这些接口不接受用户 ID。

- `GET /quota`：`{ kind: "USER"|"GUEST", enabled, remaining, guestDailyLimit, resetAt, initialQuota, inviteReward }`。
- `GET /quota/ledger?page=1&size=20`（需登录）：分页 `{ id, delta, balanceAfter, reason, reasonText, ref, note, createdAt }`。reason 为 `INITIAL_GRANT` / `READING` / `INVITE_REWARD` / `ADMIN_ADJUST` / `GIFT_CODE` / `CHECKIN`。后台调整的备注与操作人只对管理员可见。
- `GET /quota/invites`（需登录）：`{ inviteCode, inviteUrl, invitePath, rewardPerInvite, invitedCount, rewardsEarned, invitees: [{ name, status, reward, registeredAt }] }`。返回已发放（`REWARDED`）、待发放（`PENDING`）和当日上限顺延（`DAILY_CAP`）的邀请，每条带 `status` 字段；不返回其他不发放状态。用户名脱敏，不返回被邀请人 ID，最多返回最近 100 条。`invitedCount`、`rewardsEarned` 仍只统计已发放的邀请。
- `GET /invites/check?code=`（公开）：`{ valid }`，不透露邀请人信息。超限返回 429 / 42901。
- `POST /auth/register` 新增可选 `inviteCode`。响应 `inviteApplied`：`null` 未填写，`true` 邀请生效，`false` 已注册但不满足奖励条件。

### 6.3 邀请规则

- 邀请码为 10 位 SecureRandom 字符，大小写不敏感，注册时生成；存量用户在服务启动时补发。
- 邀请链接形如 `https://zhiweizj.site/register?invite=CODE`。
- **无效邀请码（含邀请人已被禁用）拒绝本次注册**（400 / 40006），用户修改或清空后可重新提交。这样可避免笔误导致邀请关系丢失。
- 同手机号、同设备的重复注册沿用既有 409 拒绝。若注册本身成功但不满足奖励条件，账号照常创建，邀请关系记为未发放，不给奖励。原因：`SELF_INVITE`、`SAME_DEVICE`（与邀请人注册或登录使用过的设备相同）、`DUPLICATE_DEVICE`、`DUPLICATE_PHONE`、`BALANCE_LIMIT`。后台解绑设备不会清除设备历史。

**邀请奖励改为延后发放（安全修复 M-01）**

- 通过上述防刷校验的邀请，注册时记为 `PENDING`（待发放），此时不增加邀请人次数。注册响应 `inviteApplied` 对 `PENDING` 仍为 `true`，表示邀请关系已登记。
- 被邀请人首次成功测算（八字、批量、三命、六爻、梅花、小六壬任一）后结算：
  - 同一 IP（IPv6 按 /64 网段）当天使用同一邀请码注册的账号，按注册先后排序，第 4 个及之后记为 `IP_LIMIT`，不发放。
  - 被邀请人已注销或被禁用记为 `INVITEE_INACTIVE`，不发放。
  - 邀请人累计已发放次数达到 `quota_invite_total_cap` 时记为 `TOTAL_LIMIT`，不再发放。
  - 邀请人当天（北京时间）已发放次数达到 `quota_invite_daily_cap` 时记为 `DAILY_CAP`，仍属待发放；之后被邀请人再次成功测算时重新结算，可在之后的日期发放。
  - 否则发放 `quota_invite_reward`，记为 `REWARDED`；邀请人余额达到上限时记为 `BALANCE_LIMIT`。
- 结算使用条件更新（仅 `PENDING`/`DAILY_CAP` 可变为 `REWARDED`）并锁定邀请人账户行，重复或并发测算不会重复发放。
- 状态与后台展示文案：`PENDING` 待发放：等待被邀请人首次测算；`DAILY_CAP` 待发放：邀请人当日奖励次数已达上限，次日再结算；`REWARDED` 已发放；`IP_LIMIT` 不发放：同一网络当天使用该邀请码注册的账号过多；`INVITEE_INACTIVE` 不发放：被邀请人账号已注销或被禁用；`INVITER_INACTIVE` 不发放：邀请人账号已注销或被禁用；`PENDING_LIMIT` 不发放：邀请人待发放的邀请奖励已达累计上限；`TOTAL_LIMIT` 不发放：邀请人累计获得的邀请奖励已达上限；其余原因沿用原文案。`GET /admin/users/{id}/invites` 与 `GET /admin/invites` 的 `status` / `statusText` 返回上述状态。
- 用户侧 `GET /quota/invites` 的 `invitedCount`、`rewardsEarned` 仍只统计已发放的邀请；`invitees` 列表同时返回 `PENDING`、`DAILY_CAP` 记录并带 `status`。
- 用户侧 `GET /quota/ledger` 中 `INVITE_REWARD` 记录的 `ref`、`note` 返回 `null`，不再暴露被邀请人标识。

### 6.4 后台接口

均需 ADMIN。分页与其他后台接口一致，从 0 开始，返回 `{ items, total, page, size }`。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin/quota-config` | `{ initialQuota, guestDailyQuota, guestIpDailyQuota, inviteReward, inviteDailyCap, invitePendingCap, reportPdfCost, inviteTotalCap }` |
| PUT | `/admin/quota-config` | 可只传部分字段，写审计 `UPDATE_QUOTA_CONFIG` |
| GET | `/admin/quotas?keyword=&page=&size=` | 按用户名、昵称、手机号、邀请码搜索；含 `remaining`、`invitedCount`、`invitedBy` |
| GET | `/admin/users/{id}/quota` | `{ user, rewardsEarned, inviter, ledger }`，ledger 为最近 50 条 |
| POST | `/admin/users/{id}/quota/adjust` | `{ delta, reason, requestId? }`，delta 必须是 JSON 整数（小数或字符串返回 400），不能调整自己的账号，此时返回 403 / 40309；`requestId` 为 8–64 位，可包含字母、数字、下划线和连字符（首尾空白会去掉，不符合时返回 400 / 40001），同一管理员重复提交同一 `requestId` 不会重复入账；未提供时，10 秒内同一管理员对同一用户的相同调整视为重复提交。delta 为 ±100000 内非零整数，reason 必填且不超过 200 字，调整后不得为负。写审计 `ADJUST_QUOTA` |
| GET | `/admin/users/{id}/invites?keyword=` | 该用户邀请的人，含注册时间与发放结果 |
| GET | `/admin/invites?keyword=` | 全站邀请关系搜索 |

### 6.5 配置

| 配置键 | 默认 | 范围 | 生效范围 |
|---|---|---|---|
| `quota_initial`（API `initialQuota`） | 99 | 0–100000 | 新注册用户的初始次数，不回溯已有用户 |
| `quota_guest_daily`（API `guestDailyQuota`） | 3 | 0–1000 | 游客每个设备每日次数，立即生效；0 表示游客不能测算 |
| `quota_guest_ip_daily`（API `guestIpDailyQuota`） | 30 | 0–100000 | 游客每个出口 IP（IPv6 按 /64）每日次数，立即生效；0 表示游客不能测算 |
| `quota_invite_reward`（API `inviteReward`） | 10 | 0–10000 | 每成功邀请 1 人给邀请人的奖励，被邀请人不额外获得 |
| `quota_invite_daily_cap`（API `inviteDailyCap`） | 5 | 0–1000 | 每个邀请人每天最多获得的邀请奖励次数，0 表示暂停发放 |
| `quota_invite_pending_cap`（API `invitePendingCap`） | 30 | 0–10000 | 每个邀请人累计可顺延的待发放奖励（`PENDING` + `DAILY_CAP`）上限，达到后新邀请记为 `PENDING_LIMIT`，不再发放 |
| `quota_invite_total_cap`（API `inviteTotalCap`） | 100 | 0–100000 | 每个邀请人累计最多获得的邀请奖励次数，达到后新邀请和待结算邀请记为 `TOTAL_LIMIT`，不再发放 |
| `report_pdf_cost`（API `reportPdfCost`） | 1 | 0–1000 | 每生成一份八字深度报告 PDF 消耗的次数，立即生效；0 表示免费 |

| 环境变量 | 配置项 | 默认 | 说明 |
|---|---|---|---|
| `QUOTA_ENABLED` | `app.quota.enabled` | true | 扣次总开关，关闭后所有测算不扣次（主要供测试） |
| `QUOTA_PASS_TTL` | `app.quota.pass-ttl` | 24h | 八字续看凭证有效期 |
| `INVITE_BASE_URL` | `app.quota.invite-base-url` | 生产 `https://zhiweizj.site`，开发为空 | 邀请链接前缀；为空时前端用当前域名拼接 |
| `RATE_LIMIT_INVITE_CHECK_PER_MIN` | `app.security.rate-limit.invite-check-per-minute` | 10 | 每 IP 每分钟邀请码校验次数（含带邀请码的注册） |

表结构见迁移 `V6__quota_and_invites.sql`。


## 7. 后台与用户站新增接口（礼品码、报表、二维码、注销、板块开关）

迁移：`V8__admin_backend.sql`。所有 `/api/v1/admin/**` 接口要求 ADMIN 角色：未登录 401 / 40101，普通用户 403 / 40300。新增后台列表分页从 0 开始，返回 `{ list, items, page, size, total }`，其中 `list` 与 `items` 内容相同（后台前端读取 `list`，既有后台接口使用 `items`）。

### 7.1 新增错误码

| HTTP | 业务码 | 枚举 | 说明 |
|---|---|---|---|
| 400 | 40007 | `GIFT_CODE_INVALID` | 礼品码无效或不可用。不存在、未生效、已过期、已停用、已用完、本人已兑换过，均返回同一提示，避免泄露礼品码是否存在 |
| 403 | 40306 | `MODULE_DISABLED` | 该板块已关闭，暂未开放 |
| 403 | 40307 | `ACCOUNT_CANCELLED` | 账号已注销。已注销账号登录时返回；若注销后旧 token 仍与库中版本一致也返回此码，通常旧 token 因 `token_version` 递增而先返回 401 / 40101 |
| 403 | 40309 | `QUOTA_SELF_ADJUST` | 管理员通过 `POST /admin/users/{id}/quota/adjust` 调整自己账号的次数 |

### 7.2 礼品码

| Method | Path | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/v1/admin/gift-codes?keyword=&type=&status=&page=&size=` | 管理员 | keyword 匹配码或备注；type：UNIVERSAL / SINGLE / MULTI；status：ACTIVE / DISABLED / EXPIRED / EXHAUSTED |
| POST | `/api/v1/admin/gift-codes` | 管理员 | `{ type, code?, grantQuota, maxRedemptions, validFrom, validTo, remark?, quantity? }`，返回 `GiftCode[]`。审计 `CREATE_GIFT_CODE` |
| POST | `/api/v1/admin/gift-codes/{id}/disable` | 管理员 | 停用，返回该 GiftCode。审计 `DISABLE_GIFT_CODE` |
| GET | `/api/v1/admin/gift-codes/{id}/redemptions?page=&size=` | 管理员 | 兑换记录 `{ id, giftCodeId, code, userId, username, nickname, grantQuota, redeemedAt }` |
| POST | `/api/v1/gift-codes/redeem` | 登录用户 | `{ code }` → `{ grantQuota, remaining }` |

- `GiftCode = { id, code, type, grantQuota, maxRedemptions, redeemedCount, validFrom, validTo, status, remark, createdBy, createdAt }`。`createdBy` 为管理员用户名。
- 类型：UNIVERSAL 通用码，每人一次，`maxRedemptions` 可为 null（不限总量）或正整数；SINGLE 一次性码，`maxRedemptions` 固定为 1；MULTI 多次码，必须填写 1–1000000 的总次数，每人一次。
- 自动生成的码为 16 位 SecureRandom 字符（去掉易混字符）；自定义码为 8–32 位字母、数字、下划线或短横线，统一转大写保存，兑换时不区分大小写。`quantity` 为 1–500，填写自定义码时只生成 1 个。`grantQuota` 为 1–100000。
- 有效期接受 `YYYY-MM-DDTHH:mm:ssZ`（如 `+0800`、`+08:00`、`Z`）、不带时区的本地时间（按北京时间）或 `YYYY-MM-DD`（开始取 00:00:00，结束取 23:59:59）。
- 状态：DISABLED 优先；其次 validTo 已过为 EXPIRED；再次已兑次数达到上限为 EXHAUSTED；否则 ACTIVE。
- 兑换在一个事务中完成：插入兑换记录（唯一约束 `(gift_code_id, user_id)` 防止同一用户重复兑换）→ 条件更新 `UPDATE gift_codes SET redeemed_count = redeemed_count + 1 WHERE ... status = 'ACTIVE' AND (max_redemptions IS NULL OR redeemed_count < max_redemptions) AND 在有效期内` → 给用户加次数并写 `quota_ledger`（reason = `GIFT_CODE`）。任一步失败整体回滚。
- 兑换限流：每个用户每分钟 5 次、每个 IP 每分钟 10 次，超出返回 429 / 42901。可用 `RATE_LIMIT_GIFT_REDEEM_USER_PER_MIN`、`RATE_LIMIT_GIFT_REDEEM_IP_PER_MIN` 调整。
- 用户余额加上赠送次数会超过 1000000 时兑换失败并回滚，该码的次数不被占用。

### 7.3 数据报表

`GET /api/v1/admin/reports/overview?from=YYYY-MM-DD&to=YYYY-MM-DD`（管理员）。日期为北京时间自然日，含首尾；省略时取最近 30 天；区间最长 366 天。

返回 `{ from, to, registrations{total,daily[]}, readings{total,byModule[{module,moduleName,count}],daily[]}, inviteConversion{registrations,invitedRegistrations,inviters,conversionRate}, retention{summary{nextDay,day7,day30},cohorts[{date,cohortSize,nextDay,day7,day30}]}, giftRedemptions{total,quotaGranted,daily[]} }`。

- 注册数不含管理员账号。
- 测算量来自 `reading_events`，从本版本上线后开始累计。板块：BAZI（八字各专项、batch）、QIONGTONG（topic = TIAO_HOU）、SANMING（`POST /readings/sanming`，以及 includeSanming = true 的八字推算额外计一次）、MEIHUA、LIUYAO、XIAOLIUREN。一次 batch 按涉及的板块各计一次。
- 邀请转化：区间内注册用户中存在邀请关系的人数 / 注册数；inviters 为这些被邀请人对应的邀请人数。
- 留存：按注册日分组。次日 / 7 日 / 30 日留存 = 该组用户中在注册后第 1 / 7 / 30 天当天有活跃记录的比例。活跃指当天携带有效登录凭证访问过任一接口（记录在 `user_activity_days`，自上线后开始累计）。目标日晚于今天，或该组人数为 0 时为 null。summary 为已到期各组按人数加权的比例。比率为 0–1，保留 4 位小数。

### 7.4 联系作者二维码

| Method | Path | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/v1/admin/site-config/contact-qr` | 管理员 | `{ url, updatedAt }`，未上传时 url 为 null |
| POST | `/api/v1/admin/site-config/contact-qr` | 管理员 | multipart/form-data，字段 `file`。审计 `UPLOAD_CONTACT_QR` |
| DELETE | `/api/v1/admin/site-config/contact-qr` | 管理员 | 删除图片，返回 `{ url: null, updatedAt }`。审计 `DELETE_CONTACT_QR` |
| GET | `/api/v1/site/contact-qr` | 公开 | 返回 PNG 图片；未上传时 404 / 40401 |

- 只接受 PNG、JPG、WebP，按文件内容（magic bytes）判断，不信任扩展名或 Content-Type；不超过 2MB；宽高不超过 4096。
- 解码后重新编码为 PNG，去除 EXIF 等元数据。文件名随机为 `contact-qr-<32位十六进制>.png`，上传时的文件名不参与存储路径；读取时只接受该命名格式，并确认路径位于上传目录内。
- 存储目录由 `UPLOAD_DIR`（配置 `app.upload.dir`）指定，默认 `./uploads`。生产环境应设为后端运行用户可写、且不对外直接暴露的目录，并纳入备份。
- 返回的 url 形如 `/api/v1/site/contact-qr?v=<版本>`，更换图片后版本变化，便于刷新缓存。

### 7.5 注销账号

| Method | Path | 鉴权 | 说明 |
|---|---|---|---|
| POST | `/api/v1/users/me/cancel` | 登录用户 | `{ password, reason? }`。密码错误 401 / 40102。只作用于当前登录用户 |
| GET | `/api/v1/admin/users/{id}/cancellation` | 管理员 | `{ userId, cancelled, cancelledAt, reason, operator }` |
| PUT | `/api/v1/admin/users/{id}/cancellation` | 管理员 | `{ cancelled, reason }`，reason 必填。`cancelled = false` 表示取消注销标记。审计 `CANCEL_USER` / `RESTORE_USER` |

- 注销只设置 `users.cancelled`、`cancelled_at`、`cancel_reason`、`cancel_operator`，并递增 `token_version` 使已签发 token 失效；不删除任何数据。
- 已注销账号不能登录（403 / 40307）。手机号与注册设备的唯一约束仍然有效，注销后不能用同一手机号或设备重新注册。
- 管理员账号不能注销。

### 7.6 板块开关

| Method | Path | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/v1/admin/modules` | 管理员 | `[{ key, name, enabled, updatedAt, updatedBy }]`，顺序 BAZI、MEIHUA、QIONGTONG、LIUYAO、XIAOLIUREN、SANMING |
| PUT | `/api/v1/admin/modules/{key}` | 管理员 | `{ enabled }`，返回该项。未知 key 返回 404 / 40401。审计 `UPDATE_MODULE` |
| GET | `/api/v1/site/public-config` | 公开 | 新增 `modules: { BAZI, MEIHUA, QIONGTONG, LIUYAO, XIAOLIUREN, SANMING }` 与 `contactQrUrl`（未上传为 null） |

板块关闭时，对应接口返回 HTTP 403 / 40306，判断发生在扣次数之前，因此不扣次数：

| 板块 | 受控接口 |
|---|---|
| BAZI | `POST /charts/calculate`、`POST /bazi/chart`、`POST /readings` 与 `POST /readings/batch` 中 topic 不是 TIAO_HOU 的请求、`GET /meta/topics`、`GET /meta/rules/version`、`POST /readings/hepan`、`POST /readings/deep-report/preview`、`/quote`、`/pdf` |
| QIONGTONG | `POST /readings` 中 topic = TIAO_HOU；`POST /readings/batch` 的 topics 含 TIAO_HOU；`GET /meta/tiao-hou/matrix`、`GET /meta/tiao-hou/version` |
| SANMING | `POST /readings/sanming`；`POST /readings`、`POST /readings/batch` 及深度报告三个接口中 includeSanming = true；`GET /meta/sanming/version` |
| MEIHUA | `POST /meihua/divine`、`GET /meihua/cezi/meta`、`POST /meihua/cezi`、`GET /meta/meihua/version`、`/meta/meihua/topics`、`/meta/meihua/trigrams` |
| LIUYAO | `POST /liuyao/divine`、`GET /meta/liuyao/version`、`/meta/liuyao/topics`、`/meta/liuyao/reference` |
| XIAOLIUREN | `POST /xiaoliuren/divine`、`GET /xiaoliuren/meta`、`GET /xiaoliuren/strokes` |

- batch 中只要有一个非 TIAO_HOU 专项就要求 BAZI 开启，只要含 TIAO_HOU 就要求 QIONGTONG 开启。
- QIONGTONG 关闭时，`POST /readings/hepan` 不返回 `TIAO_HOU` 分节，深度报告的预览与 PDF 不含 `tiaohou` 章，接口本身仍可用。
- 不受开关影响：历史记录的列表、详情、分享查看，档案，`GET /meta/birthplaces`。
- 专项名无法识别时仍按原有错误返回。

### 7.7 次数流水

- `GET /api/v1/admin/quotas` 已返回 `status` 与 `createdAt`，本次未改动。
- `GET /api/v1/admin/users/{id}/quota/ledger?page=&size=`（管理员）：`{ id, userId, change, balanceAfter, source, reason, operator, createdAt }`。source：REGISTER（初始赠送）、CONSUME（测算消耗）、INVITE_REWARD、GIFT_CODE、CHECKIN（每日签到）、ADMIN_ADJUST。reason 为中文说明，后台调整时附备注。operator 为管理员用户名，系统行为为 null。用户不存在返回 404 / 40401。

### 7.8 V8 表结构

- `users` 新增 `cancelled`、`cancelled_at`、`cancel_reason`、`cancel_operator`。
- `gift_codes`：`code`（唯一）、`type`、`grant_quota`、`max_redemptions`（null 为不限）、`redeemed_count`、`valid_from`、`valid_to`、`status`（ACTIVE / DISABLED）、`remark`、`created_by`、`created_at`、`updated_at`。
- `gift_code_redemptions`：`gift_code_id`、`user_id`、`grant_quota`、`redeemed_at`，唯一约束 `(gift_code_id, user_id)`。
- `reading_events`：`module`、`subject_type`（USER / GUEST / ANON）、`user_id`、`subject_key`（SHA-256）、`created_at`。不保存出生信息。
- `user_activity_days`：`(user_id, activity_date)`。
- `site_configs` 新增 `module_enabled_<KEY>`（默认 true）；修改后另存 `module_updated_by_<KEY>`；二维码使用 `contact_qr_file`、`contact_qr_updated_at`。

## 8. 安全修复（安全测试 ea90d2c）

- 登录锁定：锁定键使用规范化用户名（NFKC、去掉零宽等格式字符与组合附加符号、去空白、转小写）加 IP；账号存在时再按 IP + userId 计数，任一计数达到上限即锁定。
- 限流：按解码并规范化的路径匹配（百分号解码、去矩阵参数、合并斜杠、忽略大小写与结尾斜杠）。`/api/v1/**` 下除 `/api/v1/admin/**` 外的接口都计入限流，包括 `/profiles` 与携带续看凭证的测算写记录请求。限流 IP 对 IPv6 按 /64 归并。
- `POST /profiles`：每个用户或游客最多保存 200 条档案（`app.profiles.max-per-owner`），超出返回 409 / 40904。
- `PUT /users/me/password`：原密码连续错误 5 次后锁定 15 分钟，返回 429 / 42901。
- 分页 `page` 超过 100000 返回 400 / 40001；超出范围的时间参数返回 400 / 40001。
- 新增错误码 40904：命盘档案数量已达上限。
- 新增迁移 `V9__invite_pending_rewards.sql`。

## 9. 网站公告（多条）

旧的单条公告存放在 `site_configs` 表的 `announcement_enabled`、`announcement_text` 两个键中（迁移 `V4__admin_and_site_config.sql` 写入）。本次新增 `announcements` 表保存多条公告，旧键保留不删。

### 9.1 字段

| 字段 | 说明 |
|---|---|
| id | 公告 ID |
| title | 必填，最多 60 字 |
| content | 纯文本，必填，最多 5000 字 |
| type | `NORMAL`、`IMPORTANT`、`MAINTENANCE`，默认 `NORMAL` |
| pinned | 是否置顶，默认 false |
| status | `DRAFT`、`PUBLISHED`、`OFFLINE` |
| startAt、endAt | 可空；同时填写时 endAt 必须晚于 startAt |
| createdBy | 创建的管理员 ID；迁移生成的旧公告为 null |
| createdAt、updatedAt、publishedAt | 时间，北京时间 ISO 格式 |

「字」按 Unicode 字符（code point）计数，emoji 等补充平面字符算 1 字。

内容处理：换行统一为 `\n`，去掉首尾空白；标题中的换行和制表符替换为空格。其他控制字符、零宽字符、BOM、双向控制符返回 400 / 40001。内容按纯文本原样保存和返回，后端不做 HTML 转义。**前端必须按文本渲染（例如 `{{ }}` 插值），不得使用 `v-html` 或 `innerHTML`**，否则公告中的 HTML 会被当作代码执行。

### 9.2 管理端接口

全部要求 ADMIN。分页从 0 开始，返回 `{ list, items, total, page, size }`。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin/announcements?status=&type=&keyword=&page=&size=` | 列表；keyword 匹配标题和内容；按置顶、更新时间倒序 |
| POST | `/admin/announcements` | 新增 `{ title, content, type?, pinned?, startAt?, endAt? }`，状态为 DRAFT |
| PUT | `/admin/announcements/{id}` | 修改，字段为 null 表示不修改；startAt / endAt 传空字符串表示清除；不改变状态 |
| POST | `/admin/announcements/{id}/publish` | 发布 |
| POST | `/admin/announcements/{id}/offline` | 下线 |
| DELETE | `/admin/announcements/{id}` | 只能删除草稿 |

时间参数支持 `YYYY-MM-DD`、`YYYY-MM-DDTHH:mm:ss` 和带时区的 ISO 时间。

状态流转：

- 新增为 DRAFT。
- 发布：DRAFT 或 OFFLINE → PUBLISHED，`published_at` 设为当前时间。已下线的公告可以重新发布，重新发布会刷新 `published_at`，排序随之靠前。已是 PUBLISHED 时重复发布为幂等操作，不改变 `published_at`。
- 下线：PUBLISHED → OFFLINE。已是 OFFLINE 时幂等返回。DRAFT 不能下线，返回 409 / 40906。
- 修改不改变状态：已发布的公告修改后仍为已发布，已下线的修改后仍为已下线。
- 删除：只有 DRAFT 可以删除；PUBLISHED 或 OFFLINE 返回 409 / 40905，需先下线并保留记录。
- 新增、修改、发布、下线、删除都写入 `admin_audit_logs`，action 分别为 `CREATE_ANNOUNCEMENT`、`UPDATE_ANNOUNCEMENT`、`PUBLISH_ANNOUNCEMENT`、`OFFLINE_ANNOUNCEMENT`、`DELETE_ANNOUNCEMENT`。幂等的重复发布、重复下线不重复记录。

### 9.3 公开接口

无需登录，分页从 1 开始，返回 `{ list, page, size, total }`，受 API 组限流（含百分号编码、双斜杠、大小写、结尾斜杠等路径变体），维护模式下返回 503 / 50301。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/announcements?page=&size=&type=` | 生效中的公告：状态为 PUBLISHED，且当前时间不早于 startAt（为空不限）、不晚于 endAt（为空不限）。先置顶，再按 publishedAt 倒序，再按 id 倒序。可选 `type` 筛选：`NORMAL`、`IMPORTANT`、`MAINTENANCE`（不区分大小写，空值表示不筛选），其他值返回 400 / 40001 |
| GET | `/announcements/{id}` | 只能读取生效中的公告；草稿、已下线、未开始、已过期或不存在都返回 404 / 40401 |

公开返回字段：`id, title, content, type, pinned, startAt, endAt, publishedAt`。

### 9.4 public-config 兼容

`GET /site/public-config` 中旧字段 `announcementEnabled`、`announcementText` 继续返回 `site_configs` 中的旧值，兼容一个版本，之后移除。旧的后台站点配置接口仍可修改这两个值，但修改不会同步到 `announcements` 表。新增字段 `announcements`：`{ activeCount, latest }`，latest 为按公开列表顺序排列的最新 3 条生效公告摘要（`id, title, type, pinned, publishedAt`）。另含 `latestPublishedAt`：所有生效公告中最新的 `publishedAt`，没有生效公告时为 null；`recentIds`：生效公告按 `publishedAt` 倒序（不考虑置顶）的最近 20 条 id；`latestImportantId`：当前生效的 IMPORTANT 公告中 `publishedAt` 最新那条的 id（不考虑置顶），没有时为 null。前端可用 `latestPublishedAt` / `recentIds` 判断新公告红点，用 `latestImportantId` 判断重要公告提醒。

### 9.5 错误码

| HTTP | code | 说明 |
|---|---|---|
| 409 | 40905 | 只能删除草稿状态的公告 |
| 409 | 40906 | 当前公告状态不允许该操作（草稿下线） |

### 9.6 迁移

`V10__announcements.sql` 创建 `announcements` 表及索引 `idx_announcements_public (status, pinned, published_at)`、`idx_announcements_status_type (status, type)`、`idx_announcements_window (start_at, end_at)`。旧 `announcement_text` 去掉首尾空白后不为空时，迁成一条标题为「网站公告」的 NORMAL 公告；旧 `announcement_enabled` 为 true 时状态为 PUBLISHED 并写入 published_at，否则为 OFFLINE。已在 H2 MySQL 模式验证；SQL 只使用 MySQL 8 与 H2 都支持的语法。

## 10. 安全复测修复（安全复测 f33d717）

- N-01：邀请奖励结算在事务外查出邀请人，结算事务的第一条语句即锁定邀请人账户行，并发结算不再突破每日上限。
- M-01：新增累计待发上限 `quota_invite_pending_cap`（API `invitePendingCap`，默认 30），迁移 `V11__invite_pending_cap.sql`。达到上限后新邀请记为 `PENDING_LIMIT`；顺延结算时若累计待发超过上限，也记为 `PENDING_LIMIT`。本轮不接入人机校验。
- M-03：携带同一命盘有效续看凭证的免扣查看，若本人已有同一命盘、同一专题、同一目标年份的记录，返回已有记录，不再新增。
- L-06：日志（含异常栈）中的中国大陆手机号统一脱敏为前 3 位 + `****` + 后 4 位（`logback-spring.xml`）；关闭 Hibernate 6 实际使用的 `org.hibernate.engine.jdbc.spi.SqlExceptionHelper` 输出。
- L-07 / N-08：所有日期时间参数解析后校验年份在 1900–2100 之间，超出范围或解析失败返回 400 / 40001，不再返回 500；全局捕获 `DateTimeException` 返回 400。
- N-02：`POST /users/me/cancel` 的密码校验与修改密码共用按用户计数的失败锁定，锁定期间返回 429；管理员账号在校验密码前直接返回 400。
- N-03：分享记录的所有者已注销、被禁用或不存在时，`GET /share/{shareToken}` 返回 404；已注销邀请人的邀请码校验为无效，结算时记为 `INVITER_INACTIVE`。
- N-05：管理员不能兑换自己创建的礼品码；创建礼品码的 `grantQuota`、`maxRedemptions`、`quantity` 只接受 JSON 整数，小数或字符串返回 400。
- N-06：自定义礼品码最少 8 位（仍为明文存储）。
- N-07：`UPLOAD_DIR` 改到 `app.upload.dir` 下，环境变量 `UPLOAD_DIR` 现在生效。
- 不处理：N-04（产品决策）、M-04 剩余项（需升级 Spring Boot 4）。
- ask-g6ofh7：管理员调整自己账号次数返回专用错误码 403 / 40309（`QUOTA_SELF_ADJUST`）；调次 `requestId` 统一为 8–64 位字母、数字、下划线或连字符。


---

## 11. 留存功能（测算历史、收藏、个人笔记、每日签到、干支历与节气）

迁移：`V40__retention.sql`、`V41__retention_hepan.sql`（留存功能使用 V40–V49 区间）。

身份只取自 JWT 或 `X-Guest-Token`，接口不接受用户 ID。除签到与后台配置外，登录用户与游客均可使用，且只能读写自己的数据：访问他人数据返回 403 / 40301，数据不存在返回 404 / 40401，未携带任何身份返回 401 / 40101。游客登录或注册后，其测算历史、收藏与笔记随游客归档转移到该用户。

### 11.1 测算历史

- 自动记录：`POST /readings`、`POST /readings/batch`（每个专项一条）、`POST /readings/sanming`、`POST /meihua/divine`、`POST /liuyao/divine`、`POST /xiaoliuren/divine`、`POST /readings/hepan` 成功后各记一条，保存输入摘要、结果摘要与结果快照；八字与穷通另保存 `recordId` 作为结果引用（原记录删除后 `recordId` 置为 null，历史仍可凭快照打开）。匿名调用不记录。记录失败不影响测算结果与扣次。
- 每人最多保留最近 500 条，且快照总量登录用户不超过 32 MB、游客不超过 8 MB。超出时淘汰最旧的记录，并删除挂在其上的笔记。去重与单条上限见第 15 节，测算记录上限见第 16 节。
- `module`：`BAZI` 八字 / `SANMING` 三命通会 / `QIONGTONG` 穷通调候 / `MEIHUA` 梅花易数 / `LIUYAO` 六爻 / `XIAOLIUREN` 小六壬 / `HEPAN` 合盘。
- `HEPAN`：`POST /readings/hepan`（见 3.9）每次新提交成功后自动记录，携带有效凭证续看时不重复记录。`partyASummary` / `partyBSummary` 为甲乙两方摘要，`input` 与 `result` 即该接口的请求与响应。重新打开时补发绑定甲乙两张盘的 `X-Reading-Pass`，与单盘凭证不通用。
- 快照在写入前按测算接口同一套规则（2.7、2.8）改写，重新打开时原样返回。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/history?module=&page=&size=` | 分页 `{ list, page, size, total }`，按时间倒序。列表项 `{ id, module, moduleName, topic, title, inputSummary, resultSummary, recordId, hasNote, partyASummary, partyBSummary, createdAt }` |
| GET | `/history/{id}` | 重新打开：返回保存时的快照 `{ ...列表项, recordAvailable, input, result, readingPass, createdAt }`，不重新计算、不扣次数。八字、穷通、三命会按现有机制补发 `X-Reading-Pass`（响应头与 `readingPass` 字段），可继续切换专题而不重复扣次。结果按输出匿名化口径返回 |
| DELETE | `/history/{id}` | 删除该条历史及其笔记 |

### 11.2 收藏

收藏某条结论或某段古籍原文，内容为快照文本。同一类型、相同内容重复收藏时返回已有收藏。每人最多 1000 条。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/favorites?kind=&page=&size=` | 分页列表，`kind` 为 `CONCLUSION` 结论 / `CLASSIC` 古籍原文 |
| POST | `/favorites` | `{ kind, module?, title?, content, sourceLabel?, refKey?, historyId? }`，`content` 必填，最多 5000 字；`historyId` 须为本人历史。响应为收藏 `{ id, kind, module, title, content, sourceLabel, refKey, historyId, createdAt }` |
| GET | `/favorites/{id}` | 收藏详情 |
| DELETE | `/favorites/{id}` | 取消收藏 |

### 11.3 个人笔记

给一条测算历史（`HISTORY`）或一份命盘档案（`PROFILE`）写的私密笔记，仅本人可见。纯文本，最多 2000 字（按 Unicode 字符计），不支持 HTML：后端按原文保存并拒绝控制字符，前端只用文本插值展示。同一对象只保留一条笔记。删除历史或档案时一并删除其笔记。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/notes?targetType=&page=&size=` | 分页列表，列表项 `{ id, targetType, targetId, targetTitle, targetExists, content, createdAt, updatedAt }` |
| GET | `/notes/target/{targetType}/{targetId}` | 该对象的笔记，没有时 `data` 为 null |
| PUT | `/notes/target/{targetType}/{targetId}` | `{ content }`，新建或覆盖；内容为空白时删除笔记并返回 null |
| GET | `/notes/{id}` | 笔记详情 |
| PUT | `/notes/{id}` | `{ content }`，修改 |
| DELETE | `/notes/{id}` | 删除 |

### 11.4 每日签到

仅登录用户，游客返回 401 / 40101。按北京时间自然日每天一次；签到记录与次数入账在同一事务内，`(user_id, checkin_date)` 唯一约束保证并发时也只成功一次。奖励写入 `quota_ledger`，`reason = CHECKIN`（`reasonText` 为“每日签到”）。连续签到天数：昨天签过则加 1，否则从 1 开始。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/checkin?month=YYYY-MM` | `{ enabled, reward, checkedInToday, streak, today, monthCheckins, monthDates, remaining }` |
| POST | `/checkin` | `{ date, reward, streak, remaining }`。今日已签到返回 409 / 40907；签到关闭返回 403 / 40308 |

### 11.5 干支历与节气

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/almanac?date=YYYY-MM-DD&time=HH:mm` | 公开。`date` 缺省为今天（北京时间）。返回 `{ date, weekday, lunarText, lunarYearGanzhi, lunarMonth, lunarDay, leapMonth, zodiac, year, month, day, currentTerm, nextTerm, previousTerm, yearTerms, monthDays, note }`，干支为 `{ ganZhi, gan, zhi }`，节气为 `{ name, time, jie }`。年柱以立春为界，月柱以节为界，日柱以 0 点为界；当天按当前时刻、其他日期按 12:00 判断所在节气，可用 `time` 指定。使用项目现有 6tail lunar 与 CalendarEngine。不包含神煞、宜忌、吉凶。日期超出 1900–2100 或格式错误返回 400 / 40001 |

### 11.6 后台签到配置

需 ADMIN，命名与校验方式参考 `/admin/quota-config`。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin/checkin-config` | `{ checkinReward, checkinEnabled }`，默认 `1`、`true` |
| PUT | `/admin/checkin-config` | 可只传部分字段；`checkinReward` 只接受整数（JSON 整数或整数字符串），范围 0–1000；小数（如 1.5、"1.5"、2.0）、超出范围（-1、1001）或非数字返回 400 / 40001。接口按原始 JSON 校验，不会把小数截断为整数。写审计 `UPDATE_CHECKIN_CONFIG` |

新增错误码：409 / 40907 今天已经签到过了；403 / 40308 签到功能暂未开放。

### 11.7 游客留存数据清理

- 定时任务每天 03:15（北京时间）执行一次，可用 `app.retention.guest-cleanup-cron` 调整，`app.retention.guest-cleanup-enabled=false` 可关闭。
- 游客 30 天没有活动时，删除该游客的测算历史、收藏与笔记。「活动」以现有游客会话字段 `guest_sessions.last_seen_at` 判定：游客每次带令牌发起非只读请求都会刷新它，与游客令牌 30 天有效期顺延的口径一致。
- 若游客会话已被现有过期清理删除但仍残留游客数据，则按数据自身最近时间判断（笔记取 `updated_at`，历史与收藏取 `created_at`）。
- 只删除仍归属游客（`user_id` 为空）的数据；已登录账号的数据不受影响，游客登录后已转移到账号的数据也不会被清理。
- 不需要新的数据库迁移。

## 12. 留言反馈（私信式，不公开展示）

数据库迁移 `V50__feedback.sql`：表 `feedback`（id、user_id 游客为空、guest_device_id、ip、type、content、contact、status、admin_note、handled_by、handled_at、created_at），索引 `(user_id, id)`、`(status, created_at)`、`(guest_device_id, created_at)`、`(ip, created_at)`、`(created_at)`；另有锁表 `feedback_rate_lock`（单行 `global`），提交事务先对该行 `SELECT ... FOR UPDATE`，再统计当日条数并写入，保证并发提交不会超出每日上限。

`content`、`contact` 列宽为 VARCHAR(2000)、VARCHAR(200)：业务上限仍是 1000 / 100 个码点，放宽列宽是为了容纳 emoji 等补充平面字符（每个码点占 2 个 UTF-16 单元）。

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/feedback` | 登录用户和游客都可用。请求 `{ type, content, contact? }`。`type` 为 `SUGGESTION` / `BUG` / `OTHER`。`content` 纯文本，去掉首尾空白后按码点计 1–1000 字；`contact` 选填，最多 100 字。两者都拒绝控制字符（换行、回车、制表除外）、零宽字符、双向控制符及其他不可见格式字符（含 BOM、软连字符）。HTML 按纯文本保存。返回 `{ id, type, status: "NEW", createdAt }` |
| GET | `/feedback/mine` | 仅登录用户。返回自己最近 200 条留言 `[{ id, type, content, contact, status, createdAt, handledAt }]`，按 id 倒序，不返回 `admin_note`、`handled_by`。游客或未登录返回 401 |
| GET | `/admin/feedback` | 需 ADMIN。参数 `status`（NEW/HANDLED）、`type`、`keyword`（匹配内容、联系方式、用户名，最长 64 字符）、`from`、`to`（`YYYY-MM-DD` 或 ISO 日期时间，按北京时间，日期含当天）、`page`（从 0 开始）、`size`（默认 20，最大 100）。返回 `{ list, items, total, page, size }`，每项含 `submitter`：登录用户为用户名，游客为「游客」+ 脱敏设备号（前 3 位 + `***` + 后 3 位） |
| GET | `/admin/feedback/{id}` | 需 ADMIN。单条详情，含 `adminNote`、`handledBy`、`handledByName`、`handledAt`、`ip`。不存在返回 404 / 40401 |
| PUT | `/admin/feedback/{id}` | 需 ADMIN。请求 `{ status?, adminNote? }`。改为 `HANDLED` 时写入 `handled_by`、`handled_at`；改回 `NEW` 时清空二者；`adminNote` 传空串表示清空，最多 1000 字并做同样的字符过滤。每次修改写审计日志 `UPDATE_FEEDBACK`（只记录状态变化和备注是否变化，不记录留言或备注原文） |

后台接口鉴权与现有后台接口一致：普通登录用户返回 403 / 40300 并记安全审计 `ADMIN_DENIED`；游客或未登录返回 401 / 40101。

限流（北京时间自然日）：

- 同一登录用户每天最多 5 条。
- 同一设备（`X-Device-Id`，登录用户和游客都计入）每天最多 5 条。
- 同一 IP 每天最多 5 条；IPv6 按 /64 网段归并，与现有次数限流口径一致。
- 全站每天最多 2000 条，可用 `app.feedback.global-daily-limit` 调整。取值说明：单 IP 每天 5 条，2000 条约相当于 400 个不同 IP 各自用满，足以覆盖正常反馈量；同时限制了刷库和后台被垃圾留言淹没的规模。
- 超出任一上限返回 429 / 42902。

日志只记录留言 ID、类型和提交者类别（user/guest），不记录 `content` 和 `contact` 原文。

新增错误码：429 / 42902 留言提交超出每日上限。校验失败沿用 400 / 40001。已全仓核对，42902 未被本分支及同事分支使用。


## 13. 八字深度报告与 PDF 导出

把同一命盘的多个专题合成一份长报告。内容全部来自现有规则引擎，经 2.7 匿名化和 2.8 现代引文隐藏后输出，PDF 同样如此。不保存历史记录。三个接口都受 BAZI 板块开关控制，`includeSanming = true` 时还要求 SANMING 开启（见 7.6）。

### 13.1 请求

三个接口使用相同的请求体：

```json
{ "profileId": null, "birth": { }, "options": { }, "name": "林知远", "hideName": false, "targetYear": 2027, "decadeIndex": 4, "includeSanming": true }
```

| 字段 | 说明 |
|---|---|
| profileId / birth / options | 与 `POST /readings` 相同。`options.childrenSchool` 被忽略，子女章固定同时给出两派 |
| name | 可选，最多 32 字。为空时取档案名称；都没有则不显示。不会使用账号、昵称或手机号 |
| hideName | 默认 false。为 true 时报告中不出现姓名 |
| targetYear | 流年与调候流年，1900–2100，默认北京时间当前年 |
| decadeIndex | 大运步序（1 起），默认取 `targetYear` 所在大运，找不到时取第 1 步 |
| includeSanming | 是否并入《三命通会》专题增强，默认 false（前端沿用报告页的开关） |

### 13.2 接口

**`POST /readings/deep-report/preview`** 响应 `data`：

```json
{
  "title": "八字深度报告", "profileName": "林知远", "nameHidden": false,
  "targetYear": 2027, "decadeIndex": 4, "includeSanming": true, "ruleSetVersion": "2.1.0",
  "chart": { },
  "chapters": [ { "key": "children", "title": "子女", "parts": [ { "title": "《子平真诠》官煞派", "report": { } }, { "title": "《滴天髓》食伤派", "report": { } } ] } ],
  "disclaimer": "免责声明：……"
}
```

章节依次为 `overview` 总览、`pattern` 格局、`tiaohou` 穷通调候、`luck` 十年大运与流年（DECADE + YEAR）、`marriage`、`children`（官煞派 + 食伤派）、`career`、`wealth`、`migration`。QIONGTONG 板块关闭时省略 `tiaohou`。`report` 即 2.6 的 `Report`。格局章取 `OVERALL` 中 key 为 `pattern` 的分节，总览章保留其余分节和原摘要。隐藏姓名或无姓名时 `profileName` 为 null。

**`POST /readings/deep-report/quote`**：`{ enabled, cost, remaining, freeUntil, freeHours }`。不扣次。`freeUntil` 非空表示处于免重复扣次期。

**`POST /readings/deep-report/pdf`**：成功时是 1.1 包装约定的例外，直接返回 `application/pdf`，`Content-Disposition: attachment; filename="zhiwei-bazi-report-YYYYMMDD.pdf"`。失败时仍返回统一 JSON。

| 响应头 | 说明 |
|---|---|
| `X-Report-Charged` | 本次扣除的次数，免扣时为 0 |
| `X-Report-Free-Until` | 该报告免重复扣次的截止时间 |
| `X-Quota-Remaining` | 扣次后的余额，未扣次时不返回 |
| `X-Reading-Pass` | 该命盘的续看凭证 |

### 13.3 计费

- 预览：与 `POST /readings` 相同，携带同一命盘的有效 `X-Reading-Pass` 免扣，否则扣 1 次并签发凭证。
- 导出：每份扣 `report_pdf_cost` 次。**`X-Reading-Pass` 不免除导出费用**；付费导出（含免扣期内重复下载）后，响应会沿用或签发该命盘的续看凭证。
- 同一份报告自扣次起 24 小时内重复下载不扣次，余额为 0 也可下载，重复下载不顺延期限。
- 「同一份报告」= 同一调用者（口径同续看凭证：用户 / 游客设备 / 无设备标识时的游客 IP）+ 同一报告指纹。指纹由续看凭证的命盘指纹、出生地、`targetYear`、实际采用的 `decadeIndex`、`includeSanming`、`hideName` 和实际显示的姓名计算。
- 生成成功后才扣次，扣次与写入免扣记录在同一事务。参数错误、限流、超时、生成失败都不扣。
- 余额小于 `cost`：登录用户 403 / 40304，游客 403 / 40305。流水 `reason` 为 `READING`，`ref` 为 `report_pdf:<指纹前 16 位>`。
- `cost = 0` 或 `QUOTA_ENABLED=false` 时免费，且不产生免扣记录。

### 13.4 隐私、限流与错误

- PDF 含封面、目录、页码，每页页脚有免责提示。出生日期、出生地、起运信息只出现在命盘页。
- 姓名、出生地及 PDF 全部文字中的 11 位手机号替换为「（号码已隐藏）」。文件名和 PDF 元数据不含姓名。
- 服务端不保存 PDF，表 `report_pdf_grants`（迁移 `V20__report_pdf.sql`）只存摘要。

| HTTP / code | 场景 |
|---|---|
| 400 / 40001–40005 | 参数或出生信息无效 |
| 403 / 40301、404 / 40401 | 档案不属于本人或不存在 |
| 403 / 40304、40305 | 次数不足 |
| 403 / 40306 | BAZI 板块关闭，或附加三命时 SANMING 板块关闭 |
| 429 / 42901 | 超过并发或频率限制 |
| 504 / 50401 | 生成超时 |

预览与导出各用一份以下额度，分别计数（单实例内存），只有每调用者并发数由两者共用。免扣的重复请求最多占用该份额度全局每分钟次数的四分之三。另受 `/readings` 组的每 IP 限流约束：

| 环境变量 | 默认 | 说明 |
|---|---|---|
| `REPORT_PDF_USER_CONCURRENCY` | 1 | 每调用者同时生成数 |
| `REPORT_PDF_GLOBAL_CONCURRENCY` | 2 | 全局同时生成数，超出直接拒绝，不排队 |
| `REPORT_PDF_USER_PER_MIN` | 10 | 每调用者每分钟次数 |
| `REPORT_PDF_GUEST_IP_PER_MIN` | 30 | 游客每 IP 每分钟次数 |
| `REPORT_PDF_GLOBAL_PER_MIN` | 120 | 全局每分钟次数 |
| `REPORT_PDF_QUOTE_PER_MIN` | 30 | 每调用者每分钟查询费用次数 |
| `REPORT_PDF_TIMEOUT` | 30s | 生成超时 |

## 14. 迁移顺序

Flyway 使用默认配置，不开启 outOfOrder。本批迁移须整体发布：`V1__init.sql`、`V2__seed_birthplaces.sql`、`V3__register_phone_device.sql`、`V4__admin_and_site_config.sql`、`V5__security_hardening.sql`、`V6__quota_and_invites.sql`、`V7__guest_ip_daily.sql`、`V8__admin_backend.sql`、`V9__invite_pending_rewards.sql`、`V10__announcements.sql`、`V11__invite_pending_cap.sql`、`V20__report_pdf.sql`、`V40__retention.sql`、`V41__retention_hepan.sql`、`V50__feedback.sql`、`V51__security_hardening.sql`、`V52__fortune_record_caps.sql`、`V53__content_switches.sql`。

## 15. 安全加固（安全测试 7ffbef6）

- R-01：用户侧接口（`/api/v1/admin/` 以外）请求体上限 64 KB，超出返回 413 / 41301。`BirthInput` 的 `solarDate` 最长 10、`birthTime` 与各柱干支最长 8；`birthplace.code` 最长 12、`name` 最长 64；小六壬 `solarDate` 最长 16、`time` 最长 20。超长返回 400 / 40001。
- R-01：历史 `input` 只保存规范化后的输入。批量测算每条保存为单专项形式；携带有效续看凭证或凭 `chartId` 免扣查看同一内容时，复用已有历史并刷新 `createdAt`。输入超过 4 KB 或单条快照超过 1 MB 时不记录，不影响测算结果。
- R-03：新增累计邀请奖励上限 `inviteTotalCap`（默认 100）和状态 `TOTAL_LIMIT`。注册时统计待发数改用当前读。仍未接入人机校验。
- R-04：免扣查看的去重条件增加大运步序、是否含三命和流派。
- R-05：日志手机号脱敏实际生效。
- R-06：`GET /checkin` 的 `month` 与 `GET /admin/feedback` 的 `from`、`to` 超出 1900–2100 年返回 400 / 40001。
- R-07：深度报告预览与导出分开限额，见 13.4。
- R-08：同一所有者的相同收藏由唯一约束保证只有一条，并发重复提交返回同一条；游客数据并入账号时丢弃账号已有的相同收藏。

## 16. 测算记录上限（安全复测 8d072b7）

- S-01：免扣续看按凭证的命盘指纹加专题、目标年份、大运步序、是否含三命、流派去重，命中时返回库中已存的命盘与报告。真太阳时未生效（未开启、时辰不详或四柱输入）时，测算忽略出生地，入库的是去掉出生地后的输入。档案和偏好设置不受影响。
- S-01：测算记录（`fortune_records`）每个登录用户最多 2000 条、32 MB，每个游客最多 300 条、8 MB。超出上限时，免扣请求照常返回结果但不保存（`recordId` 为 null，`saved` 为 false）。付费请求（以及关闭次数限制时的请求）淘汰最旧的未收藏、未分享记录后保存；没有可淘汰的记录时同样只返回结果、不保存。游客记录并入账号时，超出账号上限的较旧游客记录不再转移。
- R-09 补充：路径中含分号（含 `%3B`、`%253B`）的请求一律返回 400 / 40001，查询串不受影响。

## 17. 内容显示控制

| Method | Path | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/v1/admin/content-switches` | 管理员 | `[{ key, name, description, hidden, count, modules: [{ module, name, count }], updatedAt, updatedBy }]` |
| PUT | `/api/v1/admin/content-switches/{key}` | 管理员 | `{ hidden }`，返回该项。缺少 `hidden` 返回 400 / 40001，未知 key 返回 404 / 40401。审计 `UPDATE_CONTENT`，详情如 `hidden=false->true`；值未变化时原样返回，不写审计 |

- 类别：`SHENSHA`、`CHILD_SHA`、`DEATH_DATE`、`FEMALE_NEGATIVE`、`KIN_HARM`、`GAMBLING_FINANCE`、`HEALTH`、`FETAL_SEX`、`MODERN_ANNOTATION`、`DISASTER`、`OTHER`。`hidden` 默认 false，即全部显示。一条可属多个类别，任一隐藏即不输出。
- 补录条目的 `ruleId` 以 `SUP-` 开头，不参与评分。八字与穷通报告可能在末尾多出 `key` 为 `supplement` 的分节；合盘可能多出 `SUPPLEMENT` 分区；六爻补录的 `category` 为 `supplement`，不计入每区 24 条上限；三命、梅花、测字、小六壬的补录并入原有列表。
- 现代批注与现代来源的补录只给改写稿，出处为「不知名著作」，`quote` 为 null。
- 修改立即生效，作用于之后新生成的测算结果、深度报告预览、PDF 和元数据接口。
- 小六壬 `FIRSTBORN`、`PREGNANCY` 与测字 `VISIT`、`CHILDBIRTH` 所属内容被隐藏时，从元数据选项中移除；直接请求在扣次前返回 403 / 40306，消息为「该占问事项暂未开放」。
- 免扣续看的去重键包含当前隐藏的类别集合。
- 已接受 U-01：U-01（旧记录、续看与分享中残留被隐藏的内容）已接受：当前库中几乎没有数据，上线前会整库清空，因此不对已保存的记录、历史、收藏和分享做读取时过滤。
