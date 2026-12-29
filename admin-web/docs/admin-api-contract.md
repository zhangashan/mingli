# 知微札记后台管理接口契约汇总（admin-web）

本文汇总独立后台 `admin-web/` 用到的全部管理接口。后端 `feature/admin-backend`（7bba143，基于 ea90d2c）已实现全部接口，admin-web 已全部改为调用真实接口，mock 层已删除。

- 前缀：`/api/v1`。后台接口实际路径为 `/api/v1/admin/**`。
- 响应统一包装：`{ "code": 0, "message": "ok", "data": ... }`。
- 鉴权：请求头 `Authorization: Bearer <accessToken>`；`/admin/**` 由后端校验登录且 `role === 'ADMIN'`。
- 时间格式：`YYYY-MM-DDTHH:mm:ss+08:00`。

> 依据说明：以 7bba143 中的 `docs/api-contract.md` 第 6、7 节真实契约为准。此前的建议契约（含 `admin-api-proposal.md`）与真实契约不一致时，以真实契约为准，差异见第 9 节。

状态说明：

| 状态 | 含义 |
|---|---|
| 已上线 | 后端已实现，admin-web 直接调用真实接口 |
| 已上线（quota-invite） | 由 `feature/quota-invite` 提供，已合入 main（ea90d2c），按 `docs/api-contract.md` 第 6 节实现 |

## 0. 登录与当前用户（已上线）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | POST | `/auth/login` | `{ username, password }` | `{ accessToken, expiresAt, user: { id, username, nickname, role, status } }` |
| 已上线 | POST | `/auth/logout` | — | `null` |
| 已上线 | GET | `/users/me` | — | `{ id, username, nickname, role, status, ... }`，后台据此判断 `role === 'ADMIN'` |

## 1. 已上线的 8 个管理接口

| 状态 | 方法 | 路径 | 请求 | 响应 data | 用途 |
|---|---|---|---|---|---|
| 已上线 | GET | `/admin/stats/overview` | — | `{ totalUsers, todayUsers, disabledUsers, totalReadings, todayReadings, totalShares, topicBreakdown[], dailyTrend[] }` | 流量看板 |
| 已上线 | GET | `/admin/users` | query：`keyword?`、`status?`（`ACTIVE`/`DISABLED`）、`page`（从 0 开始）、`size` | `{ items: AdminUser[], total, page, size }` | 用户列表 |
| 已上线 | POST | `/admin/users/{id}/reset-password` | `{ newPassword }` | `null` | 重置密码 |
| 已上线 | POST | `/admin/users/{id}/unbind-device` | — | `null` | 解绑注册设备 |
| 已上线 | POST | `/admin/users/{id}/status` | `{ status }`（`ACTIVE`/`DISABLED`） | 更新后的状态 | 封禁 / 解封 |
| 已上线 | GET | `/admin/shares` | query：`page`、`size` | `{ items: AdminShare[], total, page, size }` | 公开分享列表 |
| 已上线 | DELETE | `/admin/shares/{shareToken}` | — | `null` | 下架分享 |
| 已上线 | GET | `/admin/site-config` | — | `{ announcementEnabled, announcementText, maintenanceMode, maintenanceMessage, registrationEnabled }` | 读取公告配置 |
| 已上线 | PUT | `/admin/site-config` | 同上，字段为 null 表示不修改 | 保存后的配置 | 保存公告配置 |

`AdminUser = { id, username, nickname, phone, role, status, registerDeviceId, createdAt, readingCount }`
`AdminShare = { shareToken, readingId, topic, topicName, ownerUsername, birthVisible, createdAt }`

注：站点配置的 GET 与 PUT 计为同一个接口，合计 8 个。

## 2. 次数与邀请（已上线，quota-invite 已合入 main ea90d2c）

依据 `docs/api-contract.md` 第 6.4 节。均需 ADMIN；分页从 0 开始，返回 `{ items, total, page, size }`。admin-web 已接真实接口，不再使用 mock。

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | GET | `/admin/quota-config` | — | `{ initialQuota, guestDailyQuota, guestIpDailyQuota, inviteReward, inviteDailyCap, invitePendingCap, reportPdfCost, inviteTotalCap }`，默认 99 / 3 / 30 / 10 / 5 / 30 / 1 / 100；`reportPdfCost`（导出一份八字深度报告 PDF 消耗的次数，默认 1，0–1000，0 表示免费，见 `docs/api-contract.md` 6.4 / 6.5）；`inviteDailyCap` 为邀请人每日奖励上限，0–1000，0 表示暂停发放；`invitePendingCap`（2d41a5d 新增）为每个邀请人累计可顺延的待发放奖励（`PENDING` + `DAILY_CAP`）上限，默认 30，0–10000，达到后新邀请记为 `PENDING_LIMIT` |
| 已上线 | PUT | `/admin/quota-config` | 同上，可只传部分字段；`inviteDailyCap` 须为 0–1000 的整数；`invitePendingCap` 须为 0–10000 的整数；`inviteTotalCap` 须为 0–100000 的整数；`reportPdfCost` 须为 0–1000 的整数；写审计 `UPDATE_QUOTA_CONFIG` | 保存后的配置 |
| 已上线 | GET | `/admin/quotas` | query：`keyword?`（用户名、昵称、手机号、邀请码）、`page`、`size` | `{ items: AdminUserQuota[], total, page, size }` |
| 已上线 | GET | `/admin/users/{id}/quota` | — | `{ user: AdminUserQuota, rewardsEarned, inviter: AdminInvite \| null, ledger: AdminLedgerEntry[] }`，`ledger` 为最近 50 条 |
| 已上线 | POST | `/admin/users/{id}/quota/adjust` | `{ delta, reason, requestId? }`：`delta` 为 ±100000 内非零整数，`reason` 必填且不超过 200 字，调整后不得为负；写审计 `ADJUST_QUOTA` | 调整后的用户详情（同 GET `/admin/users/{id}/quota`） |
| 已上线 | GET | `/admin/users/{id}/invites` | query：`keyword?`、`page`、`size` | `{ items: AdminInvite[], total, page, size }`，该用户邀请的人，含注册时间与发放结果 |
| 已上线 | GET | `/admin/invites` | query：`keyword?`、`page`、`size` | `{ items: AdminInvite[], total, page, size }`，全站邀请关系 |

```ts
AdminUserQuota = { userId, username, nickname, phone, role, status, remaining, inviteCode, invitedCount, invitedBy: UserRef | null, createdAt }
UserRef = { userId, username, nickname }
AdminInvite = { id, inviter: UserRef, invitee: UserRef, inviteCode, status, statusText, reward, registeredAt }
AdminLedgerEntry = { id, delta, balanceAfter, reason, reasonText, ref, note, operatorId, createdAt }
// reason: INITIAL_GRANT / READING / INVITE_REWARD / ADMIN_ADJUST
```

与第二步推测契约的差异：
- 配置字段名是 `initialQuota`、`inviteReward`，不是推测的 `initialFreeQuota`、`inviteRewardQuota`；新增 `guestIpDailyQuota`（游客每 IP 每日次数，默认 30）。
- 分页响应是 `{ items, total, page, size }`，不是推测的 `{ list, page, size, total }`。
- `GET /admin/users/{id}/quota` 返回的是详情 `{ user, rewardsEarned, inviter, ledger }`，不是单独的次数账户；没有 `totalGranted`、`totalUsed`、`updatedAt`。
- `POST .../quota/adjust` 返回调整后的用户详情。

### f33d717 安全修复后的调整规则（第 6.4 节）

- 请求体 `{ delta, reason, requestId? }`。`requestId` 为 8–64 位，可包含字母、数字、下划线和连字符（2d41a5d 契约已统一此写法，首尾空白会去掉，不符合时返回 400 / 40001；`crypto.randomUUID()` 生成的 UUID 符合要求）；同一管理员重复提交同一 `requestId` 不会重复入账，直接返回当前余额。不带 `requestId` 时，10 秒内相同的调整视为重复。
- admin-web 在每次打开「确认调整次数」对话框时用 `crypto.randomUUID()` 生成 requestId；提交失败后，若用户、调整值和原因都没变，重试沿用同一个 requestId；成功后重新生成。提交期间禁用按钮，防止重复点击。
- 管理员不能调整自己账号的次数，f33d717 时后端返回 400 / 40001；2d41a5d 起改为专用错误码 403 / 40309（`QUOTA_SELF_ADJUST`），message「不能调整自己账号的次数」。admin-web 在前端先拦截并提示，后端错误只按错误码 40309 判断，不再按消息文字匹配。
- 409 / 40904 在 f33d717 契约第 8 节中的含义是「命盘档案数量已达上限」（`POST /profiles` 超过 200 条），不是重复请求或冲突；重复的调整请求由后端按 requestId 幂等处理并返回 200。admin-web 仍对 40904 做兜底：提示「操作冲突：…，已刷新数据」并重新加载用户详情。
- `GET /admin/users/{id}/invites` 是分页的「该用户邀请的人」列表，不包含「被谁邀请」；「被谁邀请」来自详情中的 `inviter` 或列表项的 `invitedBy`。
- 邀请记录字段为 `reward`、`registeredAt`，并带 `inviteCode`、`status`、`statusText`。
- 后台流水分页接口 `GET /admin/users/{id}/quota/ledger` 已上线，见第 3 节。

## 3. 用户详情扩展（已上线）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | GET | `/admin/users/{id}/cancellation` | — | `{ userId, cancelled, cancelledAt, reason, operator }` |
| 已上线 | PUT | `/admin/users/{id}/cancellation` | `{ cancelled: boolean, reason }`，`reason` 必填 | 更新后的注销标记 |

- 次数流水：`GET /admin/users/{id}/quota/ledger?page=&size=`（7.7），page 从 0 开始，返回 `{ list, items, total, page, size }`。列表项 `{ id, userId, change, balanceAfter, source, reason, operator, createdAt }`；`source` 为 `REGISTER` / `CONSUME` / `INVITE_REWARD` / `GIFT_CODE` / `ADMIN_ADJUST`；`reason` 为中文说明（后台调整时附备注）；`operator` 为管理员用户名，系统行为 null。admin-web 用户详情的流水改为该分页接口，不再使用详情里最近 50 条。
- 注销标记仅作运营记录。proposal 中用户自助注销为 `POST /api/v1/users/me/cancel { password, reason? }`，会标记 `users.cancelled`、吊销 token、不删除数据；后台注销标记接口可与之共用同一标记字段，由后端确定。

## 4. 联系作者微信二维码（已上线）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | GET | `/admin/site-config/contact-qr` | — | `{ url: string \| null, updatedAt: string \| null }` |
| 已上线 | POST | `/admin/site-config/contact-qr` | `multipart/form-data`，字段 `file`；PNG / JPG / WebP，≤ 2 MB | `{ url, updatedAt }` |
| 已上线 | DELETE | `/admin/site-config/contact-qr` | — | `{ url: null, updatedAt }` |

## 5. 礼品码（已上线）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | GET | `/admin/gift-codes` | query：`keyword?`、`type?`、`status?`、`page`、`size` | `Page<GiftCode>` |
| 已上线 | POST | `/admin/gift-codes` | `{ type, code?, grantQuota, maxRedemptions, validFrom, validTo, remark?, quantity? }` | `GiftCode[]` |
| 已上线 | POST | `/admin/gift-codes/{id}/disable` | — | 停用后的 `GiftCode` |
| 已上线 | GET | `/admin/gift-codes/{id}/redemptions` | query：`page`、`size` | `Page<{ id, giftCodeId, code, userId, username, nickname, grantQuota, redeemedAt }>` |

- `GiftCode = { id, code, type, grantQuota, maxRedemptions, redeemedCount, validFrom, validTo, status, remark, createdBy, createdAt }`
- `type`：`UNIVERSAL` 通用（多人可兑，每人一次）/ `SINGLE` 一次性（总共一次）/ `MULTI` 多次（限定总次数，每人一次）。
- `maxRedemptions`：可兑换总次数；通用码不限时为 `null`；一次性固定为 1。
- `status`：`ACTIVE` / `DISABLED` / `EXPIRED` / `EXHAUSTED`。
- `code` 留空由后端生成；`quantity` 为一次生成数量（默认 1）。
- `validFrom` / `validTo` 为 `null` 表示不限制。

## 6. 数据报表（已上线）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | GET | `/admin/reports/overview` | query：`from`、`to`（`YYYY-MM-DD`，含当天） | `ReportOverview` |

```ts
ReportOverview = {
  from: string
  to: string
  registrations: { total: number; daily: { date: string; count: number }[] }
  readings: { total: number; byModule: { module: string; moduleName: string; count: number }[]; daily: { date: string; count: number }[] }
  inviteConversion: { registrations: number; invitedRegistrations: number; inviters: number; conversionRate: number } // 0–1
  retention: {
    summary: { nextDay: number | null; day7: number | null; day30: number | null }  // 0–1
    cohorts: { date: string; cohortSize: number; nextDay: number | null; day7: number | null; day30: number | null }[]
  }
  giftRedemptions: { total: number; quotaGranted: number; daily: { date: string; count: number }[] }
}
```

## 7. 功能开关（已上线）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 已上线 | GET | `/admin/modules` | — | `ModuleSwitch[]` |
| 已上线 | PUT | `/admin/modules/{key}` | `{ enabled: boolean }` | 更新后的 `ModuleSwitch` |

```ts
type ModuleKey = 'BAZI' | 'MEIHUA' | 'QIONGTONG' | 'LIUYAO' | 'XIAOLIUREN' | 'SANMING'
interface ModuleSwitch {
  key: ModuleKey
  name: string            // 八字排盘 / 梅花易数 / 穷通调候 / 六爻纳甲 / 小六壬起课 / 《三命通会》
  enabled: boolean
  updatedAt: string | null
  updatedBy: string | null // 更新人（管理员账号）
}
```

- 默认全部 `enabled = true`。
- 板块关闭后，用户站对应板块不可用；后端应对已关闭板块的用户站接口返回明确错误。
- `key` 不在枚举内时建议返回 400 / 40001。

- proposal 补充：板块关闭后，其测算 / 参考 / meta 接口返回 403 与专用错误码（如 40306 `MODULE_DISABLED`），不扣次数；穷通调候、三命通会按 topic 判断。用户站按 `modules` 隐藏首页卡片、导航，路由守卫拦截直达 URL 并显示「该功能暂未开放」。

## 8. 公开读取（由后端和用户站实现）

以下为用户站读取的公开接口，不属于后台接口，由后端与用户站实现，admin-web 不调用：

| 状态 | 方法 | 路径 | 需要新增的响应字段 |
|---|---|---|---|
| 已上线 | GET | `/site/public-config` | `modules: { BAZI: true, MEIHUA: true, QIONGTONG: true, LIUYAO: true, XIAOLIUREN: true, SANMING: true }`，表示各板块是否开启 |
| 已上线 | GET | `/site/public-config` | `contactQrUrl: string \| null`，联系作者微信二维码地址 |

现有 `/site/public-config` 已返回 `announcementEnabled`、`announcementText`、`maintenanceMode`、`maintenanceMessage`、`registrationEnabled`，以上字段在此基础上追加。

proposal 补充：
- 二维码图片上传后存到服务器目录（配置 `UPLOAD_DIR`），只允许 PNG / JPG / WebP 且 ≤ 2 MB，重新编码去除 EXIF，文件名随机；公开读取为 `GET /api/v1/site/contact-qr`。
- 用户站礼品码兑换：`POST /api/v1/gift-codes/redeem { code }` → `{ grantQuota, remaining }`，成功写流水（`GIFT_CODE`）。

## 9. 与此前建议契约的差异（以 f33d717 真实契约为准）

- 新增后台列表（礼品码、兑换记录、流水分页）返回 `{ list, items, page, size, total }`，`list` 与 `items` 内容相同；既有后台接口（用户、分享、次数列表、邀请）仍只返回 `{ items, total, page, size }`。admin-web 统一优先读 `list`，没有 `list` 时读 `items`。
- 流水分页字段为 `change`、`source`、`reason`（中文说明）、`operator`（管理员用户名），没有建议中的 `operatorId`、`note`。`source` 取值与建议一致。
- `/admin/quotas` 与用户详情中的 `user` 包含 `status`、`createdAt`。
- 礼品码、二维码、注销、板块开关、报表的路径与字段与建议契约一致。二维码返回的 `url` 形如 `/api/v1/site/contact-qr?v=<版本>`；公开读取未上传时返回 404 / 40401。
- 新增错误码：40007 礼品码无效或不可用；40306 板块已关闭；40307 账号已注销。
- 注销标记会使该账号无法登录（403 / 40307），取消标记后恢复。

### f33d717 邀请状态

`GET /admin/invites` 与 `GET /admin/users/{id}/invites` 的 `status` / `statusText`：

| status | 含义 | admin-web 标签颜色 |
|---|---|---|
| `PENDING` | 待发放：等待被邀请人首次测算 | warning |
| `DAILY_CAP` | 待发放：邀请人当日奖励次数已达上限，次日再结算 | warning |
| `REWARDED` | 已发放 | success |
| `IP_LIMIT` | 不发放：同一网络当天使用该邀请码注册的账号过多 | danger |
| `INVITEE_INACTIVE` | 不发放：被邀请人账号已注销或被禁用 | danger |
| `PENDING_LIMIT` | 不发放：邀请人待发放的邀请奖励已达累计上限（2d41a5d 新增） | danger |
| `TOTAL_LIMIT` | 不发放：邀请人累计获得的邀请奖励已达上限 | danger |
| `INVITER_INACTIVE` | 不发放：邀请人账号已注销或被禁用（2d41a5d 新增） | info（灰色） |
| 其他（`SELF_INVITE`、`SAME_DEVICE`、`DUPLICATE_DEVICE`、`DUPLICATE_PHONE`、`BALANCE_LIMIT`） | 沿用后端文案 | info |

标签文字优先使用后端返回的 `statusText`。

## 10. 网站公告（多条）（已上线，后端 7d24573 契约第 9 节）

前缀 `/api/v1`，全部要求 ADMIN。分页从 0 开始，返回 `{ list, items, total, page, size }`，admin-web 读取 `list`。

| 状态 | 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|---|
| 已上线 | GET | `/admin/announcements` | query：`keyword?`（匹配标题和内容）、`type?`、`status?`、`page`、`size`；按置顶、更新时间倒序 | `{ list, items, total, page, size }` |
| 已上线 | POST | `/admin/announcements` | `{ title, content, type?, pinned?, startAt?, endAt? }` | 新建的公告，状态为 DRAFT |
| 已上线 | PUT | `/admin/announcements/{id}` | 同上；字段为 null 表示不修改，`startAt` / `endAt` 传空字符串表示清除；不改变状态 | 修改后的公告 |
| 已上线 | POST | `/admin/announcements/{id}/publish` | — | DRAFT 或 OFFLINE → PUBLISHED；已发布时幂等 |
| 已上线 | POST | `/admin/announcements/{id}/offline` | — | PUBLISHED → OFFLINE；已下线时幂等；DRAFT 返回 409 / 40906 |
| 已上线 | DELETE | `/admin/announcements/{id}` | — | 只能删除 DRAFT；PUBLISHED 或 OFFLINE 返回 409 / 40905 |

字段：

| 字段 | 说明 |
|---|---|
| `id` | 公告 ID |
| `title` | 必填，最多 60 字 |
| `content` | 纯文本，必填，最多 5000 字 |
| `type` | `NORMAL` 普通 / `IMPORTANT` 重要 / `MAINTENANCE` 维护，默认 `NORMAL` |
| `pinned` | 是否置顶，默认 false |
| `status` | `DRAFT` 草稿 / `PUBLISHED` 已发布 / `OFFLINE` 已下线 |
| `startAt`、`endAt` | 可空；同时填写时 `endAt` 必须晚于 `startAt`；响应为北京时间 ISO 格式（如 `2026-12-30T00:00:00+08:00`） |
| `createdBy` | 创建的管理员 ID，迁移生成的旧公告为 null |
| `createdAt`、`updatedAt`、`publishedAt` | 时间戳，北京时间 ISO 格式；未发布时 `publishedAt` 为 null |

「字」按 Unicode 字符（code point）计数。内容中的换行统一为 `\n`；其他控制字符、零宽字符、BOM、双向控制符返回 400 / 40001。内容按纯文本保存和返回，后端不做 HTML 转义，前端必须按文本渲染，禁止 `v-html` / `innerHTML`。

| HTTP | code | 说明 | admin-web 提示 |
|---|---|---|---|
| 400 | 40001 | 参数无效，包括内容含有不允许的控制字符或不可见字符、超出长度、时间顺序错误 | 非法字符时提示「内容含有非法字符（控制字符或不可见字符），请删除后重试」并附后端原因；其他情况显示后端原因 |
| 409 | 40905 | 只能删除草稿状态的公告 | 「只能删除草稿状态的公告，已发布或已下线的公告请保留记录」 |
| 409 | 40906 | 当前公告状态不允许该操作（草稿下线） | 「草稿尚未发布，不能下线」 |

页面 `/announcements`：按钮按状态启用——发布仅 DRAFT / OFFLINE，下线仅 PUBLISHED，删除仅 DRAFT。`/content` 页去掉旧的单条公告开关和文案，改为跳转 `/announcements` 的提示；保存站点配置时不再提交 `announcementEnabled` / `announcementText`（后端对未传字段保持原值），维护模式和开放注册不变。旧字段在 `GET /site/public-config` 中继续返回，兼容一个版本。

## 11. 留言反馈（已上线，`docs/api-contract.md` 第 12 节）

前缀 `/api/v1`，后台接口需 ADMIN。用户站提交接口 `POST /feedback`，请求 `{ type, content, contact? }`。

| 状态 | 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|---|
| 已上线 | GET | `/admin/feedback` | query：`status?`（`NEW` / `HANDLED`）、`type?`（`SUGGESTION` / `BUG` / `OTHER`）、`keyword?`（匹配内容、联系方式、用户名，最长 64 字符）、`from?`、`to?`（`YYYY-MM-DD` 或 ISO 日期时间，按北京时间，日期含当天）、`page`（从 0 开始）、`size`（默认 20，最大 100） | `{ list, items, total, page, size }`，前端读 `list` |
| 已上线 | GET | `/admin/feedback/{id}` | — | 单条详情；不存在返回 404 / 40401 |
| 已上线 | PUT | `/admin/feedback/{id}` | `{ status?, adminNote? }`；改为 `HANDLED` 时写入处理人和处理时间，改回 `NEW` 时清空；`adminNote` 传空串表示清空，最多 1000 字 | 修改后的留言 |

字段：`id`、`userId`（游客为 null）、`submitter`（登录用户为用户名，游客为「游客」+ 脱敏设备号，前 3 位 + `***` + 后 3 位）、`type`、`content`、`contact`、`status`、`adminNote`、`handledBy`、`handledByName`、`handledAt`、`ip`、`createdAt`。

未处理数角标：契约没有单独的 count 接口，前端用 `GET /admin/feedback?status=NEW&size=1` 取 `total`。

提交超限返回 429 / 42902；校验失败返回 400 / 40001。

与最初需求的差异：备注字段是驼峰 `adminNote`，不是 `admin_note`；用户信息由后端合并为 `submitter`，前端直接显示，不再自行脱敏设备号；备注上限按契约为 1000 字，不是最初的 500 字。mock 开关 `VITE_FEEDBACK_MOCK` 和 mock 层已删除。

## 12. 签到配置（已上线，`docs/api-contract.md` 11.6）

需 ADMIN。放在站点配置页（`/site-config`）底部单独一块。

| 状态 | 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|---|
| 已上线 | GET | `/admin/checkin-config` | — | `{ checkinReward, checkinEnabled }`，默认 `1`、`true` |
| 已上线 | PUT | `/admin/checkin-config` | 可只传部分字段；`checkinReward` 为 0–1000 的整数 | 保存后的配置 |

错误码：参数无效 400 / 40001。用户端签到：`GET /checkin` 返回 `{ enabled, reward, ... }`，`POST /checkin` 返回 `{ date, reward, streak, remaining }`；今日已签到 409 / 40907，签到关闭 403 / 40308。

没有该接口的后端（如 2d41a5d）GET 返回 404 / 40401。前端对此不弹错误提示，卡片显示「需留存功能后端合并后生效」，展示默认值并禁用表单。

## 13. 安全复测修复适配（已上线，后端 2d41a5d 契约第 10 节）

- quota-config 新增 `invitePendingCap`：默认 30，范围 0–10000，迁移 `V11__invite_pending_cap.sql`。次数配置页新增「待发放邀请奖励累计上限」，前端校验 0–10000 的整数。
- 邀请状态新增 `PENDING_LIMIT`（红色）和 `INVITER_INACTIVE`（灰色），`/quota` 邀请列表和用户详情的邀请列表共用同一套标签，文字优先使用 `statusText`。
- quota-config 新增 `inviteTotalCap`（累计邀请奖励上限）：默认 100，范围 0–100000，迁移 V51；达到后邀请状态为 `TOTAL_LIMIT`（红色）。
- 管理员调整自己账号的次数返回 403 / 40309。
- 调次 `requestId` 为 8–64 位字母、数字、下划线或连字符。
- 2d41a5d 仍没有 `reportPdfCost` 和 `/admin/checkin-config`（后者返回 404）。
