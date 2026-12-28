# Foresight 特征引擎 v2 规格

本文档供后端实现第二阶段特征引擎。规则库位于 `docs/phase2/rules/`。所有规则条件与文案占位符用到的特征路径，均在本文第 2 节特征索引中定义。

## 1. 接入说明

### 1.1 规则库加载

- `rules/manifest.json` 沿用现有 `RuleLoader` 格式：`ruleSetVersion`、`schemaVersion`、`sources`、`files`。
- 规则文件直接放在 `rules/` 下，`files` 中写相对文件名（如 `overall.json`）。原文副本放在 `rules/sources/`，摘要模板放在 `rules/templates/summary.json`。
- 后端需把 `RuleLoader.BOOKS` 扩充为四部：原注滴天髓、子平真诠评注、滴天髓阐微、渊海子平。
- 原有 28 条规则保留原 id，内容已按 v2 特征修订。
- 规则状态统一为 `reviewed`。

### 1.2 条件运算符

本阶段不新增运算符。继续使用 `all` / `any` / `not`、`{path, op, value}` 与 `{relation: {type, position, unresolvedOnly}}`。运算符为 `eq ne in notIn gt gte lt lte exists contains`。路径值为 null 时，比较结果为 false，`exists` 为 false。

### 1.3 计算顺序

1. 基础排盘、藏干、月令司令。
2. 刑冲会合及其解救（第 4 节）。
3. 五行力量与十神力量（第 5 节）。
4. 日主强弱（第 6 节）。
5. 调候（第 7 节）。
6. 格局、子格、外格（第 8 节）。
7. 用神、相神、喜忌（第 9 节）。
8. 成败状态、清浊、源流、形象、位置（第 10–11 节）。
9. 宫位、六亲、健康（第 12 节）。
10. 大运总览；流年报告时再计算岁运特征（第 13 节）。

### 1.4 约定

- 十神 `{X}`：比肩、劫财、食神、伤官、偏财、正财、七煞、正官、偏印、正印。
- 十神组 `{G}`：比劫、食伤、财、官煞、印。
- 五行 `{E}`：WOOD、FIRE、EARTH、METAL、WATER；中文名依次为木、火、土、金、水。
- 柱位 `{pos}`：year、month、day、hour。日干不计入十神。
- 角色 role：USEFUL、FAVORABLE、UNFAVORABLE、IDLE。下文“喜用”指 USEFUL 或 FAVORABLE，“忌”指 UNFAVORABLE。
- 缺时柱时，`pillars.hour*` 与依赖时柱的特征为 null 或 false；依赖时柱的规则已设 `requiresHourPillar: true`。
- 文案占位符所引用的路径，在该规则命中时必须非空。

## 2. 特征索引

| 路径 | 类型 / 取值 | 说明 |
| --- | --- | --- |
| `gender` | MALE / FEMALE | 沿用 |
| `dayMaster` | 十干 | 沿用 |
| `dayMasterElement` | 五行 | 沿用 |
| `hasHourPillar` | bool | 沿用 |
| `childrenSchool` | ZHENQUAN_GUANSHA / DITIAN_SHISHANG | 沿用，由报告请求写入 |
| `month.zhi` | 十二支 | 沿用 |
| `month.season` | SPRING / SUMMER / AUTUMN / WINTER | 沿用 |
| `month.seasonName` | 春 / 夏 / 秋 / 冬 | 季节中文名 |
| `month.rulingStem` | 十干 | 月令司令天干 |
| `month.rulingGroup` | 十神组 | `month.rulingStem` 对日主的十神组 |
| `climate` | COLD / HOT / NEUTRAL | 见第 7 节 |
| `climateInfo.moisture` | DRY / WET / BALANCED | 燥湿 |
| `climateInfo.urgent` | bool | 是否急需调候 |
| `climateInfo.satisfied` | bool | 调候是否已满足 |
| `climateInfo.needElementName` | 五行中文名 | 所需调候五行 |
| `climateInfo.seasonalFit` | GOOD / BAD / NEUTRAL | 四时五行宜忌 |
| `strength.score` | int 0–100 | 日主强弱分 |
| `strength.level` | VERY_STRONG / STRONG / BALANCED / WEAK / VERY_WEAK | 强弱等级 |
| `strength.month`、`strength.root`、`strength.stem` | number | 分项 |
| `strength.inSeason` | bool | 日主是否得令 |
| `elements.{E}.share` | number 0–100 | 五行力量占比 |
| `elements.{E}.present` | bool | 该五行是否出现 |
| `elements.{E}.significant` | bool | 该五行是否显著出现 |
| `elements.balance` | BALANCED / UNEVEN / EXTREME | 五行均衡度 |
| `elements.dominant` | 五行 | 最强五行 |
| `elements.dominantName` | 五行中文名 | |
| `elements.weakestName` | 五行中文名 | 已出现五行中最弱者 |
| `elements.overGeneration` | bool | 生扶太过反伤 |
| `elements.overGenerationName` | string | 如“水多木漂” |
| `stems.{干}.present` | bool | 某天干是否出现在天干或地支藏干中 |
| `tenGods.{X}.count` | int | 沿用：透干数 + 本气数 |
| `tenGods.{X}.stemCount` | int | 透干个数 |
| `tenGods.{X}.transparent` | bool | 沿用 |
| `tenGods.{X}.rooted` | bool | 沿用 |
| `tenGods.{X}.positions` | list | 沿用 |
| `tenGods.{X}.present` | bool | 是否出现 |
| `tenGods.{X}.active` | bool | 透干且未被合去 |
| `tenGods.{X}.combinedAway` | bool | 被合去 |
| `tenGods.{X}.floating` | bool | 透干而无根 |
| `tenGods.{X}.level` | NONE / WEAK / MODERATE / STRONG / EXCESS | 力量等级 |
| `tenGods.{X}.role` | role | 喜忌 |
| `tenGods.{X}.damaged` | bool | 受损 |
| `tenGods.dominant` | 十神 | 力量最强的十神 |
| `groups.{G}.count` | int | 沿用 |
| `groups.{G}.stemCount` | int | 透干个数 |
| `groups.{G}.transparent` | bool | 沿用 |
| `groups.{G}.rooted` | bool | 沿用 |
| `groups.{G}.present` | bool | |
| `groups.{G}.active` | bool | |
| `groups.{G}.combinedAway` | bool | |
| `groups.{G}.floating` | bool | |
| `groups.{G}.mixed` | bool | 偏正并透 |
| `groups.{G}.level` | NONE / WEAK / MODERATE / STRONG / EXCESS | |
| `groups.{G}.role` | role | |
| `pillars.{pos}Zhi.mainTenGod` | 十神 | 沿用 |
| `pillars.{pos}Zhi.group` | 十神组 | |
| `pillars.{pos}Zhi.role` | role | |
| `pillars.{pos}Zhi.clashed` | bool | 未解救之冲 |
| `pillars.{pos}Zhi.punished` | bool | 未解救之刑 |
| `pillars.{pos}Gan.mainTenGod` | 十神 | 不含日干 |
| `pillars.{pos}Gan.group` | 十神组 | |
| `pillars.{pos}Gan.role` | role | |
| `pillars.{pos}Gan.clashed`、`pillars.{pos}Gan.punished` | bool | 沿用 |
| `pattern.name` | 正官 / 七煞 / 财 / 印 / 食神 / 伤官 / 阳刃 / 建禄月劫 / 外格 | 格局 |
| `pattern.subtype` | string | 子格，见 8.4 |
| `pattern.mode` | SHUN / NI | 顺用 / 逆用 |
| `pattern.god` | 十神 | 取格之神 |
| `pattern.baseGod` | 十神 | 月令本气十神 |
| `pattern.changed` | bool | 用神变化 |
| `pattern.changeReason` | string | 透干 / 会支 |
| `pattern.changeEffect` | GOOD / BAD / NEUTRAL | 变化善否 |
| `pattern.isZaQi` | bool | 辰戌丑未月 |
| `pattern.purity` | PURE / MIXED / SINGLE | 用神纯杂 |
| `pattern.godDamaged` | bool | 取格之神受刑冲 |
| `pattern.godCombinedAway` | bool | 取格之神被合去 |
| `pattern.status` | SUCCESS / SUCCESS_WITH_FLAW / FAILURE_WITH_RESCUE / FAILURE / UNDETERMINED | 成败 |
| `pattern.grade` | HIGH / MID / LOW | 格局高低 |
| `pattern.reversal` | SUCCESS_TO_FAILURE / FAILURE_TO_SUCCESS / NONE | 因成得败 / 因败得成 |
| `pattern.auspiciousBreaks` | bool | 吉神破格 |
| `pattern.breaker` | 十神 | 破格之神 |
| `pattern.inauspiciousHelps` | bool | 凶神成格 |
| `pattern.outer` | 专旺 / 从财 / 从煞 / 从儿 / 化气 / 假从 / 假化 / null | 外格 |
| `pattern.outerName` | string | 外格名称 |
| `pattern.transformElementName` | 五行中文名 | 化气所化五行 |
| `pattern.trueGod` | bool | 真神得用 |
| `pattern.falseGod` | bool | 假神为用 |
| `usefulGod.tenGod` | 十神 | 用神 |
| `usefulGod.group` | 十神组 | |
| `usefulGod.methodName` | 格局 / 扶抑 / 调候 / 通关 / 从势 / 化气 | 取用方法 |
| `usefulGod.transparent` | bool | |
| `usefulGod.exposed` | bool | 吉神太露 |
| `usefulGod.strong` | bool | 用神有力 |
| `usefulGod.inSeason` | bool | 用神得令 |
| `usefulGod.balancedTemper` | bool | 刚柔相济 |
| `xiangShen.present` | bool | 相神存在 |
| `xiangShen.tenGod` | 十神 | 相神 |
| `xiangShen.damaged` | bool | 相神受损 |
| `harmful.overwhelming` | bool | 忌神过重 |
| `rel.chongCount` | int | 未解救的冲数 |
| `rel.combineCount` | int | 合的数量 |
| `rel.earthWar` | bool | 地战 |
| `rel.monthClashResolved` | bool | 月令刑冲被会合解救 |
| `rel.monthTombClash` | bool | 四墓月令逢冲 |
| `rel.dayMasterCombined` | bool | 日干逢合 |
| `rel.dayMasterCombineGod` | 十神 / null | 与日干相合之神 |
| `rel.harmfulCombinedAway` | bool | |
| `rel.usefulCombinedAway` | bool | |
| `rel.harmfulClashed` | bool | |
| `rel.usefulClashed` | bool | |
| `relations` | list | 沿用 |
| `relations.yearClashesMonth` | bool | 年支与月支直接相冲：年月两支之间存在 `CHONG` 关系（不论是否被会合解救）；用于迁移专项“年冲月令” |
| `layout.caiYinSeparated` | bool | 财印相隔 |
| `layout.shiYinSeparated` | bool | 食伤与印相隔 |
| `layout.caiBetweenShangGuan` | bool | 财居伤官与官之间 |
| `layout.caiYinCombined` | bool | 财印相合 |
| `layout.lateHarm` | bool | 时上为忌 |
| `layout.lateHelp` | bool | 时上为喜 |
| `layout.beginEndGood` | bool | 始终得所 |
| `layout.lifeHalves` | EARLY / LATE / EVEN | |
| `layout.lifeHalvesName` | 前半世 / 后半世 / 前后均衡 | |
| `layout.caiBeforeShang` | bool | 财先伤后 |
| `layout.shiBeforeCai` | bool | 食先财后 |
| `layout.yearHelpsMonth` | bool | 年气益月 |
| `layout.dayBranchGenerates` | bool | 日支生日干 |
| `flow.result` | GOOD / BLOCKED / NONE | 源流 |
| `flow.sourceName`、`flow.endName`、`flow.blockerName` | 十神组 | |
| `flow.bridge` | PRESENT / MISSING / NONE | 通关 |
| `flow.conflictName` | string | 如“官煞与日主” |
| `flow.bridgeName` | 十神组 | |
| `purity.level` | CLEAR / HALF / TURBID | 清浊 |
| `image.twoQi` | bool | 两气成象 |
| `image.twoQiName` | string | 如“木火” |
| `image.frameElement` | 五行 / null | 地支方局五行 |
| `image.selfFrame` | bool | 地支成日主之局 |
| `image.dominantForce` | bool | 气势已成 |
| `image.manyVsFew` | bool | 众寡悬殊 |
| `image.stemsUnrooted` | bool | 天全一气地不载 |
| `image.role` | JUN / CHEN / MU / ZI / NONE | 君臣母子象 |
| `image.woodMetal` | bool | 金木相持 |
| `image.waterFire` | bool | 水火相持 |
| `palaces.{pos}.damaged` | bool | 宫位受损 |
| `palaces.{pos}.harmsUseful` | bool | 宫位伤喜用 |
| `kin.spouse.group` | 十神组 | 配偶星 |
| `kin.spouse.state` | GOOD / BAD / NEUTRAL | |
| `kin.spouse.conflictsUseful` | bool | 配偶星与用神相克 |
| `kin.child.group` | 十神组 | 子女星 |
| `kin.child.state` | GOOD / BAD / NEUTRAL | |
| `kin.child.damaged` | bool | |
| `kin.childStage` | WANG / JUE / MID | 子星在时支的旺衰 |
| `health.organ` | string / null | 需留意的脏腑倾向 |
| `health.harmfulElementName` | 五行中文名 | |
| `health.targetElementName` | 五行中文名 | |
| `health.imbalance` | string / null | 五行偏颇代码 |
| `health.imbalanceName` | string | 如“木气过旺” |
| `luckOverview.quality` | GOOD / POOR / MIXED | 大运总览 |
| `luck.ganZhi` | 干支 | 当前大运 |
| `luck.ganTenGod`、`luck.zhiMainTenGod` | 十神 | 沿用 |
| `luck.zhiRole` | role | 沿用 |
| `luck.supportsUseful`、`luck.harmsUseful` | bool | 沿用 |
| `luck.falseGood`、`luck.falseBad` | bool | 似喜实忌 / 似忌实喜 |
| `luck.clashesMonth`、`luck.clashesUseful` | bool | |
| `luck.completesPattern`、`luck.changesPattern` | bool | 行运成格 / 变格 |
| `luck.revealedRole` | GOOD / BAD / NONE | 透清 |
| `luck.combinesAwayUseful`、`luck.combinesAwayHarmful` | bool | |
| `luck.patternFit` | GOOD / BAD / NEUTRAL | 本格取运喜忌 |
| `luck.bridges`、`luck.adjustsClimate` | bool | |
| `luck.stemBranch` | GAITOU / JIEJIAO / NONE | 盖头 / 截脚 |
| `luck.transition` | bool | 交运接木 |
| `year.gan`、`year.zhi` | 干 / 支 | 沿用 |
| `year.ganTenGod`、`year.zhiMainTenGod` | 十神 | 沿用 |
| `year.ganRole`、`year.zhiRole` | role | 沿用 |
| `year.supportsUseful`、`year.harmsUseful` | bool | 沿用 |
| `year.clashesUsefulPosition`、`year.clashesLuck`、`year.combinesLuck` | bool | 沿用 |
| `year.luckRelation` | ZHAN / CHONG / HE / HAO / NONE | 沿用 |
| `year.luckOutcome` | GOOD / BAD / NEUTRAL | 岁运关系的喜忌结果 |
| `year.tianKeDiChong` | bool | 天克地冲 |
| `year.dayOffendsYear` | bool | 日犯岁君 |
| `year.rescued` | bool | 有解救 |
| `year.zhengTaiSui` | bool | 征太岁 |
| `year.generatesLuck` | bool | 岁运相生 |
| `year.fuYin`、`year.fanYin` | bool | 伏吟 / 返吟 |

## 3. 查表层

### 3.1 地支藏干

沿用 `tables/hidden-stems.json`：子癸；丑己癸辛；寅甲丙戊；卯乙；辰戊乙癸；巳丙庚戊；午丁己；未己丁乙；申庚壬戊；酉辛；戌戊辛丁；亥壬甲。与《渊海子平》第 39 行《地支藏遁歌》一致。

### 3.2 月令司令

沿用《子平真诠评注》第 252–264 行的司令分野表（`tables/month-command.json`）：

| 月支 | 司令分段（天干+天数） |
| --- | --- |
| 寅 | 戊7 丙7 甲16 |
| 卯 | 甲10 乙20 |
| 辰 | 乙9 癸3 戊18 |
| 巳 | 戊5 庚9 丙16 |
| 午 | 丙10 己9 丁11 |
| 未 | 丁9 乙3 己18 |
| 申 | 戊10 壬3 庚17 |
| 酉 | 庚10 辛20 |
| 戌 | 辛9 丁3 戊18 |
| 亥 | 戊7 甲5 壬18 |
| 子 | 壬10 癸20 |
| 丑 | 癸9 辛3 己18 |

`month.rulingStem` 按出生距交节的天数落段；仅输入四柱时取月支本气。`month.rulingGroup` 为其对日主的十神组。

校核：《渊海子平》第 26–37 行《论天干地支暗藏总诀》的分段天数与上表不完全一致（例如申月作“立秋十日壬水涨；处暑十五庚金良”）。工程上以《子平真诠评注》为准，《渊海子平》仅作异文参考，不替换现表。

### 3.3 十二长生

沿用 `tables/twelve-stages.json` 的阳顺阴逆表。

### 3.4 季节

寅卯辰为春，巳午未为夏，申酉戌为秋，亥子丑为冬。

## 4. 刑冲会合与解救

现有 `RelationAnalyzer` 只要成员之一有合就解除冲刑害，过于宽松。v2 按《子平真诠评注》七、论刑冲会合解法调整：

1. 天干五合：仅相邻两干论合；隔位不论。日干与月干或时干相合记为 `rel.dayMasterCombined`，对方十神写入 `rel.dayMasterCombineGod`。日干之合不使对方“合去”。争合（两干争合一干）时，取与被合干相邻且有根者；仍相同则均不论合去。
2. 非日干之间的五合成立时，双方都视为被合住。某十神所有透干都被合住，则 `tenGods.{X}.combinedAway` 为 true。
3. 地支六合：相邻才算紧合；隔位为遥合，力量减半，不用于解冲。
4. 三合、三会：三字全为成局。半合须含旺支（子午卯酉）且相邻。成局若被紧贴的冲支冲旺支，则破局（《滴天髓阐微》第 537 行）。
5. 冲刑害的解救：参与冲刑害的某一支，若同时与另一支构成紧合（相邻六合或成局三合三会），且该合支不是冲刑害的另一方，则该冲刑害被解救。
6. `rel.chongCount`：未解救的冲的条数。`rel.combineCount`：成立的天干五合、相邻六合、三合、三会条数之和。
7. `rel.earthWar`：`rel.chongCount >= 2`，或一冲加一未解救之刑且涉及三支以上。
8. `rel.monthClashResolved`：月支参与的冲或刑被会合解救。
9. `rel.monthTombClash`：月支为辰戌丑未且参与冲。
10. `pillars.{pos}Zhi.clashed` / `punished` 只统计未解救者。
11. 喜忌确定后：
    - `rel.harmfulCombinedAway`：存在被合去的忌神。
    - `rel.usefulCombinedAway`：用神或相神被合去。
    - `rel.harmfulClashed`：忌神所在支被未解救之冲，且冲的另一方不是喜用。
    - `rel.usefulClashed`：用神或相神的根支被未解救之冲。

## 5. 五行与十神力量

### 5.1 力量权重

- 天干（不含日干）每个 1.0；被合住者乘 0.3。
- 地支：月支 3.0，日支 1.5，年支与时支各 1.0。
- 藏干分配：本气 0.6、中气 0.3、余气 0.1；只有一个藏干时取 1.0；两个藏干时按 0.7/0.3。
- 成局的三合三会：局中各支的力量改记为局五行，并整体乘 1.2。
- 被未解救之冲的地支乘 0.7。

五行力量计入日干 1.0；十神力量不计日干。

### 5.2 五行

- `elements.{E}.share`：该五行力量 / 五行总力量 × 100。
- `elements.{E}.present`：share > 0。
- `elements.{E}.significant`：该五行透干，或为某支本气，或 share ≥ 8。仅藏于中气、余气的微量五行不算显著出现，供“不见某五行”类调候规则使用。
- `elements.dominant`：share 最大者；`elements.dominantName` 为其中文名。
- `elements.weakestName`：已出现五行中 share 最小者的中文名。
- `elements.balance`：最大 share ≥ 45 或缺失五行 ≥ 2 为 EXTREME；最大 share ≤ 32 且五行俱全为 BALANCED；其余 UNEVEN。
- `elements.overGeneration`：生日主之五行（印）share ≥ 40 且日主五行 share < 20。`elements.overGenerationName` 依次为：土多金埋、火多土焦、木多火炽、水多木漂、金多水浊。
- `stems.{干}.present`：该天干出现在任意天干或任意藏干中。

### 5.3 十神

- `stemCount`：透干个数。
- `present`：透干，或为某支本气。仅藏于中气、余气者不计为 present。
- `active`：至少有一个透干未被合住。
- `floating`：透干且地支无同五行藏干。
- `level`：按十神力量占十神总力量的百分比。组的阈值：0 为 NONE；< 12 为 WEAK；12–25 为 MODERATE；25–40 为 STRONG；≥ 40 为 EXCESS。单个十神阈值取组阈值的 0.6 倍。present 为 false 时 level 为 NONE。
- `damaged`：该十神 present，且满足其一：被合去；其本气支被未解救之冲；克它的十神组 active 且 level 为 STRONG 或 EXCESS，而自身 level 不高于 MODERATE。
- `tenGods.dominant`：力量最大的十神。
- 组：`present`、`active` 取成员之或；`combinedAway` 为组有透干且全部被合住；`floating` 为组透干且无根；`mixed` 为组内两个十神同时 active。

## 6. 日主强弱

沿用现有 `strength.score` 的加权框架（月令、地支根、天干助），做三点修正：

1. 地支按 5.1 的修正后力量计算帮扶比例。
2. 天干助身只计未被合住的比劫与印。
3. 若日主在地支有禄、刃、长生之根，root 分项上调；完全无根则下调。

`strength.inSeason`：月支本气或 `month.rulingStem` 为比劫或印。

`strength.level` 沿用现有阈值配置。

## 7. 调候

- `climate`：冬月为 COLD，夏月为 HOT；其余季节若火 share ≥ 35 且水 < 10 为 HOT，水 share ≥ 35 且火 < 10 为 COLD，否则 NEUTRAL。
- `climateInfo.moisture`：燥 = 火 share + 未、戌的力量占比；湿 = 水 share + 辰、丑的力量占比。燥 ≥ 40 且湿 < 15 为 DRY；湿 ≥ 40 且燥 < 15 为 WET；否则 BALANCED。
- `climateInfo.urgent`：climate 非 NEUTRAL 或 moisture 非 BALANCED。
- 所需调候五行：COLD 或 WET 取火；HOT 或 DRY 取水。两者冲突时以 climate 为准。写入 `climateInfo.needElementName`；不急需时为 null。
- `climateInfo.satisfied`：不急需时为 true；急需时，所需五行透干且有根，或其 share ≥ 12。
- `climateInfo.seasonalFit`：按《子平真诠评注》第 132–155 行四时五行宜忌建立下表。所宜五行 share ≥ 12 且所忌五行 share < 25 为 GOOD；所忌五行 share ≥ 30 且所宜五行 share < 10 为 BAD；否则 NEUTRAL。

| 日主 | 春 宜/忌 | 夏 宜/忌 | 秋 宜/忌 | 冬 宜/忌 |
| --- | --- | --- | --- | --- |
| 木 | 火/金 | 水/火 | 水/土 | 火/水 |
| 火 | 木/水 | 水/木 | 木/水 | 木/水 |
| 土 | 火/木 | 水/火 | 火/金 | 火/水 |
| 金 | 土/水 | 水/木 | 火/土 | 火/水 |
| 水 | 土/水 | 金/火 | 金/土 | 火/金 |

## 8. 格局

### 8.1 取格

依据《子平真诠评注》八、论用神，十、论用神变化，十六、论杂气如何取用。

1. `pattern.baseGod` = 月支本气十神。
2. `pattern.isZaQi` = 月支为辰、戌、丑、未。杂气只是标记，不单独作为 `pattern.name`。
3. 先检查外格（8.3）。成立则 `pattern.name` = 外格。
4. 月令本气为比劫：阳干且月支为帝旺者取阳刃，否则取建禄月劫。杂气月若本气不透而其他非比劫藏干透干，按第 5 条杂气规则改取。
5. 其余月令：
   - 子午卯酉专气月：取本气。
   - 寅申巳亥四生月：默认取本气。这样可与薛相公命（甲申 壬申 乙巳 戊寅，仍作正官）等原书命例一致。
   - 辰戌丑未杂气月：以透干会支取用。本气透干取本气；本气不透而其他藏干透干，取透出者（同五行的另一天干透出亦视为透，如未中乙木而透甲）。多个透出时，优先与会支同五行者，其次 `month.rulingStem`，再按官煞、财、印、食伤的顺序。都不透也不成局则取本气。
   - 会支变化：月支参与成局且局五行与上述结果不同，且上述结果未透干时，取局五行对应十神（透干者优先，否则取与日主同阴阳者）。若上述结果已透干，则保留透干之格，会支作为带忌或辅助处理。
6. 取格之神写入 `pattern.god`。映射：正官→正官，七煞→七煞，正财/偏财→财，正印/偏印→印，食神→食神，伤官→伤官。
7. `pattern.changed` = `pattern.god` 与 `pattern.baseGod` 不同组或不同十神。`pattern.changeReason` 为“透干”或“会支”。
8. `pattern.changeEffect`：变化后的格局 status 为 SUCCESS 或 FAILURE_WITH_RESCUE 记 GOOD；为 FAILURE 记 BAD；其余 NEUTRAL。未变化时为 NEUTRAL。
9. `pattern.mode`：正官、财、印、食神为 SHUN；七煞、伤官、阳刃、建禄月劫为 NI；外格为 null。

示例：戊寅 甲子 甲辰 甲戌，甲木生子月，子中癸水为正印，按《子平真诠》取印格，不是建禄月劫。局中火不透干、无火本气支，仅寅藏丙、戌藏丁的微量火（`elements.FIRE.significant` 为 false），命中 `ZPZQ-14-DONGMU-070` 冬木逢水。

### 8.2 取格之神的状态

- `pattern.godDamaged`：月支被未解救之冲或刑。
- `pattern.godCombinedAway`：`pattern.god` 被合去。
- `pattern.purity`：月支藏干中透出的非比劫十神少于两个为 SINGLE；两个及以上时，若彼此相生或相制得宜（官印、财官、食财、煞印、伤印）为 PURE；若相战（官伤、财印、食枭、官煞混）为 MIXED。
- `pattern.trueGod`：用神五行与 `month.rulingStem` 或月支本气相同，且用神透干、未被合去。
- `pattern.falseGod`：用神五行不在月支藏干中，且非外格。

### 8.3 外格

按以下顺序判定，命中即止。`pattern.outerName` 默认等于 `pattern.outer`。

判定前先处理生扶：非日干之间的五合若化神得令，被合的比劫或印不再视为生扶；透干而无根、且坐支为所从之神的比劫或印，也不视为有效生扶。判定从财时，若日主为 VERY_WEAK，另容忍一位虚浮无根的透干印。

1. 化气：日干与相邻月干或时干五合；化神五行得月令（月支本气为化神五行，或月支参与化神方局）；日主无根；无克化神之五行透干。`pattern.transformElementName` 为化神五行。
2. 假化：日干五合且化神 share ≥ 35，但日主有微根或化神不得令。
3. 专旺：日主五行 share ≥ 55，地支成日主方局或三支以上同气，官煞不出现或为 WEAK 且不透。名称：木曲直、火炎上、土稼穑、金从革、水润下。
4. 从财：日主无根，无有效比劫与印，财 share ≥ 45。
5. 从煞：日主无根，无有效比劫与印，官煞 share ≥ 45，食伤不透。
6. 从儿：食伤 share ≥ 40 且为全局最强十神组；月支本气为食伤或月支参与食伤方局，且月支本气不为比劫；日主无强根（至多余气根）；印不出现；比劫至多一位透干且 level 不高于 WEAK；财 present 且 level ≥ MODERATE 以引通；官煞不透。不满足者按正格论。
7. 假从：strength 为 VERY_WEAK，财或官煞 share ≥ 40，尚有一处微弱的比劫或印（如余气根或一个无根透干）。

### 8.4 子格

`pattern.subtype` 按下列顺序取第一个满足者。外格的 subtype 等于 `pattern.outerName`。下文“透”指 active。

| 格局 | 子格判定顺序 |
| --- | --- |
| 正官 | 七煞透→官带煞；伤官透且印透→官带伤用印；财印皆透→官财印并用；财透→官用财；印透→官佩印；否则孤官 |
| 财 | 七煞透且印透→财用煞印；七煞透或被合→财带七煞；食神与印皆透→财用食印；正官透→财旺生官；伤官透→财带伤官；食神透→财用食生；印透→财格佩印；否则单用财 |
| 印 | 官煞混透→印官煞竞透；七煞透且食伤透→印用煞带伤食；七煞透→印用七煞；正官透且食伤透→印用官带伤食；正官透→印绶用官；财透→印绶遇财；食伤透→印用伤食；否则单用印 |
| 食神 | 七煞透且印透→食用煞印；七煞透→食神带煞；印透且财透→食神带印透财；印透→食神带印；财透→食神生财；否则单用食神 |
| 七煞 | 正官透→煞带正官；食伤透且财透且印透→七煞用财；食伤透→煞用食制；印透→煞用印绶；财透→七煞用财；劫财透或日坐刃→煞用刃当；否则煞无制 |
| 伤官 | 正官透→伤官用官；七煞透且印透→伤官用煞印；七煞透→伤官带煞；财印皆透→伤官兼用财印；印透→伤官佩印；财透→伤官用财；否则单用伤官 |
| 阳刃 | 官煞混透→阳刃官煞并出；正官透→阳刃用官；七煞透→阳刃用煞；财 present 且食伤透→阳刃用财；食伤透→阳刃用食伤；否则阳刃无制 |
| 建禄月劫 | 官煞混透→禄劫官煞并出；正官透且印 present→禄劫用官印护；正官透→禄劫用官财生；七煞透且食伤透→禄劫用煞食制；财 present（透干或 level ≥ MODERATE）且食伤透→禄劫用财带伤食；财透→禄劫用财；食伤透→禄劫用伤食；否则禄劫无用 |

## 9. 用神、相神与喜忌

### 9.1 用神

1. 外格：专旺取日主比劫（从势）；从财取财、从煞取官煞、从儿取食伤、假从取所从之神（从势）；化气、假化取化神五行对应十神（化气）。
2. `climateInfo.urgent` 且所需调候五行 present 并有根：取该五行对应十神（调候）。
3. `flow.bridge` 为 PRESENT：取通关之神（通关）。例外：印与食伤相持时，若财透（active），或日主身旺且财 present，改取财制印护食伤（扶抑）。通关判定只依赖十神组力量，可在取用前计算。
4. 其余按子格取用（格局）：
   - 顺用格（正官、财、印、食神）以 `pattern.god` 为用神；若该神为 EXCESS 或日主为 VERY_WEAK，则改用扶抑。
   - 逆用格以制化之神为用神：七煞取食神或印，伤官取财或印，阳刃与建禄月劫取官煞、财或食伤。
5. 无法确定时沿用扶抑（扶抑）。

`usefulGod.methodName` 记录所用方法。`usefulGod.group` 为用神所在组。

### 9.2 相神

相神是辅助用神成格的十神，按子格取：官用财取财；官佩印、官带伤用印取印；财旺生官取正官；财用食生取食神；财格佩印取印；财带伤官取伤官；财带七煞取食神；财用煞印取印；印绶用官取正官；印用伤食取食伤；印用七煞取七煞；印绶遇财取财；食神生财取财；食神带煞取七煞；食用煞印取印；食神带印透财取财；煞用食制取食神；煞用印绶取印；七煞用财取财；伤官用财取财；伤官佩印取印；伤官用煞印取印；伤官带煞取七煞；伤官用官取正官；阳刃用官取正官；阳刃用煞取七煞；禄劫用官取正官；禄劫用财取财；禄劫用伤食取食伤。

若相神与用神相同，则改取生扶或护卫用神的另一透干十神。找不到则 `xiangShen.present` 为 false。

`xiangShen.damaged`：相神被合去，或其根支被冲，或克相神之神 active 且 level ≥ STRONG。

### 9.3 喜忌

- 用神组为 USEFUL。
- 相神组为 FAVORABLE；无相神时取生用神之组。
- 克用神之组为 UNFAVORABLE。身旺时比劫、印为 UNFAVORABLE；身弱时克泄耗过重者为 UNFAVORABLE。外格中逆势之神为 UNFAVORABLE。
- 其余为 IDLE。
- 单个十神的 role 默认继承组；官煞混杂时，被取用的一方为喜用，另一方为 UNFAVORABLE。

### 9.4 用神属性

- `usefulGod.transparent`：用神透干。
- `usefulGod.strong`：用神组 level 为 MODERATE 或 STRONG，有根，未被合去且根支未被冲。
- `usefulGod.inSeason`：月支本气或司令天干与用神同五行或生用神。
- `usefulGod.exposed`：用神透干，且无相神护卫，或用神组 stemCount ≥ 2。
- `usefulGod.balancedTemper`：阳干日主身旺而得食伤或正官调剂，或阴干日主身弱而得印比扶助，且 pattern.status 为 SUCCESS。
- `harmful.overwhelming`：某一 UNFAVORABLE 组 level 为 STRONG 或 EXCESS，且制化它的组不 active。

## 10. 成败、高低与反转

### 10.1 pattern.status

引擎按与 `overall.json` 中成败救应规则相同的条件计算：

- 命中救应条件 → FAILURE_WITH_RESCUE。
- 命中败格条件且无救应、无调候例外 → FAILURE。
- 命中带忌条件 → SUCCESS_WITH_FLAW。
- 命中成格条件 → SUCCESS。
- 外格：真外格为 SUCCESS，假从假化为 SUCCESS_WITH_FLAW。
- 其余 UNDETERMINED。

建议把这些条件抽成同一份内部判定表，避免引擎状态与规则结论不一致。

### 10.2 其他

- `pattern.grade`：SUCCESS 且 usefulGod.strong 且相神无破为 HIGH；FAILURE 或用神无力为 LOW；其余 MID。
- `pattern.reversal`：若因会合导致救应之神被合去或化为忌神，记 SUCCESS_TO_FAILURE；若忌神被合去或会合后化为喜用，记 FAILURE_TO_SUCCESS；否则 NONE。
- `pattern.breaker`：导致 FAILURE 或 SUCCESS_WITH_FLAW 的十神。
- `pattern.auspiciousBreaks`：breaker 为正财、偏财、正官、正印或食神。
- `pattern.inauspiciousHelps`：status 为 SUCCESS 或 FAILURE_WITH_RESCUE，且相神为七煞、伤官、偏印或劫财。

## 11. 位置、源流、清浊、形象

### 11.1 位置 layout

- `caiYinSeparated`：财与印都透，且不相邻，或中间隔有官煞。
- `shiYinSeparated`：食伤与印都透且不相邻。
- `caiBetweenShangGuan`：财透，且财所在柱位于伤官与正官之间，或财与二者之一相邻。
- `caiYinCombined`：财与印两干相合。
- `lateHarm`：时干与时支均为忌。
- `lateHelp`：时干或时支为喜用，且另一不为忌。
- `beginEndGood`：时支为喜用，且年月无忌神克时支。
- `lifeHalves`：年月喜用数减忌数记前段，日时记后段；前段高 2 以上为 EARLY，后段高 2 以上为 LATE，否则 EVEN。
- `caiBeforeShang`：财透于年或月，伤官透于时。
- `shiBeforeCai`：食神透于年或月，财透于时。
- `yearHelpsMonth`：年支生月支或与月支同气，或年干生月干。
- `dayBranchGenerates`：日支本气五行生日干五行。

### 11.2 源流 flow

- 以 level 最高的组为源头 `flow.sourceName`，沿相生顺序（比劫→食伤→财→官煞→印→比劫）前进，下一组 present 即继续，直到下一组缺失，停止处为 `flow.endName`。
- 若链条中途有某组被另一 active 且更强的组克制，记 BLOCKED，`flow.blockerName` 为克制者。
- 否则若终点为喜用且链条长度 ≥ 2，记 GOOD；其余 NONE。
- 通关：存在两组相克且都 ≥ STRONG 时，取两者之间的通关组（官煞克比劫取印，比劫克财取食伤，食伤克官煞取财，财克印取官煞，印克食伤取比劫）。通关组 present 且 level ≥ MODERATE 为 PRESENT，否则 MISSING；无对峙为 NONE。`flow.conflictName` 形如“官煞与比劫”，`flow.bridgeName` 为通关组。

### 11.3 清浊 purity

计分：pattern.status 为 SUCCESS +2，FAILURE −2；无官煞混杂 +1；无未解救冲 +1；用神有力 +1；忌神 active 且 ≥ STRONG −2；财印或食伤印相邻相战 −1。≥ 3 为 CLEAR，≤ −1 为 TURBID，其余 HALF。

### 11.4 形象 image

- `twoQi`：最强两个五行合计 share ≥ 85，且各 ≥ 30。`twoQiName` 为二者中文名拼接。
- `frameElement`：地支成局的三合或三会五行；无则 null。
- `selfFrame`：frameElement 等于日主五行。
- `dominantForce`：dominant share ≥ 50。
- `manyVsFew`：dominant share ≥ 45，且与其相克的某五行 share 在 0 到 10 之间（不含 0）。
- `stemsUnrooted`：三个以上天干同五行，且地支无该五行根。
- `role`：比劫组 ≥ STRONG 且日主身旺时，若财为 WEAK 且其余克泄耗组不更强，取 JUN；官煞为 WEAK 取 CHEN；食伤为 WEAK 取 MU；印为 WEAK 取 ZI；否则 NONE。
- `woodMetal`：木、金 share 均 ≥ 25。
- `waterFire`：水、火 share 均 ≥ 25。

## 12. 宫位、六亲与健康

### 12.1 宫位

- `palaces.{pos}.damaged`：该支有未解救的冲或刑。
- `palaces.{pos}.harmsUseful`：该柱天干或地支本气为忌，且克用神。

### 12.2 配偶星

- 男命：`kin.spouse.group` = 财。
- 女命按《原注滴天髓》第 209 行：官煞 EXCESS 且食伤 present → 食伤；官煞 WEAK 且财 present → 财；比劫 ≥ STRONG 且无官煞 → 食伤；食伤 ≥ STRONG 且无财无官煞 → 印；否则官煞。
- `kin.spouse.state`：该组为喜用且 present、未受损为 GOOD；为忌或受损为 BAD；其余 NEUTRAL。
- `kin.spouse.conflictsUseful`：配偶星 present，且与用神组相克。

### 12.3 子女星

- 男命：`childrenSchool` 为 ZHENQUAN_GUANSHA 时取官煞（无官煞时取财）；为 DITIAN_SHISHANG 时取食伤。该组特征在写入 childrenSchool 时同步计算。
- 女命：食伤 EXCESS 且印 present → 印；食伤 WEAK 且比劫 present → 比劫；印 ≥ STRONG 且无食伤 → 财；财 ≥ STRONG 且泄食伤 → 比劫；否则食伤。
- `kin.child.damaged`：子女星组被合去、其本气支被冲，或克它的组 active 且 ≥ STRONG。
- `kin.child.state`：喜用且未受损为 GOOD；为忌或受损为 BAD；其余 NEUTRAL。
- `kin.childStage`：取子女星组中与日主同阴阳的天干，查其在时支的十二长生。长生、冠带、临官、帝旺为 WANG；死、墓、绝为 JUE；其余 MID。

### 12.4 健康

健康特征只用于“健康倾向/需留意”文案，不作为医学诊断。

- `health.organ`：取最强的 UNFAVORABLE 组对应五行 A，若 A share ≥ 25，且 A 所克五行 B present、B share < A share，则 B 对应脏腑：木→肝，火→心，土→脾，金→肺，水→肾。`health.harmfulElementName` 为 A，`health.targetElementName` 为 B。不满足时为 null。
- `health.imbalance`：某五行 share ≥ 40 记 `<E>_EXCESS`，名称为“X气过旺”；否则某五行缺失记 `<E>_LACK`，名称为“X气不足”；都没有则为 null。

## 13. 岁运

### 13.1 大运总览

`luckOverview.quality` 在基础特征中计算，供事业等非流年主题使用。取起运后前六步大运，统计 `luck.patternFit`：GOOD 数 ≥ 4 为 GOOD；BAD 数 ≥ 4 为 POOR；其余 MIXED。无大运数据时为 MIXED。

### 13.2 本格取运表 luck.patternFit

依据《子平真诠评注》各格取运篇。以大运地支本气十神组为主、天干为辅：地支属喜且天干不属忌为 GOOD；地支属忌为 BAD；地支中性时看天干。其余 NEUTRAL。

| 子格 | 喜 | 忌 | 出处 |
| --- | --- | --- | --- |
| 官用财 | 身弱：印、比劫；身旺：财、官煞 | 食伤 | 1733 |
| 官佩印 | 身旺：财、食伤；身弱：比劫、印 | 身弱：财 | 1735 |
| 官财印并用 | 官煞、比劫 | 食伤 | 1727–1728 |
| 官带伤用印 | 官煞、印 | 财 | 1740 |
| 官带煞 | 食伤、财 | 七煞 | 1747 |
| 孤官 | 财、印 | 食伤 | 1727 |
| 财旺生官 | 比劫、印 | 七煞、伤官 | 1789 |
| 财用食生 | 身弱：比劫；身旺：财、食伤 | 正官、印 | 1797 |
| 财格佩印 | 官煞、印 | 食伤 | 1802 |
| 财用食印 | 财轻：财、食伤；身轻：比劫、印 | 正官 | 1814 |
| 财带伤官 | 财、食伤 | 七煞、印 | 1820 |
| 财带七煞 | 食伤、比劫 | 财 | 1825 |
| 财用煞印 | 印 | 财 | 1834 |
| 单用财 | 身弱：比劫、印；身旺：食伤、财 | 身弱：财 | 1841 |
| 印绶用官 | 财、食伤 | 比劫 | 1876 |
| 印用官带伤食 | 官煞、印 | 食伤 | 1879 |
| 印用伤食 | 财、食伤 | 正官 | 1887 |
| 印用七煞 | 食伤、比劫 | 财 | 1892 |
| 印用煞带伤食 | 比劫、印、食伤 | 正官、财 | 1901 |
| 印绶遇财 | 印轻：比劫、印；印重：财、食伤 | 相反者 | 1907 |
| 印官煞竞透 | 食伤、印、比劫 | 财、官煞 | 1916 |
| 单用印 | 身旺：食伤、财；身弱：官煞、比劫 | 相反者 | 1876 |
| 食神生财 | 身弱：比劫；身旺：财、食伤 | 官煞 | 1966 |
| 食用煞印 | 印、比劫 | 财 | 1986 |
| 食神带煞 | 印、食伤 | 财 | 1993 |
| 食神带印 | 财、食伤 | 印、官煞 | 2008 |
| 食神带印透财 | 财、食伤 | 印、官煞 | 2017 |
| 单用食神 | 财 | 印 | 1966 |
| 煞用食制 | 煞重：食伤；食重：官煞；身弱：比劫 | 印、正官 | 2065 |
| 煞用印绶 | 印、比劫 | 财 | 2074 |
| 七煞用财 | 财、食伤 | 印、比劫 | 2086 |
| 煞带正官 | 比劫、食伤 | 印 | 2096 |
| 煞用刃当 | 煞轻：官煞；煞重：食伤、印 | 正官 | 2105 |
| 煞无制 | 食伤、印 | 财 | 2066 |
| 伤官用财 | 身弱：印、比劫；身旺：财、食伤 | 官煞 | 2138 |
| 伤官佩印 | 官煞、印 | 财 | 2147 |
| 伤官兼用财印 | 财多：印；印多：财 | 相反者 | 2154 |
| 伤官用煞印 | 印、食伤 | 财、正官 | 2166 |
| 伤官带煞 | 印、食伤 | 财 | 2172 |
| 伤官用官 | 财、印 | 食伤 | 2182 |
| 单用伤官 | 财、印 | 官煞 | 2138 |
| 阳刃用官 | 官煞、财 | 食伤 | 2210 |
| 阳刃用煞 | 煞轻：官煞；煞重：比劫、印 | 相反者 | 2213 |
| 阳刃官煞并出 | 食伤、比劫 | 财、官煞 | 2229 |
| 阳刃用财 | 食伤、财 | 比劫 | 2236 |
| 阳刃用食伤 | 财、食伤 | 印 | 2236 |
| 阳刃无制 | 官煞、食伤 | 比劫 | 2210 |
| 禄劫用官印护 | 财 | 七煞 | 2265 |
| 禄劫用官财生 | 印、财 | 食伤、七煞 | 2272 |
| 禄劫用财带伤食 | 财食重：印；财食轻：财、食伤 | 正官 | 2282 |
| 禄劫用财 | 食伤、财 | 比劫 | 2283 |
| 禄劫用煞食制 | 食重：官煞；煞重：食伤 | 印 | 2299 |
| 禄劫用伤食 | 财 | 印、正官 | 2315 |
| 禄劫官煞并出 | 食伤、比劫 | 财、官煞 | 2325 |
| 禄劫无用 | 食伤、财 | 比劫 | 2315 |
| 专旺 | 比劫、食伤 | 官煞 | 2376–2383 |
| 从财 | 食伤、财 | 比劫、印 | 2412 |
| 从煞 | 财、官煞 | 食伤、比劫 | 2418 |
| 从儿 | 食伤、财 | 官煞、印 | 2442 |
| 化气 | 化神五行及生化神者 | 克化神者 | 2347 |
| 假从 | 所从之神及生之者 | 比劫、印 | 滴天髓阐微 2300 |
| 假化 | 化神五行 | 克化神者 | 原注滴天髓 239 |

### 13.3 大运特征

- `luck.ganZhi`：当前大运干支。
- `luck.falseGood`：`luck.supportsUseful` 为真，但运干合去喜用，或正官格逢七煞运。
- `luck.falseBad`：`luck.harmsUseful` 为真，但原局有制化该运神的喜用 active（如官格逢伤运而原局透印，财格逢煞运而原局透食）。
- `luck.clashesMonth`：运支冲月支。
- `luck.clashesUseful`：运支冲用神或相神的根支。
- `luck.completesPattern`：原局 status 为 UNDETERMINED 或 SUCCESS_WITH_FLAW，且运干支补足该格所缺的相神。
- `luck.changesPattern`：运支与月支成局并改变取格五行，或运干透出原局所藏忌神且原局为 SUCCESS。
- `luck.revealedRole`：运干与原局某中气或余气藏干相同且原局未透该干；该干为喜用记 GOOD，为忌记 BAD，否则 NONE。
- `luck.combinesAwayUseful` / `combinesAwayHarmful`：运干与原局喜用 / 忌神天干五合。
- `luck.bridges`：`flow.bridge` 为 MISSING，且运干或运支属 `flow.bridgeName`。
- `luck.adjustsClimate`：`climateInfo.urgent` 且未满足，运干或运支为所需调候五行。
- `luck.stemBranch`：运支为喜用而运干克运支为 GAITOU；运干为喜用而运支克运干或运干在运支处绝地为 JIEJIAO；否则 NONE。
- `luck.transition`：目标年为大运交接年，且前运支到本运支为丑→寅、辰→巳、未→申、戌→亥，或前运干到本运干为癸→甲。

### 13.4 流年特征

- `year.luckOutcome`：
  - CHONG、ZHAN：喜用一方力量占优或有原局解救为 GOOD；喜用一方受克为 BAD。
  - HE：合起喜用为 GOOD；合去喜用或合起忌神为 BAD。
  - HAO：同类之神为喜用为 GOOD，为忌为 BAD。
  - 其余 NEUTRAL。
- `year.tianKeDiChong`：流年干支与大运或日柱天干相克且地支相冲。
- `year.dayOffendsYear`：日干克流年天干。
- `year.rescued`：原局有克日主之官煞透干，或有食伤透干泄日主，或有天干合日主。
- `year.zhengTaiSui`：日柱或大运与流年干相克且支相冲，或支相冲且干相克。
- `year.generatesLuck`：流年天干生大运天干或大运天干生流年天干。
- `year.fuYin`：流年干支与原局某柱或大运干支相同。
- `year.fanYin`：流年干支与原局某柱天克地冲。

《渊海子平》第 82 行仅列“伏吟返吟”之名，以上采用通行子平定义。四部原文均无“岁运并临”条目，本阶段不设该规则。

## 14. 不纳入的内容

神煞（阳刃作为月令格局保留，但不做神煞模块）、日贵、日德、魁罡、金神、小儿关煞、死期断语、按官杀个数机械推算子女数，均不进入特征与规则。
