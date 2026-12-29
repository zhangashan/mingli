# 知微札记后台管理接口契约汇总（admin-web）

本文汇总独立后台 `admin-web/` 用到的全部管理接口，供项目经理转交后端。

- 前缀：`/api/v1`。后台接口实际路径为 `/api/v1/admin/**`。
- 响应统一包装：`{ "code": 0, "message": "ok", "data": ... }`。
- 鉴权：请求头 `Authorization: Bearer <accessToken>`；`/admin/**` 由后端校验登录且 `role === 'ADMIN'`。
- 时间格式：`YYYY-MM-DDTHH:mm:ss+08:00`。

状态说明：

| 状态 | 含义 |
|---|---|
| 已上线 | main（00cf4d1）后端已实现，admin-web 直接调用真实接口 |
| 待合入 | 由 `feature/quota-invite` 提供，尚未合入 main；以其最终契约为准 |
| 建议 | 后端尚无，admin-web 当前使用 mock（`VITE_ADMIN_MOCK`，默认开启），字段为前端建议 |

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

## 2. 次数与邀请（待合入，以 feature/quota-invite 最终契约为准）

| 状态 | 方法 | 路径 | 请求 | 响应 data（前端当前假定） |
|---|---|---|---|---|
| 待合入 | GET | `/admin/quota-config` | — | `{ initialFreeQuota, guestDailyQuota, inviteRewardQuota }`，默认 99 / 3 / 10 |
| 待合入 | PUT | `/admin/quota-config` | `{ initialFreeQuota, guestDailyQuota, inviteRewardQuota }` | 保存后的配置 |
| 待合入 | GET | `/admin/quotas` | query：`keyword?`、`page`、`size` | `Page<{ userId, username, nickname, remaining, totalGranted, totalUsed, inviteeCount, updatedAt }>` |
| 待合入 | GET | `/admin/users/{id}/quota` | — | `{ userId, remaining, totalGranted, totalUsed, updatedAt }` |
| 待合入 | POST | `/admin/users/{id}/quota/adjust` | `{ delta, reason }`，`delta` 非 0 整数，`reason` 必填 | 调整后的用户次数 |
| 待合入 | GET | `/admin/users/{id}/invites` | — | `{ userId, invitedBy: { userId, username, nickname, invitedAt } \| null, invitees: InviteRecord[], inviteeCount }` |
| 待合入 | GET | `/admin/invites` | query：`keyword?`、`page`、`size` | `Page<InviteRecord>` |

`InviteRecord = { id, inviter: { userId, username, nickname }, invitee: { userId, username, nickname }, rewardQuota, createdAt }`

注：上表列出 7 行，其中 `/admin/quota-config` 的 GET 与 PUT 计为同一个接口，合计 6 个。用户详情抽屉中的次数与邀请复用这些接口。

下文 `Page<T> = { list: T[], page, size, total }`，`page` 从 0 开始。若 quota-invite 最终采用其他分页结构，以其为准。

## 3. 用户详情扩展（建议）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 建议 | GET | `/admin/users/{id}/quota/ledger` | query：`page`、`size`，按时间倒序 | `Page<{ id, userId, change, balanceAfter, source, reason, operator, createdAt }>` |
| 建议 | GET | `/admin/users/{id}/cancellation` | — | `{ userId, cancelled, cancelledAt, reason, operator }` |
| 建议 | PUT | `/admin/users/{id}/cancellation` | `{ cancelled: boolean, reason }`，`reason` 必填 | 更新后的注销标记 |

- 流水 `source`：`REGISTER` 注册赠送 / `INVITE_REWARD` 邀请奖励 / `GIFT_CODE` 礼品码兑换 / `CONSUME` 测算消耗 / `ADMIN_ADJUST` 管理员调整。
- `operator`：管理员账号；系统行为为 `null`。
- 注销标记仅作运营记录，不删除用户数据，也不等同于封禁。

## 4. 联系作者微信二维码（建议）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 建议 | GET | `/admin/site-config/contact-qr` | — | `{ url: string \| null, updatedAt: string \| null }` |
| 建议 | POST | `/admin/site-config/contact-qr` | `multipart/form-data`，字段 `file`；PNG / JPG / WebP，≤ 2 MB | `{ url, updatedAt }` |
| 建议 | DELETE | `/admin/site-config/contact-qr` | — | `{ url: null, updatedAt }` |

## 5. 礼品码（建议）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 建议 | GET | `/admin/gift-codes` | query：`keyword?`、`type?`、`status?`、`page`、`size` | `Page<GiftCode>` |
| 建议 | POST | `/admin/gift-codes` | `{ type, code?, grantQuota, maxRedemptions, validFrom, validTo, remark?, quantity? }` | `GiftCode[]` |
| 建议 | POST | `/admin/gift-codes/{id}/disable` | — | 停用后的 `GiftCode` |
| 建议 | GET | `/admin/gift-codes/{id}/redemptions` | query：`page`、`size` | `Page<{ id, giftCodeId, code, userId, username, nickname, grantQuota, redeemedAt }>` |

- `GiftCode = { id, code, type, grantQuota, maxRedemptions, redeemedCount, validFrom, validTo, status, remark, createdBy, createdAt }`
- `type`：`UNIVERSAL` 通用（多人可兑，每人一次）/ `SINGLE` 一次性（总共一次）/ `MULTI` 多次（限定总次数，每人一次）。
- `maxRedemptions`：可兑换总次数；通用码不限时为 `null`；一次性固定为 1。
- `status`：`ACTIVE` / `DISABLED` / `EXPIRED` / `EXHAUSTED`。
- `code` 留空由后端生成；`quantity` 为一次生成数量（默认 1）。
- `validFrom` / `validTo` 为 `null` 表示不限制。

## 6. 数据报表（建议）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 建议 | GET | `/admin/reports/overview` | query：`from`、`to`（`YYYY-MM-DD`，含当天） | `ReportOverview` |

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

## 7. 功能开关（建议）

| 状态 | 方法 | 路径 | 请求 | 响应 data |
|---|---|---|---|---|
| 建议 | GET | `/admin/modules` | — | `ModuleSwitch[]` |
| 建议 | PUT | `/admin/modules/{key}` | `{ enabled: boolean }` | 更新后的 `ModuleSwitch` |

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

## 8. 公开读取（由后端和用户站实现）

以下为用户站读取的公开接口，不属于后台接口，由后端与用户站实现，admin-web 不调用：

| 状态 | 方法 | 路径 | 需要新增的响应字段 |
|---|---|---|---|
| 建议 | GET | `/site/public-config` | `modules: { BAZI: true, MEIHUA: true, QIONGTONG: true, LIUYAO: true, XIAOLIUREN: true, SANMING: true }`，表示各板块是否开启 |
| 建议 | GET | `/site/public-config` | `contactQrUrl: string \| null`，联系作者微信二维码地址 |

现有 `/site/public-config` 已返回 `announcementEnabled`、`announcementText`、`maintenanceMode`、`maintenanceMessage`、`registrationEnabled`，以上字段在此基础上追加。
