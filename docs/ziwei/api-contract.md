# 紫微斗数前后端接口契约（API Contract）

- 模块：`ziwei`（紫微斗数）
- 基础路径：`/api/v1/ziwei`
- 响应包装：统一使用后端既有 `ApiResponse<T>`（`{ code: 0, message: "ok", data: T }`）
- 鉴权方式：公开无状态接口（支持游客与已登录用户，携带 JWT 或 `X-Device-Id` 均可）
- 内容显示控制：`/reading` 输出已接入后台 `/admin/content-switches` 内容隐藏开关与 `ContentDetails` 详情登记；被隐藏类别的规则断语会自动从 `sections` 与 `conclusions` 中过滤并同步更新计数。

---

## 1. 获取模块元数据

`GET /api/v1/ziwei/meta`

返回紫微斗数十二宫次序、十四主星、常用辅煞星、默认生年四化表、默认口径配置及可切换项、可用专题列表、当前已加载规则总数。

### 响应示例（`data`）

```json
{
  "module": "ziwei",
  "ruleSetVersion": "0.1.0",
  "ruleCount": 374,
  "palaceOrder": ["命宫", "兄弟宫", "夫妻宫", "子女宫", "财帛宫", "疾厄宫", "迁移宫", "交友宫", "官禄宫", "田宅宫", "福德宫", "父母宫"],
  "mainStars": ["紫微", "天机", "太阳", "武曲", "天同", "廉贞", "天府", "太阴", "贪狼", "巨门", "天相", "天梁", "七杀", "破军"],
  "auxStars": ["左辅", "右弼", "文昌", "文曲", "天魁", "天钺", "禄存", "天马"],
  "shaStars": ["擎羊", "陀罗", "火星", "铃星", "地空", "地劫"],
  "topics": [
    { "code": "OVERALL", "label": "综合命格" },
    { "code": "PERSONALITY", "label": "性格特质" },
    { "code": "CAREER", "label": "事业官禄" },
    { "code": "WEALTH", "label": "财运田宅" },
    { "code": "MARRIAGE", "label": "婚姻感情" },
    { "code": "SIBLINGS", "label": "兄弟手足" },
    { "code": "CHILDREN", "label": "子女缘分" },
    { "code": "HEALTH", "label": "疾厄健康" },
    { "code": "PARENTS", "label": "父母长辈" },
    { "code": "YEAR", "label": "限运流年" }
  ],
  "defaultOptions": {
    "sihuaSchool": "QUANSHU_MAINSTREAM",
    "majorLimitRule": "YIN_YANG_GENDER",
    "minorLimitRule": "GENDER_ONLY",
    "ziHourDayChange": "MIDNIGHT_0",
    "leapMonthRule": "AS_NEXT_MONTH"
  },
  "optionDescriptions": {
    "sihuaSchool": "QUANSHU_MAINSTREAM(默认: 庚阳武阴同/壬梁紫左武) | GENG_FU_TONG(庚阳武府同) | REN_LIANG_ZI_FU_WU(壬梁紫府武)",
    "majorLimitRule": "YIN_YANG_GENDER(默认: 阳男阴女顺行、阴男阳女逆行) | ALL_REVERSE_BROTHER(全书注文异说)",
    "minorLimitRule": "GENDER_ONLY(默认: 男顺女逆) | YIN_YANG_GENDER(阳男阴女顺行、阴男阳女逆行)",
    "ziHourDayChange": "MIDNIGHT_0(默认: 0时换日) | ZI_START_23(23时换日)",
    "leapMonthRule": "AS_NEXT_MONTH(默认: 闰月作下月) | AS_CURRENT_MONTH(闰月作本月) | SPLIT_15(十五日前作本月、十六日起作下月)"
  }
}
```

---

## 2. 紫微斗数排盘（纯排盘）

`POST /api/v1/ziwei/chart`

### 请求体（`ChartRequest`）

```json
{
  "birth": {
    "calendarType": "SOLAR",
    "year": 1995,
    "month": 6,
    "day": 15,
    "hour": 14,
    "minute": 30,
    "hourBranch": null,
    "leapMonth": false,
    "gender": "MALE"
  },
  "options": {
    "sihuaSchool": "QUANSHU_MAINSTREAM",
    "majorLimitRule": "YIN_YANG_GENDER",
    "minorLimitRule": "GENDER_ONLY",
    "ziHourDayChange": "MIDNIGHT_0",
    "leapMonthRule": "AS_NEXT_MONTH",
    "targetYear": 2026
  }
}
```

#### 字段说明

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `birth.calendarType` | string | 否 | `SOLAR`（公历，默认）或 `LUNAR`（农历） |
| `birth.year` | int | 是 | 1900–2100 |
| `birth.month` | int | 是 | 1–12 |
| `birth.day` | int | 是 | 公历 1–31 / 农历 1–30 |
| `birth.hour` | int | 否* | 0–23，与 `hourBranch` 二选一（均提供时以 `hour` 为准） |
| `birth.minute` | int | 否 | 0–59，默认 0 |
| `birth.hourBranch` | string | 否* | 十二地支时辰 `子`–`亥`（未传 `hour` 时必填）。只传 `hourBranch=子` 时按 `hour=0`（早子时）处理，见下节 |
| `birth.leapMonth` | boolean | 否 | 仅 `calendarType=LUNAR` 有效，默认 `false` |
| `birth.gender` | string | 是 | `MALE` 或 `FEMALE` |
| `options` | object | 否 | 流派口径选项，未传或字段为 null 时采用默认口径 |
| `options.targetYear` | int | 否 | 目标流年年份（1900–2100），用于计算斗君、当值大限/小限；默认当前年份 |

#### 子时与换日口径

以下说明同时适用于 `/chart` 和 `/reading`。

- **换日**：默认 `options.ziHourDayChange=MIDNIGHT_0`，以 00:00 换日，23:00–23:59 仍按当日排盘。设为 `ZI_START_23` 时，23:00–23:59 按次日排盘；公历（`SOLAR`）和农历（`LUNAR`）输入口径相同，跨农历月、闰月或农历年时自动进入对应日期。发生换日时，响应中的 `solarDate` 仍为输入时刻对应的原始公历日期，农历字段为换日后实际用于排盘的日期。
- **只传 `hourBranch=子`**：未传 `hour` 而只传 `hourBranch=子` 时，按 `hour=0`（早子时）处理，因此即使 `ziHourDayChange=ZI_START_23` 也不会换日。晚子时（23:00–23:59）出生请明确传入 `hour=23`。
- **晚子时干支显示**：默认 `MIDNIGHT_0` 下，晚子时的 `hourGanZhi` 按次日日干起，`dayGanZhi` 仍为当日。例如 1995-06-15 23:30，`dayGanZhi` 为 `丁丑`，`hourGanZhi` 为按次日戊日所起的 `壬子`。这两个字段仅用于展示，不影响安星。`ZI_START_23` 下换日后，日柱和时柱均按次日显示。

### 响应体（`ChartResult`）

以下为 `ZiweiChartEngine` 对上述请求的实际完整输出，与 `docs/ziwei/verification/golden-cases.json` 的 GC01 一致（默认口径，`targetYear=2026`）。

```json
{
  "solarDate": "1995-06-15",
  "lunarDate": "一九九五年五月十八",
  "lunarYear": 1995,
  "lunarMonth": 5,
  "lunarDay": 18,
  "leapMonth": false,
  "effectiveLunarMonth": 5,
  "hourBranch": "未",
  "gender": "MALE",
  "yinYangGender": "阴男",
  "yearGanZhi": "乙亥",
  "monthGanZhi": "壬午",
  "dayGanZhi": "丁丑",
  "hourGanZhi": "丁未",
  "mingPalaceBranch": "亥",
  "shenPalaceBranch": "丑",
  "shenPalaceName": "福德宫",
  "fiveElementBureau": "土五局",
  "bureauNumber": 5,
  "mingZhu": "巨门",
  "shenZhu": "天机",
  "sihua": [
    {"type": "禄", "star": "天机", "palaceBranch": "午", "palaceName": "疾厄宫"},
    {"type": "权", "star": "天梁", "palaceBranch": "寅", "palaceName": "田宅宫"},
    {"type": "科", "star": "紫微", "palaceBranch": "未", "palaceName": "财帛宫"},
    {"type": "忌", "star": "太阴", "palaceBranch": "戌", "palaceName": "兄弟宫"}
  ],
  "palaces": [
    {
      "index": 0,
      "branch": "子",
      "stem": "戊",
      "ganZhi": "戊子",
      "name": "父母宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [{"name": "巨门", "category": "MAIN", "brightness": "旺", "brightnessScore": 2, "sihua": null}],
      "auxStars": [{"name": "天魁", "category": "AUX", "brightness": null, "brightnessScore": null, "sihua": null}],
      "shaStars": [],
      "miscStars": [{"name": "咸池", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}],
      "majorLimit": {"startAge": 115, "endAge": 124},
      "minorLimitAges": [12, 24, 36, 48, 60, 72, 84, 96],
      "sanFangSiZheng": {"self": "子", "opposite": "午", "trine": ["辰", "申"], "adjacent": ["亥", "丑"]}
    },
    {
      "index": 1,
      "branch": "丑",
      "stem": "己",
      "ganZhi": "己丑",
      "name": "福德宫",
      "isMing": false,
      "isShen": true,
      "mainStars": [{"name": "天相", "category": "MAIN", "brightness": "庙", "brightnessScore": 3, "sihua": null}],
      "auxStars": [],
      "shaStars": [],
      "miscStars": [
        {"name": "天刑", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "台辅", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "majorLimit": {"startAge": 105, "endAge": 114},
      "minorLimitAges": [1, 13, 25, 37, 49, 61, 73, 85],
      "sanFangSiZheng": {"self": "丑", "opposite": "未", "trine": ["巳", "酉"], "adjacent": ["子", "寅"]}
    },
    {
      "index": 2,
      "branch": "寅",
      "stem": "戊",
      "ganZhi": "戊寅",
      "name": "田宅宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [
        {"name": "天同", "category": "MAIN", "brightness": "利", "brightnessScore": 0, "sihua": null},
        {"name": "天梁", "category": "MAIN", "brightness": "庙", "brightnessScore": 3, "sihua": "权"}
      ],
      "auxStars": [],
      "shaStars": [{"name": "陀罗", "category": "SHA", "brightness": "陷", "brightnessScore": -3, "sihua": null}],
      "miscStars": [{"name": "孤辰", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}],
      "majorLimit": {"startAge": 95, "endAge": 104},
      "minorLimitAges": [2, 14, 26, 38, 50, 62, 74, 86],
      "sanFangSiZheng": {"self": "寅", "opposite": "申", "trine": ["午", "戌"], "adjacent": ["丑", "卯"]}
    },
    {
      "index": 3,
      "branch": "卯",
      "stem": "己",
      "ganZhi": "己卯",
      "name": "官禄宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [
        {"name": "武曲", "category": "MAIN", "brightness": "利", "brightnessScore": 0, "sihua": null},
        {"name": "七杀", "category": "MAIN", "brightness": "旺", "brightnessScore": 2, "sihua": null}
      ],
      "auxStars": [
        {"name": "文昌", "category": "AUX", "brightness": "旺", "brightnessScore": 2, "sihua": null},
        {"name": "禄存", "category": "AUX", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "shaStars": [],
      "miscStars": [{"name": "龙池", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}],
      "majorLimit": {"startAge": 85, "endAge": 94},
      "minorLimitAges": [3, 15, 27, 39, 51, 63, 75, 87],
      "sanFangSiZheng": {"self": "卯", "opposite": "酉", "trine": ["未", "亥"], "adjacent": ["寅", "辰"]}
    },
    {
      "index": 4,
      "branch": "辰",
      "stem": "庚",
      "ganZhi": "庚辰",
      "name": "交友宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [{"name": "太阳", "category": "MAIN", "brightness": "旺", "brightnessScore": 2, "sihua": null}],
      "auxStars": [],
      "shaStars": [
        {"name": "擎羊", "category": "SHA", "brightness": "庙", "brightnessScore": 3, "sihua": null},
        {"name": "火星", "category": "SHA", "brightness": "陷", "brightnessScore": -3, "sihua": null},
        {"name": "地空", "category": "SHA", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "miscStars": [
        {"name": "红鸾", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "天官", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "天伤", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "majorLimit": {"startAge": 75, "endAge": 84},
      "minorLimitAges": [4, 16, 28, 40, 52, 64, 76, 88],
      "sanFangSiZheng": {"self": "辰", "opposite": "戌", "trine": ["申", "子"], "adjacent": ["卯", "巳"]}
    },
    {
      "index": 5,
      "branch": "巳",
      "stem": "辛",
      "ganZhi": "辛巳",
      "name": "迁移宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [],
      "auxStars": [{"name": "天马", "category": "AUX", "brightness": null, "brightnessScore": null, "sihua": null}],
      "shaStars": [{"name": "铃星", "category": "SHA", "brightness": "地", "brightnessScore": 1, "sihua": null}],
      "miscStars": [
        {"name": "天姚", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "天虚", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "majorLimit": {"startAge": 65, "endAge": 74},
      "minorLimitAges": [5, 17, 29, 41, 53, 65, 77, 89],
      "sanFangSiZheng": {"self": "巳", "opposite": "亥", "trine": ["酉", "丑"], "adjacent": ["辰", "午"]}
    },
    {
      "index": 6,
      "branch": "午",
      "stem": "壬",
      "ganZhi": "壬午",
      "name": "疾厄宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [{"name": "天机", "category": "MAIN", "brightness": "庙", "brightnessScore": 3, "sihua": "禄"}],
      "auxStars": [{"name": "右弼", "category": "AUX", "brightness": null, "brightnessScore": null, "sihua": null}],
      "shaStars": [{"name": "地劫", "category": "SHA", "brightness": null, "brightnessScore": null, "sihua": null}],
      "miscStars": [
        {"name": "截空", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "天使", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "majorLimit": {"startAge": 55, "endAge": 64},
      "minorLimitAges": [6, 18, 30, 42, 54, 66, 78, 90],
      "sanFangSiZheng": {"self": "午", "opposite": "子", "trine": ["戌", "寅"], "adjacent": ["巳", "未"]}
    },
    {
      "index": 7,
      "branch": "未",
      "stem": "癸",
      "ganZhi": "癸未",
      "name": "财帛宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [
        {"name": "紫微", "category": "MAIN", "brightness": "庙", "brightnessScore": 3, "sihua": "科"},
        {"name": "破军", "category": "MAIN", "brightness": "旺", "brightnessScore": 2, "sihua": null}
      ],
      "auxStars": [],
      "shaStars": [],
      "miscStars": [
        {"name": "截空", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "华盖", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "天哭", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "majorLimit": {"startAge": 45, "endAge": 54},
      "minorLimitAges": [7, 19, 31, 43, 55, 67, 79, 91],
      "sanFangSiZheng": {"self": "未", "opposite": "丑", "trine": ["亥", "卯"], "adjacent": ["午", "申"]}
    },
    {
      "index": 8,
      "branch": "申",
      "stem": "甲",
      "ganZhi": "甲申",
      "name": "子女宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [],
      "auxStars": [
        {"name": "左辅", "category": "AUX", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "天钺", "category": "AUX", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "shaStars": [],
      "miscStars": [{"name": "天福", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}],
      "majorLimit": {"startAge": 35, "endAge": 44},
      "minorLimitAges": [8, 20, 32, 44, 56, 68, 80, 92],
      "sanFangSiZheng": {"self": "申", "opposite": "寅", "trine": ["子", "辰"], "adjacent": ["未", "酉"]}
    },
    {
      "index": 9,
      "branch": "酉",
      "stem": "乙",
      "ganZhi": "乙酉",
      "name": "夫妻宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [{"name": "天府", "category": "MAIN", "brightness": "旺", "brightnessScore": 2, "sihua": null}],
      "auxStars": [],
      "shaStars": [],
      "miscStars": [{"name": "封诰", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}],
      "majorLimit": {"startAge": 25, "endAge": 34},
      "minorLimitAges": [9, 21, 33, 45, 57, 69, 81, 93],
      "sanFangSiZheng": {"self": "酉", "opposite": "卯", "trine": ["丑", "巳"], "adjacent": ["申", "戌"]}
    },
    {
      "index": 10,
      "branch": "戌",
      "stem": "丙",
      "ganZhi": "丙戌",
      "name": "兄弟宫",
      "isMing": false,
      "isShen": false,
      "mainStars": [{"name": "太阴", "category": "MAIN", "brightness": "旺", "brightnessScore": 2, "sihua": "忌"}],
      "auxStars": [],
      "shaStars": [],
      "miscStars": [
        {"name": "天喜", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null},
        {"name": "寡宿", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}
      ],
      "majorLimit": {"startAge": 15, "endAge": 24},
      "minorLimitAges": [10, 22, 34, 46, 58, 70, 82, 94],
      "sanFangSiZheng": {"self": "戌", "opposite": "辰", "trine": ["寅", "午"], "adjacent": ["酉", "亥"]}
    },
    {
      "index": 11,
      "branch": "亥",
      "stem": "丁",
      "ganZhi": "丁亥",
      "name": "命宫",
      "isMing": true,
      "isShen": false,
      "mainStars": [
        {"name": "廉贞", "category": "MAIN", "brightness": "陷", "brightnessScore": -3, "sihua": null},
        {"name": "贪狼", "category": "MAIN", "brightness": "陷", "brightnessScore": -3, "sihua": null}
      ],
      "auxStars": [{"name": "文曲", "category": "AUX", "brightness": "旺", "brightnessScore": 2, "sihua": null}],
      "shaStars": [],
      "miscStars": [{"name": "凤阁", "category": "MISC", "brightness": null, "brightnessScore": null, "sihua": null}],
      "majorLimit": {"startAge": 5, "endAge": 14},
      "minorLimitAges": [11, 23, 35, 47, 59, 71, 83, 95],
      "sanFangSiZheng": {"self": "亥", "opposite": "巳", "trine": ["卯", "未"], "adjacent": ["戌", "子"]}
    }
  ],
  "majorLimits": [
    {"order": 1, "palaceBranch": "亥", "palaceName": "命宫", "ganZhi": "丁亥", "startAge": 5, "endAge": 14},
    {"order": 2, "palaceBranch": "戌", "palaceName": "兄弟宫", "ganZhi": "丙戌", "startAge": 15, "endAge": 24},
    {"order": 3, "palaceBranch": "酉", "palaceName": "夫妻宫", "ganZhi": "乙酉", "startAge": 25, "endAge": 34},
    {"order": 4, "palaceBranch": "申", "palaceName": "子女宫", "ganZhi": "甲申", "startAge": 35, "endAge": 44},
    {"order": 5, "palaceBranch": "未", "palaceName": "财帛宫", "ganZhi": "癸未", "startAge": 45, "endAge": 54},
    {"order": 6, "palaceBranch": "午", "palaceName": "疾厄宫", "ganZhi": "壬午", "startAge": 55, "endAge": 64},
    {"order": 7, "palaceBranch": "巳", "palaceName": "迁移宫", "ganZhi": "辛巳", "startAge": 65, "endAge": 74},
    {"order": 8, "palaceBranch": "辰", "palaceName": "交友宫", "ganZhi": "庚辰", "startAge": 75, "endAge": 84},
    {"order": 9, "palaceBranch": "卯", "palaceName": "官禄宫", "ganZhi": "己卯", "startAge": 85, "endAge": 94},
    {"order": 10, "palaceBranch": "寅", "palaceName": "田宅宫", "ganZhi": "戊寅", "startAge": 95, "endAge": 104},
    {"order": 11, "palaceBranch": "丑", "palaceName": "福德宫", "ganZhi": "己丑", "startAge": 105, "endAge": 114},
    {"order": 12, "palaceBranch": "子", "palaceName": "父母宫", "ganZhi": "戊子", "startAge": 115, "endAge": 124}
  ],
  "targetYear": 2026,
  "nominalAge": 32,
  "currentMajorLimit": {"order": 3, "palaceBranch": "酉", "palaceName": "夫妻宫", "ganZhi": "乙酉", "startAge": 25, "endAge": 34},
  "currentMinorLimitBranch": "申",
  "douJunBranch": "酉",
  "appliedOptions": {
    "sihuaSchool": "QUANSHU_MAINSTREAM",
    "majorLimitRule": "YIN_YANG_GENDER",
    "minorLimitRule": "GENDER_ONLY",
    "ziHourDayChange": "MIDNIGHT_0",
    "leapMonthRule": "AS_NEXT_MONTH",
    "targetYear": 2026,
    "includeChildRules": null
  }
}
```

> 说明：
> - `palaces` 固定按十二地支 `子(0)` 至 `亥(11)` 顺序返回，前端可直接按标准紫微十二宫方盘（寅巳申亥四角）映射渲染。
> - 奴仆宫/交友宫对外统一命名为 `交友宫`，规则条件中同时兼容 `奴仆宫` 与 `交友宫`。
> - `miscStars` 包含天伤与天使：天伤固定在奴仆宫（`交友宫`），天使固定在 `疾厄宫`，`category` 均为 `MISC`。
> - `sanFangSiZheng` 提供本宫(`self`)、对宫(`opposite`)、三合(`trine`) 及夹宫(`adjacent`) 的地支索引，前端可直接高亮三方四正连线。

---

## 3. 紫微斗数排盘与规则断语解读

`POST /api/v1/ziwei/reading`

### 请求体（`ReadingRequest`）

```json
{
  "birth": {
    "calendarType": "SOLAR",
    "year": 1995,
    "month": 6,
    "day": 15,
    "hour": 14,
    "minute": 30,
    "gender": "MALE"
  },
  "options": {
    "sihuaSchool": "QUANSHU_MAINSTREAM",
    "targetYear": 2026,
    "includeChildRules": false
  },
  "topics": []
}
```

- `topics`：可选专题过滤数组（如 `["OVERALL", "CAREER", "WEALTH"]`），省略或为空数组时返回全部命中规则。
- `options.includeChildRules`：可选布尔值；若省略，则当 `nominalAge <= 12` 时自动开启小儿关煞规则匹配。

### 响应体（`ReadingResult`）

以下为上述请求的实际解读结果节选。`chart` 仅展示部分字段，其余字段结构同第 2 节的 `ChartResult`，命盘与其中的示例一致（仅请求中的 `includeChildRules` 不同）；`sections` 与 `conclusions` 仅展示其中一条非敏感断语，完整响应中的 `conclusions` 包含全部命中结果。命中数量和内容会随后台内容开关过滤及规则库更新而变化。

```json
{
  "chart": {
    "solarDate": "1995-06-15",
    "lunarDate": "一九九五年五月十八",
    "mingPalaceBranch": "亥",
    "shenPalaceBranch": "丑",
    "shenPalaceName": "福德宫",
    "fiveElementBureau": "土五局",
    "bureauNumber": 5,
    "sihua": [
      {
        "type": "禄",
        "star": "天机",
        "palaceBranch": "午",
        "palaceName": "疾厄宫"
      },
      {
        "type": "权",
        "star": "天梁",
        "palaceBranch": "寅",
        "palaceName": "田宅宫"
      },
      {
        "type": "科",
        "star": "紫微",
        "palaceBranch": "未",
        "palaceName": "财帛宫"
      },
      {
        "type": "忌",
        "star": "太阴",
        "palaceBranch": "戌",
        "palaceName": "兄弟宫"
      }
    ]
  },
  "summary": "命宫在亥（土五局），共命中 69 条规则断语。",
  "matchedCount": 69,
  "sections": [
    {
      "key": "ming",
      "title": "命宫",
      "conclusions": [
        {
          "ruleId": "ZW-B3M01-LZ-MING-002",
          "title": "廉贞→命宫",
          "text": "廉贞守命宫，多主顺利、得助或有成之象。关注面向：名权。参考条件：见吉辅则增益。",
          "polarity": "POSITIVE",
          "score": 2,
          "section": "ming",
          "category": "ziwei.star.ming",
          "topics": [
            "OVERALL",
            "PERSONALITY"
          ],
          "tags": [
            "紫微",
            "星曜飞躔",
            "廉贞",
            "命宫"
          ],
          "citations": [
            {
              "book": "不知名著作",
              "chapter": null,
              "lineStart": null,
              "lineEnd": null,
              "quote": null,
              "note": null
            }
          ],
          "contentCategories": []
        }
      ]
    }
  ],
  "conclusions": [
    {
      "ruleId": "ZW-B3M01-LZ-MING-002",
      "title": "廉贞→命宫",
      "text": "廉贞守命宫，多主顺利、得助或有成之象。关注面向：名权。参考条件：见吉辅则增益。",
      "polarity": "POSITIVE",
      "score": 2,
      "section": "ming",
      "category": "ziwei.star.ming",
      "topics": [
        "OVERALL",
        "PERSONALITY"
      ],
      "tags": [
        "紫微",
        "星曜飞躔",
        "廉贞",
        "命宫"
      ],
      "citations": [
        {
          "book": "不知名著作",
          "chapter": null,
          "lineStart": null,
          "lineEnd": null,
          "quote": null,
          "note": null
        }
      ],
      "contentCategories": []
    }
  ],
  "appliedOptions": {
    "sihuaSchool": "QUANSHU_MAINSTREAM",
    "majorLimitRule": "YIN_YANG_GENDER",
    "minorLimitRule": "GENDER_ONLY",
    "ziHourDayChange": "MIDNIGHT_0",
    "leapMonthRule": "AS_NEXT_MONTH",
    "targetYear": 2026,
    "includeChildRules": false
  },
  "disclaimer": "紫微斗数排盘与断语整理自古籍及传统命理文献，仅供传统文化研究与自我参照，不构成医疗、法律或投资建议。"
}
```

---

## 4. 合规与内容控制说明

1. **现代著作匿名化**：来源为现代斗数研究著作的规则，对外输出绝不包含原书名、作者名或原文直引；`citations[].book` 统一显示全站匿名占位词（`不知名著作`），`quote` 为 `null`。
2. **古籍引用**：《紫微斗数全书》《诸星在命身及十二宫吉凶要诀》等公版古籍保留书名、章节与简短摘句。
3. **后台内容隐藏开关**：所有涉及 `KIN_HARM`、`HEALTH`、`DISASTER`、`DEATH_DATE`、`FEMALE_NEGATIVE`、`GAMBLING_FINANCE`、`FETAL_SEX`、`CHILD_SHA`、`OTHER` 的紫微规则均已注册到 `rules/content/categories.json` 与 `ContentDetails.java`，后台 `/admin/content-switches` 开启隐藏后实时过滤。


---

## 5. 板块开关与参数校验错误

- 紫微斗数受后台板块开关 `ZIWEI` 控制，默认开启。管理员通过 `GET /api/v1/admin/modules` 查看，通过 `PUT /api/v1/admin/modules/ZIWEI`（请求体 `{"enabled": false}`）切换。
- `GET /api/v1/site/public-config` 返回 `data.modules.ZIWEI`（boolean）。前端在该值为 `false` 时隐藏紫微斗数导航入口。
- 关闭时，`GET /api/v1/ziwei/meta`、`POST /api/v1/ziwei/chart`、`POST /api/v1/ziwei/reading` 均返回 HTTP 403：

```json
{"code": 40306, "message": "「紫微斗数」暂未开放", "data": null}
```

- `birth.year` 1900–2100，`birth.month` 1–12，`birth.day` 1–31 且须为实际存在的日期（农历最多 30 日）；`birth.hour` 0–23，`birth.minute` 0–59。这些数值字段及 `options.targetYear`（1900–2100）仅接受 JSON 整数。`hour` 与 `hourBranch` 至少提供一个。
- `birth.hourBranch` 最长 16 个字符，支持十二地支及「子时」等形式；空字符串仅在同时提供 `hour` 时允许。
- `birth.gender` 仅支持 `MALE`、`FEMALE`；`birth.calendarType` 仅支持 `SOLAR`、`LUNAR`（省略或 null 默认 `SOLAR`）。
- `options` 中的流派口径仅接受元数据列出的枚举名称。性别、历法和流派口径均不接受数字序号。
- `topics` 最多 20 项，每项最长 32 个字符，且须为 `OVERALL`、`PERSONALITY`、`CAREER`、`WEALTH`、`MARRIAGE`、`SIBLINGS`、`CHILDREN`、`HEALTH`、`PARENTS`、`YEAR` 之一（兼容大小写及首尾空白）；省略、null 或空数组返回全部专题。
- 非法参数返回 HTTP 400，不返回堆栈。参数格式或范围错误为 `40001`，不存在的日期为 `40002`，例如：

```json
{"code": 40001, "message": "birth.gender 取值不合法", "data": {"errors": [{"field": "birth.gender", "reason": "birth.gender 取值不合法"}]}}
```
