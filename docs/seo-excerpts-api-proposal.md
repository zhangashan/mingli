# 古籍导读「旧说摘录」按用户下发：数据文件与接口方案（提案）

状态：前端已按本方案实现；后端接口尚待 内容开放后端开发员 确认或调整。生效规则沿用 docs/content-user-grants-api.md。

背景：安全审计 SEC-05。古籍导读静态页中带受控类别的「旧说摘录」原先直接写在静态 HTML 里，只靠 JS/CSS 隐藏。现在构建时这些条目不写入静态 HTML，只留下空占位；登录用户由浏览器请求后端接口取回自己有权查看的条目再渲染。

## 1. 数据文件

路径：`backend/src/main/resources/seo/excerpts.json`

由用户站构建（`frontend` 下 `npm run build` 或 `npm run seo:build`，脚本 `frontend/seo/build.mjs`）自动生成，UTF-8 无 BOM。来源与静态页相同：`frontend/seo/data/classics.json` 的 supplement（6 部古籍，20 条）和 `frontend/seo/content/ziwei.json` 的 excerpts（`/books/ziweidoushuquanshu/`，15 条）。后台 `admin-web/src/api/seoExcerpts.ts` 也读取这一文件做统计。

构建环境变量 `SEO_HIDE_CONTENT` 若预先去掉某些类别，这些条目同样不会写入本文件。

结构：

```json
{
  "version": 1,
  "generatedBy": "frontend/seo/build.mjs",
  "categories": ["SHENSHA", "CHILD_SHA"],
  "pages": [
    {
      "page": "/books/yuanhaiziping/",
      "book": "渊海子平",
      "excerpts": [
        { "id": "yuanhaiziping-0", "title": "日德", "text": "……", "categories": ["SHENSHA"] }
      ]
    }
  ]
}
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| version | number | 文件格式版本，当前为 1 |
| generatedBy | string | 生成脚本，仅说明用途 |
| categories | string[] | 文件中实际出现过的类别键（去重），仅供参考 |
| pages | array | 带「旧说摘录」区块的导读页，按页面生成顺序 |
| pages[].page | string | 页面路径，以 `/` 开头和结尾，例如 `/books/ziweidoushuquanshu/` |
| pages[].book | string | 书名，例如 `渊海子平`、`紫微斗数全书` |
| pages[].excerpts | array | 该页全部旧说摘录，按页面中的顺序，包含不带类别的条目 |
| excerpts[].id | string | 占位编号：页面路径最后一段 + `-` + 该条目在本页摘录中的序号（从 0 开始，含不带类别的条目）。例如 `ziweidoushuquanshu-6`。静态页占位的 `data-excerpt-id` 与之一致 |
| excerpts[].title | string | 摘录标题 |
| excerpts[].text | string | 摘录正文 |
| excerpts[].categories | string[] | 内容类别键。空数组表示不受内容开关控制，这类条目已静态输出在页面中 |

类别键沿用现有 11 个：SHENSHA、CHILD_SHA、DEATH_DATE、FEMALE_NEGATIVE、KIN_HARM、GAMBLING_FINANCE、HEALTH、FETAL_SEX、MODERN_ANNOTATION、DISASTER、OTHER。

## 2. 接口

`GET /api/v1/site/seo-excerpts?page=<页面路径>`

- `page`：必填，导读页路径，例如 `/books/yuanhaiziping/`。前端使用 `encodeURIComponent(location.pathname)`，并把 `index.html` 结尾和缺失的末尾 `/` 规范化掉。后端建议：URL 解码后去掉首尾空白；若以 `index.html` 结尾则去掉；若不以 `/` 结尾则补上。
- 登录态：可选的 `Authorization: Bearer <用户 JWT>`。前端只在本地有用户令牌时才请求，并带上该头。
- 不要求登录。匿名、仅游客令牌 `X-Guest-Token`、登录态无效或过期：按匿名处理，不返回 401。

响应沿用统一包装 `{ "code": 0, "message": "ok", "data": ... }`：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "page": "/books/ziweidoushuquanshu/",
    "loggedIn": true,
    "excerpts": [
      { "id": "ziweidoushuquanshu-6", "title": "兄弟宫口舌", "text": "在兄弟则骨肉相残，手足相欺。", "categories": ["KIN_HARM"] }
    ]
  }
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| data.page | string | 规范化后的页面路径 |
| data.loggedIn | boolean | 是否识别为有效的用户登录态 |
| data.excerpts | array | 当前访问者有权查看的**带类别**摘录，按页面中的顺序 |
| data.excerpts[].id | string | 与数据文件及静态页占位 `data-excerpt-id` 一致 |
| data.excerpts[].title | string | 标题，前端写入占位 `dt` |
| data.excerpts[].text | string | 正文，前端写入占位 `dd` |
| data.excerpts[].categories | string[] | 该条目的类别键 |

过滤规则：

- 只返回 `categories` 非空的条目。不带类别的条目已经在静态 HTML 中，不要返回，否则页面会重复显示（前端只填 `data-excerpt-slot` 占位，不会重复插入，但返回它们没有意义）。
- 一条带类别的摘录返回，当且仅当它的**每一个**类别都不在当前访问者的有效隐藏集合中（有效隐藏集合 = 全局隐藏 ∪ 该用户未开放的类别；匿名时 = 全部类别）。任一类被隐藏即不返回。
- 匿名访问者：`excerpts` 为 `[]`。
- `page` 不在数据文件中：返回 200，`excerpts` 为 `[]`。
- `page` 缺失或为空：400。
- 响应头建议 `Cache-Control: no-store`，并 `Vary: Authorization`，避免共享缓存把某用户可见的摘录返回给其他人。

前端行为（`frontend/public/seo-content-switches.js`）：

- 本地没有用户令牌：不请求，占位保持为空并隐藏。
- 有令牌：请求本接口；成功且 `data.excerpts` 为数组时，按 `id` 用 `textContent` 填入占位并显示；失败、超时（8 秒）、非 2xx 或响应无效时清空并隐藏占位。
- 页面重新获得焦点、从前进/后退缓存恢复、其他标签页登录状态变化时重新请求；重新请求前先清空占位。
- 前端只信任接口返回的条目，不再在浏览器端按类别二次过滤。

## 3. 静态页占位

带类别的条目在静态 HTML 中输出为：

```html
<dt data-excerpt-slot="" data-excerpt-id="ziweidoushuquanshu-6"></dt><dd data-excerpt-slot="" data-excerpt-id="ziweidoushuquanshu-6"></dd>
```

不含标题、正文和类别键。不带类别的条目照常输出标题与正文。构建自检会确认带类别条目的标题和正文不出现在 dist 的任何 html/js/json/xml/txt/css 文件中。
