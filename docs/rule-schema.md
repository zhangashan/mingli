# Foresight 规则引擎 JSON 规范与起步规则样例（v1.0）

> 供后端工程师实现规则加载器与规则引擎。规则文件放在 `G:\Foresight\backend\src\main\resources\rules`。
> 引用行号对应两份原始 Markdown：F1《原注滴天髓》、F2《子平真诠评注》。`quote` 保留原文用字（包括原文错字）。
> 配套：`api-contract.md`（`Citation`、`Conclusion`、`Report` 结构）、`rule-engine-and-prd.md`。

---

## 1. 规则库目录结构

```
rules\
  manifest.json            规则库版本与文件清单
  tables\                  查表数据：十神、藏干、合冲刑害、人元司令分野、生旺死绝
    ten-gods.json
    hidden-stems.json
    relations.json
    month-command.json
    twelve-stages.json
  rules\
    pattern.json           格局成败救应
    career-wealth.json     事业、财运
    marriage.json          婚姻
    children.json          子女（含流派）
    luck-year.json         大运流年
    parents-siblings.json  父母、兄弟
    health-personality.json 健康、性情
  templates\
    summary.json           各专项 summary 的拼接模板
  tests\
    *.json                 规则命中/不命中用例
```

`manifest.json`：
```json
{
  "ruleSetVersion": "0.1.0",
  "schemaVersion": "1.0",
  "sources": {
    "原注滴天髓": "5e20bed3055ef30ea48e0353c689536f318aab21a447948f44ab46359b47c73e.md",
    "子平真诠评注": "1ac30882f598c935bcede2f820f7bd6c2043cafc3b1b779970ece22957323700.md"
  },
  "files": ["rules/pattern.json", "rules/career-wealth.json", "rules/marriage.json", "rules/children.json", "rules/luck-year.json"]
}
```

每个规则文件是一个 JSON 数组，元素为规则对象。

---

## 2. 规则对象

```json
{
  "id": "ZPZQ-09-ZG-CHENG-001",
  "name": "官格成：官逢财印，又无刑冲破害",
  "topics": ["OVERALL", "CAREER"],
  "category": "pattern.success",
  "ruleType": "composite",
  "school": "ANY",
  "gender": "ANY",
  "requiresHourPillar": false,
  "when": { "all": [] },
  "overrides": [],
  "priority": 50,
  "then": {
    "title": "官格成",
    "textTemplate": "月令正官，{evidence}，又无刑冲破害，官格成。",
    "polarity": "POSITIVE",
    "level": null,
    "score": 2,
    "tags": ["格局", "官格"],
    "section": "pattern"
  },
  "citations": [
    { "book": "子平真诠评注", "chapter": "九、论用神成败救应", "lineStart": 958, "lineEnd": 958, "quote": "官逢财印，又无刑冲破害，官格成也", "note": null }
  ],
  "status": "draft",
  "notes": null
}
```

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| id | string | 是 | 全局唯一。建议格式：`来源-篇章-主题-序号`，来源 `ZPZQ`（《子平真诠评注》）/ `DTS`（《原注滴天髓》） |
| name | string | 是 | 规则名称，便于审核 |
| topics | string[] | 是 | 适用专项：`OVERALL` `YEAR` `MARRIAGE` `CHILDREN` `CAREER` `WEALTH` `PARENTS` `SIBLINGS` `HEALTH` `PERSONALITY` |
| category | string | 是 | 分类，如 `pattern.success`、`pattern.failure`、`pattern.rescue`、`marriage.palace`、`children.star`、`luck.year` |
| ruleType | enum | 是 | `lookup` 查表/确定性；`composite` 多条件组合；`heuristic` 原则性、需综合权衡，只作辅助说明 |
| school | enum | 是 | `ANY` / `ZHENQUAN_GUANSHA` / `DITIAN_SHISHANG`。非 `ANY` 的规则只在对应子女流派下参与计算 |
| gender | enum | 是 | `ANY` / `MALE` / `FEMALE` |
| requiresHourPillar | bool | 否 | 默认 false；为 true 且时辰不详时跳过该规则，并在 `notices` 中提示 |
| when | Condition | 是 | 命中条件 |
| overrides | string[] | 否 | 本规则命中时，从结果中移除列出的规则 id（用于例外、救应覆盖破格） |
| priority | int | 是 | 0–100，数值大者先评估、排序靠前 |
| then | object | 是 | 结论。`textTemplate` 支持 `{占位符}`，由引擎填入命中证据（如“透财”“得印”）；`score` 为整数，用于专项等级汇总；`section` 对应报告分节 key |
| citations | Citation[] | 是 | **至少一条**，结构同 API 契约 2.4 |
| status | enum | 是 | `draft` / `reviewed` / `verified`。生产环境只加载 `reviewed` 与 `verified`；开发环境可配置加载全部 |
| notes | string/null | 否 | 审核备注，例如流派来源说明 |

---

## 3. 特征对象 `ChartFeatures`（条件表达式读取的数据）

特征用点路径访问，例如 `strength.level`、`pattern.name`。

| 路径 | 类型 | 取值 / 说明 |
|---|---|---|
| `gender` | string | `MALE` / `FEMALE` |
| `dayMaster` | string | 日干 |
| `dayMasterElement` | string | `WOOD` `FIRE` `EARTH` `METAL` `WATER` |
| `hasHourPillar` | bool | 是否有时柱 |
| `month.zhi` | string | 月支 |
| `month.season` | string | `SPRING`（寅卯辰）`SUMMER`（巳午未）`AUTUMN`（申酉戌）`WINTER`（亥子丑） |
| `month.rulingStem` | string | 月令人元司令之神 |
| `strength.level` | string | `VERY_STRONG` `STRONG` `BALANCED` `WEAK` `VERY_WEAK` |
| `strength.score` | number | 旺衰得分明细的总分 |
| `pattern.name` | string | `正官` `财` `印` `食神` `七煞` `伤官` `阳刃` `建禄月劫` `杂气` `外格` `无格` |
| `pattern.status` | string | `SUCCESS` `SUCCESS_WITH_FLAW` `FAILURE_WITH_RESCUE` `FAILURE` `UNDETERMINED` |
| `usefulGod.tenGod` | string/null | 用神十神 |
| `climate` | string | `COLD` `HOT` `DRY` `WET` `NEUTRAL` |
| `tenGods.<十神>.count` | int | 该十神在天干与地支本气中出现次数 |
| `tenGods.<十神>.transparent` | bool | 是否透于天干（不含日干） |
| `tenGods.<十神>.rooted` | bool | 是否通根 |
| `tenGods.<十神>.positions` | string[] | 出现位置：`yearGan` `monthGan` `hourGan` `yearZhi` `monthZhi` `dayZhi` `hourZhi` 及藏干位置 |
| `tenGods.<十神>.role` | string | `USEFUL` 用神 / `FAVORABLE` 喜神 / `UNFAVORABLE` 忌神 / `IDLE` 闲神 |
| `groups.<组>.transparent` | bool | 组：`财`（正财偏财）`官煞`（正官七煞）`印`（正印偏印）`食伤`（食神伤官）`比劫`（比肩劫财） |
| `groups.<组>.role` | string | 同 role |
| `pillars.<位置>.mainTenGod` | string | 位置：`yearZhi` `monthZhi` `dayZhi` `hourZhi` `yearGan` `monthGan` `hourGan`；该位置的十神 |
| `pillars.<位置>.role` | string | 该位置所坐之神的喜忌角色 |
| `pillars.<位置>.clashed` | bool | 该位置是否被冲且未被解 |
| `pillars.<位置>.punished` | bool | 该位置是否被刑 |
| `relations` | array | `{ type, positions, members, resolved }`，type 见 API 契约 2.3 |
| `luck.ganTenGod` / `luck.zhiMainTenGod` | string | 当前大运干、支本气的十神 |
| `luck.zhiRole` | string | 大运地支的喜忌角色 |
| `luck.supportsUseful` | bool | 大运是否扶助用神或喜神 |
| `luck.harmsUseful` | bool | 大运是否克伤用神或喜神 |
| `year.gan` / `year.zhi` | string | 目标流年干支 |
| `year.ganTenGod` / `year.zhiMainTenGod` | string | 流年干、支本气十神 |
| `year.ganRole` / `year.zhiRole` | string | 流年干支的喜忌角色 |
| `year.supportsUseful` / `year.harmsUseful` | bool | 流年是否扶助 / 克伤用神喜神 |
| `year.clashesLuck` | bool | 流年与大运地支相冲 |
| `year.combinesLuck` | bool | 流年与大运天干相合或地支六合 |
| `year.clashesUsefulPosition` | bool | 流年冲克用神喜神所在的原局位置 |
| `year.luckRelation` | string | 流年与大运的关系：`ZHAN` 战 / `CHONG` 冲 / `HE` 和 / `HAO` 好 / `NONE`（F1 岁运） |
| `childrenSchool` | string | 本次请求的子女流派 |

十神名称统一使用：`比肩` `劫财` `食神` `伤官` `偏财` `正财` `七煞` `正官` `偏印` `正印` `日主`。

---

## 4. 条件表达式

条件是一个 JSON 对象，以下形式之一：

**逻辑组合**
```json
{ "all": [ 条件, 条件 ] }
{ "any": [ 条件, 条件 ] }
{ "not": 条件 }
```

**比较**
```json
{ "path": "pattern.name", "op": "eq", "value": "正官" }
{ "path": "strength.level", "op": "in", "value": ["STRONG", "VERY_STRONG"] }
{ "path": "tenGods.正财.count", "op": "gte", "value": 1 }
{ "path": "pillars.dayZhi.mainTenGod", "op": "in", "value": ["正财", "偏财", "正官", "七煞"] }
{ "path": "usefulGod.tenGod", "op": "exists" }
```
操作符：`eq` `ne` `in` `notIn` `gt` `gte` `lt` `lte` `exists` `contains`（数组包含）。

**关系判断（语法糖）**
```json
{ "relation": { "type": "CHONG", "position": "monthZhi", "unresolvedOnly": true } }
```
表示存在指定类型、涉及指定位置、且（可选）未被解的关系。

约定：
- 路径不存在或值为 null 时，比较结果为 false（`exists` 除外）。
- 条件中不允许出现脚本或代码，只允许上述结构，保证规则可校验、可审计。

---

## 5. 引擎执行流程

1. **启动加载**：读取 `manifest.json` 与各规则文件，按 JSON Schema（或等价校验）检查字段；`id` 重复、`citations` 为空、`quote` 与原文行内容不一致（按行号取出原文检查是否包含摘录）时，启动失败并返回 500 / 50002，日志写明规则 id。
2. **筛选**：按请求的 `topic`、`gender`、`childrenSchool`、是否有时柱筛选规则。
3. **评估**：按 `priority` 从高到低评估 `when`，记录命中规则及命中证据。
4. **覆盖**：命中规则的 `overrides` 中列出的规则从结果中移除。
5. **渲染**：用命中证据填充 `textTemplate`，生成 `Conclusion`，复制规则的 `citations`。
6. **汇总**：按 `then.section` 分组；专项等级由命中规则 `score` 之和映射：`>= 3` GOOD，`1–2` FAIR，`0` 或正负相当 MIXED，`<= -1` CAUTION。映射阈值放配置，可在回测后调整。`heuristic` 规则的 `score` 最多计 ±1。
7. **无命中**：`sections` 为空，`notices` 加入“本专项暂无匹配的文档规则”。
8. **输出**：写入 `Report`，记录 `ruleSetVersion`。

---

## 6. 起步规则样例

以下样例用于跑通加载器与引擎，状态均为 `draft`，需对照原文审核后再用于生产。

### 6.1 格局成败救应（`rules/pattern.json`）

```json
[
  {
    "id": "ZPZQ-09-ZG-CHENG-001",
    "name": "官格成：官逢财印，又无刑冲破害",
    "topics": ["OVERALL", "CAREER"],
    "category": "pattern.success",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "pattern.name", "op": "eq", "value": "正官" },
      { "any": [
        { "path": "groups.财.transparent", "op": "eq", "value": true },
        { "path": "groups.印.transparent", "op": "eq", "value": true }
      ] },
      { "not": { "relation": { "type": "CHONG", "position": "monthZhi", "unresolvedOnly": true } } },
      { "path": "tenGods.伤官.transparent", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 60,
    "then": { "title": "官格成", "textTemplate": "月令正官，得财或印辅助，又无刑冲破害，官格成。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["格局", "官格"], "section": "pattern" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "九、论用神成败救应", "lineStart": 958, "lineEnd": 958, "quote": "官逢财印，又无刑冲破害，官格成也", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-09-ZG-BAI-002",
    "name": "官格败：官逢伤克刑冲",
    "topics": ["OVERALL", "CAREER"],
    "category": "pattern.failure",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "pattern.name", "op": "eq", "value": "正官" },
      { "any": [
        { "path": "tenGods.伤官.transparent", "op": "eq", "value": true },
        { "relation": { "type": "CHONG", "position": "monthZhi", "unresolvedOnly": true } }
      ] }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "官格败", "textTemplate": "月令正官，{evidence}，官格有破。", "polarity": "NEGATIVE", "level": null, "score": -2, "tags": ["格局", "官格"], "section": "pattern" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "九、论用神成败救应", "lineStart": 969, "lineEnd": 969, "quote": "官逢伤克刑冲，官格败也", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-09-ZG-JIU-003",
    "name": "救应：官逢伤而透印以解之",
    "topics": ["OVERALL", "CAREER"],
    "category": "pattern.rescue",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "pattern.name", "op": "eq", "value": "正官" },
      { "path": "tenGods.伤官.transparent", "op": "eq", "value": true },
      { "path": "groups.印.transparent", "op": "eq", "value": true }
    ] },
    "overrides": ["ZPZQ-09-ZG-BAI-002"],
    "priority": 70,
    "then": { "title": "败中有救", "textTemplate": "官星虽逢伤官，但透印解之，为败中有救。", "polarity": "NEUTRAL", "level": null, "score": 1, "tags": ["格局", "救应"], "section": "pattern" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "九、论用神成败救应", "lineStart": 1023, "lineEnd": 1023, "quote": "官逢伤而透印以解之", "note": null }
    ],
    "status": "draft",
    "notes": "若官格败是由刑冲造成而非伤官，本规则不覆盖 ZPZQ-09-ZG-BAI-002；实现时可拆成按成因区分的两条败格规则。"
  },
  {
    "id": "ZPZQ-09-CAI-BAI-004",
    "name": "财格败：财轻比重",
    "topics": ["OVERALL", "WEALTH"],
    "category": "pattern.failure",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "pattern.name", "op": "eq", "value": "财" },
      { "path": "groups.财.count", "op": "lte", "value": 1 },
      { "path": "groups.比劫.count", "op": "gte", "value": 2 },
      { "path": "groups.食伤.transparent", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "财格败", "textTemplate": "财轻而比劫重，财被分夺，财格有破。", "polarity": "NEGATIVE", "level": null, "score": -2, "tags": ["格局", "财格"], "section": "pattern" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "九、论用神成败救应", "lineStart": 969, "lineEnd": 969, "quote": "财轻比重，财透七煞，财格败也", "note": null }
    ],
    "status": "draft",
    "notes": "“财轻”“比重”的数量阈值是工程取值，需回测调整。"
  },
  {
    "id": "ZPZQ-09-CAI-JIU-005",
    "name": "救应：财逢劫而透食以化之",
    "topics": ["OVERALL", "WEALTH"],
    "category": "pattern.rescue",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "pattern.name", "op": "eq", "value": "财" },
      { "path": "groups.比劫.count", "op": "gte", "value": 2 },
      { "path": "groups.食伤.transparent", "op": "eq", "value": true }
    ] },
    "overrides": ["ZPZQ-09-CAI-BAI-004"],
    "priority": 70,
    "then": { "title": "败中有救", "textTemplate": "财虽逢比劫，但透食伤化劫生财，为败中有救。", "polarity": "NEUTRAL", "level": null, "score": 1, "tags": ["格局", "救应"], "section": "pattern" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "九、论用神成败救应", "lineStart": 1023, "lineEnd": 1023, "quote": "财逢劫而透食以化之", "note": null }
    ],
    "status": "draft",
    "notes": null
  }
]
```

### 6.2 事业、财运（`rules/career-wealth.json`）

```json
[
  {
    "id": "DTS-HZ-FU-001",
    "name": "何知其人富：财旺身强",
    "topics": ["WEALTH"],
    "category": "wealth.rich",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "strength.level", "op": "in", "value": ["STRONG", "VERY_STRONG"] },
      { "path": "groups.财.count", "op": "gte", "value": 2 },
      { "path": "groups.财.rooted", "op": "eq", "value": true }
    ] },
    "overrides": [],
    "priority": 50,
    "then": { "title": "财气通门户", "textTemplate": "财旺而身强，财有根气，属于“财气通门户”的情形，财运基础较好。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["财运"], "section": "wealth" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·五、何知章", "lineStart": 190, "lineEnd": 191, "quote": "何知其人富？财气通门户。", "note": null },
      { "book": "原注滴天髓", "chapter": "六亲论·五、何知章", "lineStart": 191, "lineEnd": 191, "quote": "财旺身强，官星卫财", "note": null }
    ],
    "status": "draft",
    "notes": "何知章列举了多种“财气通门户”的情形，本条只取“财旺身强”，其余情形后续补充。"
  },
  {
    "id": "ZPZQ-33-CAI-SHENRUO-002",
    "name": "身弱不能任财",
    "topics": ["WEALTH"],
    "category": "wealth.weak",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "strength.level", "op": "in", "value": ["WEAK", "VERY_WEAK"] },
      { "path": "groups.财.count", "op": "gte", "value": 2 },
      { "path": "groups.比劫.transparent", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "身弱财多", "textTemplate": "财多而身弱，身弱不能任财，财反为负担，宜见比劫帮身。", "polarity": "CAUTION", "level": null, "score": -1, "tags": ["财运"], "section": "wealth" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "三十三、论财", "lineStart": 1767, "lineEnd": 1767, "quote": "财为我克，必须身强，万能克制。若身弱，虽有财不能任，则财反为祸矣。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-33-CAI-FUCAI-003",
    "name": "天干之财无根为浮财",
    "topics": ["WEALTH"],
    "category": "wealth.floating",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "groups.财.transparent", "op": "eq", "value": true },
      { "path": "groups.财.rooted", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 40,
    "then": { "title": "浮财", "textTemplate": "天干透财而地支无根，为浮财，不足为用。", "polarity": "CAUTION", "level": null, "score": -1, "tags": ["财运"], "section": "wealth" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "三十三、论财", "lineStart": 1769, "lineEnd": 1769, "quote": "若天干之财，地支无根，是为浮财，不足为用。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-HZ-GUI-004",
    "name": "何知其人贵：官旺身旺",
    "topics": ["CAREER"],
    "category": "career.noble",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "strength.level", "op": "in", "value": ["STRONG", "VERY_STRONG"] },
      { "path": "groups.官煞.count", "op": "gte", "value": 1 },
      { "path": "groups.官煞.rooted", "op": "eq", "value": true },
      { "path": "tenGods.伤官.transparent", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 50,
    "then": { "title": "官星有理会", "textTemplate": "官星有根而身旺，不见伤官克官，属于“官星有理会”的情形，事业上有进取之象。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["事业"], "section": "career" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·五、何知章", "lineStart": 192, "lineEnd": 193, "quote": "何知其人贵？官星有理会。", "note": null },
      { "book": "原注滴天髓", "chapter": "六亲论·五、何知章", "lineStart": 193, "lineEnd": 193, "quote": "官旺身旺，印绶卫官", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-CS-QING-005",
    "name": "出身：清得尽时黄榜客",
    "topics": ["CAREER"],
    "category": "career.origin",
    "ruleType": "heuristic",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "pattern.status", "op": "eq", "value": "SUCCESS" },
      { "path": "pattern.name", "op": "ne", "value": "无格" }
    ] },
    "overrides": [],
    "priority": 30,
    "then": { "title": "格局清纯", "textTemplate": "格局成而少浊气，按《滴天髓》出身篇，清气是发达的重要条件。", "polarity": "POSITIVE", "level": null, "score": 1, "tags": ["事业", "出身"], "section": "career" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·二十六、出身", "lineStart": 310, "lineEnd": 310, "quote": "清得尽时黄榜客，虽存浊气亦中式。", "note": null }
    ],
    "status": "draft",
    "notes": "“清”的判定较主观，暂以格局成且无带忌近似，属于 heuristic。"
  }
]
```

### 6.3 婚姻（`rules/marriage.json`）

```json
[
  {
    "id": "ZPZQ-24-HQ-XI-001",
    "name": "妻宫为喜神则为美（男命）",
    "topics": ["MARRIAGE"],
    "category": "marriage.palace",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "MALE",
    "when": { "path": "pillars.dayZhi.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] },
    "overrides": [],
    "priority": 60,
    "then": { "title": "妻宫为喜用", "textTemplate": "日支（妻宫）为{pillars.dayZhi.mainTenGod}，属喜用，妻宫为美。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["婚姻", "妻宫"], "section": "palace" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1520, "lineEnd": 1520, "quote": "总之妻宫为喜神，则为美，妻宫为忌神，则为凶", "note": null },
      { "book": "子平真诠评注", "chapter": "二十三、论宫分用神配六亲", "lineStart": 1511, "lineEnd": 1511, "quote": "日支为妻宫", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-24-HQ-JI-002",
    "name": "妻宫为忌神则为凶（男命）",
    "topics": ["MARRIAGE"],
    "category": "marriage.palace",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "MALE",
    "when": { "path": "pillars.dayZhi.role", "op": "eq", "value": "UNFAVORABLE" },
    "overrides": [],
    "priority": 60,
    "then": { "title": "妻宫为忌", "textTemplate": "日支（妻宫）为{pillars.dayZhi.mainTenGod}，属忌神，妻宫不利，需结合妻星与岁运参看。", "polarity": "NEGATIVE", "level": null, "score": -2, "tags": ["婚姻", "妻宫"], "section": "palace" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1520, "lineEnd": 1520, "quote": "总之妻宫为喜神，则为美，妻宫为忌神，则为凶", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-24-QX-CHENG-003",
    "name": "妻星透干成局，主内助（男命）",
    "topics": ["MARRIAGE"],
    "category": "marriage.star",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "MALE",
    "when": { "all": [
      { "path": "groups.财.transparent", "op": "eq", "value": true },
      { "path": "groups.财.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "妻星成局", "textTemplate": "财星（妻星）透干而为喜用，即使日支无用，也主得内助。", "polarity": "POSITIVE", "level": null, "score": 1, "tags": ["婚姻", "妻星"], "section": "star" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1521, "lineEnd": 1521, "quote": "妻星者，干头之财也。妻透而成局，若官格透财、印多逢财、食伤透财为用之类，即坐下无用，亦主内助。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-24-HQ-CHONG-004",
    "name": "妻宫有用而坐下刑冲，得美妻而难偕老（男命）",
    "topics": ["MARRIAGE"],
    "category": "marriage.palace",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "MALE",
    "when": { "all": [
      { "path": "pillars.dayZhi.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] },
      { "any": [
        { "path": "pillars.dayZhi.clashed", "op": "eq", "value": true },
        { "path": "pillars.dayZhi.punished", "op": "eq", "value": true }
      ] }
    ] },
    "overrides": [],
    "priority": 65,
    "then": { "title": "妻宫逢刑冲", "textTemplate": "妻宫有用，但日支逢刑冲，有“得美妻而难偕老”之嫌，宜留意相处与岁运。", "polarity": "CAUTION", "level": null, "score": -1, "tags": ["婚姻", "妻宫"], "section": "palace" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1521, "lineEnd": 1521, "quote": "又有妻透成格，或妻宫有用而坐下刑冲，未免得美妻而难偕老。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-FQ-XI-005",
    "name": "喜神即是财神，其妻美而且富贵（男命）",
    "topics": ["MARRIAGE"],
    "category": "marriage.star",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "MALE",
    "when": { "all": [
      { "path": "groups.财.role", "op": "eq", "value": "USEFUL" },
      { "path": "groups.财.count", "op": "gte", "value": 1 }
    ] },
    "overrides": [],
    "priority": 50,
    "then": { "title": "喜神即财神", "textTemplate": "财为用神，即喜神就是财神，主妻美而且得力。", "polarity": "POSITIVE", "level": null, "score": 1, "tags": ["婚姻", "妻星"], "section": "star" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·一、夫妻", "lineStart": 178, "lineEnd": 178, "quote": "在率依财看妻，如喜神即是财神，其妻美而且富贵", "note": "原文“在率”疑为“大率”之误，摘录保留原字" }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-NM-FU-006",
    "name": "女命：官星明顺，夫贵而吉",
    "topics": ["MARRIAGE"],
    "category": "marriage.female",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "FEMALE",
    "when": { "all": [
      { "path": "tenGods.正官.transparent", "op": "eq", "value": true },
      { "path": "tenGods.七煞.transparent", "op": "eq", "value": false },
      { "path": "groups.官煞.count", "op": "lte", "value": 2 },
      { "path": "tenGods.伤官.transparent", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "官星明顺", "textTemplate": "女命官星（夫星）明顺，不混七煞、不被伤官，主夫缘较顺。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["婚姻", "女命"], "section": "star" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·六、女命章", "lineStart": 209, "lineEnd": 209, "quote": "局中官星明顺，夫贵而吉，理自然矣。", "note": null }
    ],
    "status": "draft",
    "notes": "女命章还列出官星太旺、太微等变例（以伤官、财、印为夫），后续补充。"
  }
]
```

### 6.4 子女（双流派，`rules/children.json`）

```json
[
  {
    "id": "ZPZQ-24-ZV-GONG-001",
    "name": "官煞派：时支为子息之宫，喜用聚于时支",
    "topics": ["CHILDREN"],
    "category": "children.palace",
    "ruleType": "composite",
    "school": "ZHENQUAN_GUANSHA",
    "gender": "ANY",
    "requiresHourPillar": true,
    "when": { "path": "pillars.hourZhi.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "子孙宫得力", "textTemplate": "时支为子孙宫，喜用聚于时支，子孙得力，晚运尤佳。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["子女", "子孙宫"], "section": "palace" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十三、论宫分用神配六亲", "lineStart": 1511, "lineEnd": 1511, "quote": "时支为子孙宫", "note": null },
      { "book": "子平真诠评注", "chapter": "二十三、论宫分用神配六亲", "lineStart": 1511, "lineEnd": 1511, "quote": "聚于时支者，子孙必得力，晚运尤佳。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-24-ZV-XING-002",
    "name": "官煞派：官煞为子星，子星为喜用（男命）",
    "topics": ["CHILDREN"],
    "category": "children.star",
    "ruleType": "composite",
    "school": "ZHENQUAN_GUANSHA",
    "gender": "MALE",
    "when": { "all": [
      { "path": "groups.官煞.count", "op": "gte", "value": 1 },
      { "path": "groups.官煞.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "子星为喜用", "textTemplate": "以官煞为子星，子星在局中为喜用，子息缘分较好。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["子女", "子星"], "section": "star" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1524, "lineEnd": 1524, "quote": "官煞者，子星也；时支者，子息之宫分也。配合喜忌，与论妻略同", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-24-ZV-SHIGAN-003",
    "name": "官煞派：时干有用，主子贵",
    "topics": ["CHILDREN"],
    "category": "children.hour",
    "ruleType": "composite",
    "school": "ZHENQUAN_GUANSHA",
    "gender": "ANY",
    "requiresHourPillar": true,
    "when": { "path": "pillars.hourGan.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] },
    "overrides": [],
    "priority": 50,
    "then": { "title": "时干有用", "textTemplate": "时干所透为喜用，即时干有用，主子贵。", "polarity": "POSITIVE", "level": null, "score": 1, "tags": ["子女"], "section": "hour" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1528, "lineEnd": 1528, "quote": "如财格而时干透食，官格而时干透财之类，皆谓时干有用，即使时逢死绝，亦主子贵，但不甚繁耳。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-ZV-SS-004",
    "name": "食伤派：以食伤为子，食伤为喜用（男命）",
    "topics": ["CHILDREN"],
    "category": "children.star",
    "ruleType": "composite",
    "school": "DITIAN_SHISHANG",
    "gender": "MALE",
    "when": { "all": [
      { "path": "groups.食伤.count", "op": "gte", "value": 1 },
      { "path": "groups.食伤.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "子星为喜用（食伤）", "textTemplate": "按《滴天髓》一系以食伤为子，食伤在局中为喜用，子息缘分较好。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["子女", "子星", "食伤派"], "section": "star" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十三、论宫分用神配六亲", "lineStart": 1513, "lineEnd": 1513, "quote": "《滴天髓征义》以印为父母，以食伤为子女，颇合于京焦之易，理论相通，无须拘执。", "note": "《子平真诠评注》转述《滴天髓征义》" },
      { "book": "子平真诠评注", "chapter": "二十四、论妻子", "lineStart": 1524, "lineEnd": 1524, "quote": "《滴天髓征义》以食伤为子，财为妻，财旺暗生官煞，即使四柱不明见子星，亦必多子", "note": "《子平真诠评注》转述《滴天髓征义》" }
    ],
    "status": "draft",
    "notes": "用户提供的《原注滴天髓》六亲论“二、子女”原文为“大率依官看子”（F1 第 181 行），食伤派依据来自 F2 对《滴天髓征义》的转述。"
  },
  {
    "id": "DTS-ZV-SS-JI-005",
    "name": "食伤派：食伤为忌或被夺（男命）",
    "topics": ["CHILDREN"],
    "category": "children.star",
    "ruleType": "composite",
    "school": "DITIAN_SHISHANG",
    "gender": "MALE",
    "when": { "any": [
      { "path": "groups.食伤.role", "op": "eq", "value": "UNFAVORABLE" },
      { "all": [
        { "path": "groups.食伤.transparent", "op": "eq", "value": true },
        { "path": "tenGods.偏印.transparent", "op": "eq", "value": true }
      ] }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "子星不利（食伤）", "textTemplate": "按食伤为子之说，食伤为忌或透偏印夺食，子息方面需多留意。", "polarity": "CAUTION", "level": null, "score": -1, "tags": ["子女", "子星", "食伤派"], "section": "star" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十三、论宫分用神配六亲", "lineStart": 1513, "lineEnd": 1513, "quote": "《滴天髓征义》以印为父母，以食伤为子女", "note": "《子平真诠评注》转述《滴天髓征义》" },
      { "book": "子平真诠评注", "chapter": "二十三、论宫分用神配六亲", "lineStart": 1513, "lineEnd": 1513, "quote": "总之以用神配六亲，更须察其宫分地位，以及喜忌，则大致不谬。", "note": null }
    ],
    "status": "draft",
    "notes": "“偏印夺食”作为食伤受损的条件，是依据十神生克关系的工程化表达，需审核。"
  },
  {
    "id": "DTS-ZV-GUAN-006",
    "name": "《原注滴天髓》子女：喜神即是官星，其子贤俊（男命，官煞派可用）",
    "topics": ["CHILDREN"],
    "category": "children.star",
    "ruleType": "composite",
    "school": "ZHENQUAN_GUANSHA",
    "gender": "MALE",
    "when": { "all": [
      { "path": "groups.官煞.count", "op": "gte", "value": 1 },
      { "path": "groups.官煞.role", "op": "eq", "value": "USEFUL" }
    ] },
    "overrides": [],
    "priority": 45,
    "then": { "title": "喜神即官星", "textTemplate": "喜神即是官星，主其子贤俊。", "polarity": "POSITIVE", "level": null, "score": 1, "tags": ["子女", "子星"], "section": "star" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·二、子女", "lineStart": 181, "lineEnd": 181, "quote": "大率依官看子。如喜神即是官星，其子贤俊", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-NM-ZV-007",
    "name": "女命：伤官清显，子贵而亲",
    "topics": ["CHILDREN"],
    "category": "children.female",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "FEMALE",
    "when": { "all": [
      { "path": "tenGods.伤官.transparent", "op": "eq", "value": true },
      { "path": "tenGods.伤官.role", "op": "in", "value": ["USEFUL", "FAVORABLE"] },
      { "path": "tenGods.正印.transparent", "op": "eq", "value": false }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "伤官清显", "textTemplate": "女命以食伤为子，伤官清显为喜用，主子贵而亲。", "polarity": "POSITIVE", "level": null, "score": 2, "tags": ["子女", "女命"], "section": "star" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·六、女命章", "lineStart": 209, "lineEnd": 209, "quote": "局中伤官清显，子贵而亲，不必言也。", "note": null }
    ],
    "status": "draft",
    "notes": "school 为 ANY：女命在两种流派下都按食伤看子女。"
  }
]
```

### 6.5 流年岁运（`rules/luck-year.json`）

```json
[
  {
    "id": "ZPZQ-25-LN-XI-001",
    "name": "行运助喜用为美运，流年亦同",
    "topics": ["YEAR"],
    "category": "luck.year",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "luck.supportsUseful", "op": "eq", "value": true },
      { "path": "year.supportsUseful", "op": "eq", "value": true }
    ] },
    "overrides": [],
    "priority": 60,
    "then": { "title": "运岁助喜用", "textTemplate": "大运与流年都扶助命中喜用，此年较为顺遂。", "polarity": "POSITIVE", "level": "GOOD", "score": 3, "tags": ["流年"], "section": "year" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十五、论行运", "lineStart": 1536, "lineEnd": 1536, "quote": "何为喜？命中所喜之神，我得而助之者是也。", "note": null },
      { "book": "子平真诠评注", "chapter": "二十五、论行运", "lineStart": 1534, "lineEnd": 1534, "quote": "故运中每运行一字，即必以此一字，配命中干支而统观之，为喜为忌，吉凶判然矣。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-25-LN-JI-002",
    "name": "行运逆喜用为忌",
    "topics": ["YEAR"],
    "category": "luck.year",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "any": [
      { "path": "luck.harmsUseful", "op": "eq", "value": true },
      { "path": "year.harmsUseful", "op": "eq", "value": true }
    ] },
    "overrides": [],
    "priority": 55,
    "then": { "title": "运岁伤喜用", "textTemplate": "{evidence}克伤命中用神或喜神，此年需多留意。", "polarity": "CAUTION", "level": "CAUTION", "score": -2, "tags": ["流年"], "section": "year" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十五、论行运", "lineStart": 1543, "lineEnd": 1543, "quote": "何谓忌？命中所忌，我逆而施之者是也。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "ZPZQ-25-LN-CHONG-003",
    "name": "运虽为喜而流年并冲，亦不为吉",
    "topics": ["YEAR"],
    "category": "luck.year",
    "ruleType": "composite",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "luck.supportsUseful", "op": "eq", "value": true },
      { "any": [
        { "path": "year.clashesLuck", "op": "eq", "value": true },
        { "path": "year.clashesUsefulPosition", "op": "eq", "value": true }
      ] }
    ] },
    "overrides": ["ZPZQ-25-LN-XI-001"],
    "priority": 70,
    "then": { "title": "喜运逢流年冲", "textTemplate": "大运虽为喜，但流年并冲，此年不为吉，宜稳守。", "polarity": "CAUTION", "level": "MIXED", "score": -1, "tags": ["流年"], "section": "year" },
    "citations": [
      { "book": "子平真诠评注", "chapter": "二十五、论行运", "lineStart": 1566, "lineEnd": 1566, "quote": "冲克须看喜忌，运喜而冲忌则轻，运忌而冲喜则重。更须推看流年，或运虽为喜而流年并冲，亦不为吉。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-SY-ZHONG-004",
    "name": "岁运：大运重地支，太岁重天干",
    "topics": ["YEAR"],
    "category": "luck.year",
    "ruleType": "heuristic",
    "school": "ANY",
    "gender": "ANY",
    "when": { "all": [
      { "path": "luck.zhiRole", "op": "eq", "value": "UNFAVORABLE" },
      { "path": "year.ganRole", "op": "in", "value": ["USEFUL", "FAVORABLE"] }
    ] },
    "overrides": [],
    "priority": 40,
    "then": { "title": "运忌岁喜", "textTemplate": "大运重地支，其支为忌；太岁重天干，其干为喜。运岁互见，吉凶相杂，宜分别看待。", "polarity": "NEUTRAL", "level": "MIXED", "score": 0, "tags": ["流年", "岁运"], "section": "year" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·二十八、岁运", "lineStart": 327, "lineEnd": 327, "quote": "大运譬所到之地，故重地支，未尝无天干。太岁譬所遇之人，故重天干，未偿无地支。", "note": null },
      { "book": "原注滴天髓", "chapter": "六亲论·二十八、岁运", "lineStart": 326, "lineEnd": 326, "quote": "休囚系乎运，尤系乎岁，战冲视孰降，和好视孰切。", "note": null }
    ],
    "status": "draft",
    "notes": null
  },
  {
    "id": "DTS-SY-CHONG-005",
    "name": "岁运相冲，看喜忌与胜负",
    "topics": ["YEAR"],
    "category": "luck.year",
    "ruleType": "heuristic",
    "school": "ANY",
    "gender": "ANY",
    "when": { "path": "year.luckRelation", "op": "eq", "value": "CHONG" },
    "overrides": [],
    "priority": 45,
    "then": { "title": "岁运相冲", "textTemplate": "流年与大运相冲，须看所冲之神为喜为忌、孰强孰弱，变动较大。", "polarity": "CAUTION", "level": "MIXED", "score": -1, "tags": ["流年", "岁运"], "section": "year" },
    "citations": [
      { "book": "原注滴天髓", "chapter": "六亲论·二十八、岁运", "lineStart": 326, "lineEnd": 326, "quote": "战冲视孰降，和好视孰切。", "note": null }
    ],
    "status": "draft",
    "notes": "F1 岁运篇对“何为冲”有细分（运冲岁、岁冲运，以及日主喜忌），后续可拆成多条。"
  }
]
```

---

## 7. 规则测试用例格式（`rules/tests/*.json`）

```json
[
  {
    "name": "官格成-命中",
    "ruleId": "ZPZQ-09-ZG-CHENG-001",
    "input": { "birth": { "calendarType": "PILLARS", "gender": "MALE", "pillars": { "year": "戊寅", "month": "甲子", "day": "甲辰", "hour": "甲戌" } }, "topic": "OVERALL" },
    "featuresOverride": { "pattern.name": "正官", "groups.财.transparent": true, "tenGods.伤官.transparent": false },
    "expectMatched": true
  }
]
```

- `featuresOverride` 可直接指定特征值，便于单独测试规则逻辑，不依赖旺衰、格局算法。
- 每条规则至少一条 `expectMatched: true` 和一条 `false`。
- 覆盖测试：构造同时命中败格与救应的特征，断言败格结论被移除。
- 流派测试：同一命盘分别以两种 `childrenSchool` 推算子女专项，断言只出现对应流派的规则。

## 8. 后续补充顺序（建议）

1. Phase 2：格局成败救应（八格）、流年、婚姻、子女双流派、财运。
2. Phase 3：事业（出身、地位）、父母（F1 第 184 行）、兄弟（F1 第 187 行）、健康（F1 疾病篇）、性情（F1 性情篇）。
3. 查表数据：人元司令分野表（F2 第 252–264 行）可直接录入；生旺死绝图（F2 第 170–200 行）已错位，按通行表录入并人工校对。
