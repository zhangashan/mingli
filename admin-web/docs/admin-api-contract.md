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
| 已上线 | GET | `/admin/quota-config` | — | `{ initialQuota, guestDailyQuota, guestIpDailyQuota, inviteReward }`，默认 99 / 3 / 30 / 10 |
| 已上线 | PUT | `/admin/quota-config` | 同上，可只传部分字段；写审计 `UPDATE_QUOTA_CONFIG` | 保存后的配置 |
| 已上线 | GET | `/admin/quotas` | query：`keyword?`（用户名、昵称、手机号、邀请码）、`page`、`size` | `{ items: AdminUserQuota[], total, page, size }` |
| 已上线 | GET | `/admin/users/{id}/quota` | — | `{ user: AdminUserQuota, rewardsEarned, inviter: AdminInvite \| null, ledger: AdminLedgerEntry[] }`，`ledger` 为最近 50 条 |
| 已上线 | POST | `/admin/users/{id}/quota/adjust` | `{ delta, reason }`：`delta` 为 ±100000 内非零整数，`reason` 必填且不超过 200 字，调整后不得为负；写审计 `ADJUST_QUOTA` | 调整后的用户详情（同 GET `/admin/users/{id}/quota`） |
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

## 9. 与此前建议契约的差异（以 7bba143 真实契约为准）

- 新增后台列表（礼品码、兑换记录、流水分页）返回 `{ list, items, page, size, total }`，`list` 与 `items` 内容相同；既有后台接口（用户、分享、次数列表、邀请）仍只返回 `{ items, total, page, size }`。admin-web 统一优先读 `list`，没有 `list` 时读 `items`。
- 流水分页字段为 `change`、`source`、`reason`（中文说明）、`operator`（管理员用户名），没有建议中的 `operatorId`、`note`。`source` 取值与建议一致。
- `/admin/quotas` 与用户详情中的 `user` 包含 `status`、`createdAt`。
- 礼品码、二维码、注销、板块开关、报表的路径与字段与建议契约一致。二维码返回的 `url` 形如 `/api/v1/site/contact-qr?v=<版本>`；公开读取未上传时返回 404 / 40401。
- 新增错误码：40007 礼品码无效或不可用；40306 板块已关闭；40307 账号已注销。
- 注销标记会使该账号无法登录（403 / 40307），取消标记后恢复。
