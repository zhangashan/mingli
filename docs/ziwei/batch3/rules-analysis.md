# 紫微斗数第三批规则分析（阶段二草案）

- 时间：2026-12-30（北京时间）
- 规范：rule-schema.md、xiaoliuren/README.md、backend/src/main/resources/rules/（含 content/categories.json）
- 产出：rules-draft.json、source-excerpts.txt；不改线上规则与代码

## 1. 资料角色

| 编号 | 角色 | 用法 |
|---|---|---|
| B3-M01 | 现代研究：十四主星飞躔十二宫 | 星曜×十二宫规则矩阵；断语归纳改写；citations 无原文 quote |
| 清晰版《紫微斗数全书》 | 古籍原典 | 卷目/安星/赋文/格局目录；抽样 OCR 进 source-excerpts；全量 OCR 待后续 |

## 2. 规则对象约定

字段与 rule-schema 一致。紫微扩展：
- when 路径草案：ziwei.palaces.<宫>.hasStar + op contains + value 星名
- school=ANY；ruleType 多为 heuristic；status=draft
- 额外：contentCategories、meta
- id：ZW-B3M01-<星码>-<宫码>-<序号>

## 3. 星曜×十二宫矩阵（B3-M01）

- 主星：14；宫位：12；有专节单元格：163/168
- 草案规则：325 条（每格最多主述+注 2 条）
- 缺失专节：5 [{"star": "紫微", "palace": "田宅宫"}, {"star": "太阳", "palace": "财帛宫"}, {"star": "武曲", "palace": "交友宫"}, {"star": "武曲", "palace": "父母宫"}, {"star": "天梁", "palace": "交友宫"}]

### 覆盖表（Y=已抽出专节）

| 星曜 | 命 | 兄弟 | 夫妻 | 子女 | 财帛 | 疾厄 | 迁移 | 交友 | 官禄 | 田宅 | 福德 | 父母 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 紫微 | Y | Y | Y | Y | Y | Y | Y | Y | Y | · | Y | Y |
| 天机 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 太阳 | Y | Y | Y | Y | · | Y | Y | Y | Y | Y | Y | Y |
| 武曲 | Y | Y | Y | Y | Y | Y | Y | · | Y | Y | Y | · |
| 天同 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 廉贞 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 天府 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 太阴 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 贪狼 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 巨门 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 天相 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 天梁 | Y | Y | Y | Y | Y | Y | Y | · | Y | Y | Y | Y |
| 七杀 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |
| 破军 | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y | Y |

辅星未单独成章；多在会照条件中出现。

## 4. 清晰版《全书》卷目/安星/赋文/格局

依据目录 OCR（有噪声，非正式校定）：

### 卷目
- 卷一：太微赋、形性赋、星垣论、斗数准绳/发微、增补太微赋、诸星问答、骨髓赋、女命骨髓赋、富贵贫贱十等、十二宫得地/失陷诸论、定富贵贫贱杂局、安身命与诸星安星诀等
- 卷二：流年类安星、大小限/童限、命主身主等
- 卷三：谈星要论、入格、格星高下、男女/小儿命、大限小限太岁、阴骘延寿、羊陀送并、七杀重逢、立命行限、诸星同垣等
- 卷四：古今富贵贫贱天寿命图、批命等

### 安星法
目录含安身命、十二宫、南北斗、昌曲辅弼魁钺天马禄存羊陀火铃四化空劫天刑天姚三台八座龙池凤阁台辅封诰十二长生红鸾天喜斗君天德月德飞天三杀截路旬空大小限流禄羊陀等。本阶段只固定目录与抽样，不硬编口诀全文。

### 核心赋文
已抽样 OCR《太微赋》《形性赋》《星垣论》起首，见 source-excerpts.txt。

### 格局
目录见入格、得地合格/失陷破格、定局等；全量 OCR 后再做格局规则草案。

## 5. 敏感旧说/内容显示控制

类别来源 categories.json：SHENSHA CHILD_SHA DEATH_DATE FEMALE_NEGATIVE KIN_HARM GAMBLING_FINANCE HEALTH FETAL_SEX MODERN_ANNOTATION DISASTER OTHER

| 类别 | 命中规则数 |
|---|---:|
| DEATH_DATE | 5 |
| FEMALE_NEGATIVE | 5 |
| KIN_HARM | 74 |
| HEALTH | 18 |
| DISASTER | 12 |
| CHILD_SHA | 1 |
| FETAL_SEX | 2 |
| GAMBLING_FINANCE | 5 |
| OTHER | 1 |
| SHENSHA | 0 |
| MODERN_ANNOTATION | 0 |

B3-M01 对外应按现代著作匿名改写；上表为其内容触发的旧说风险类。古籍赋文全量 OCR 后同样打标。

## 6. 后续
1. 审核改写断语；补会照复合 when
2. 回看缺失 5 格邻段
3. 全书全量 OCR 与 batch1 简体本异文对照
4. 引擎实现 ziwei.palaces.*.hasStar 后再升 reviewed
