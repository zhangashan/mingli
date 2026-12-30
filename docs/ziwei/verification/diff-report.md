# 紫微斗数后端排盘静态比对报告（diff-report）

- 复核时间：2026-12-31（UTC+8）。针对后端声明 D1–D5 已处理的版本。
- 比对对象：
  - backend/src/main/java/com/foresight/engine/ziwei/ZiweiChartEngine.java（2026-12-31 00:28）
  - backend/src/main/java/com/foresight/engine/ziwei/ZiweiTables.java、ZiweiConfig.java（与上次复核后未修改）
  - backend/src/test/java/com/foresight/engine/ziwei/ZiweiGoldenCasesTest.java（2026-12-31 00:28）
  - docs/ziwei/api-contract.md（2026-12-31 00:29）
- 方法：只读阅读源码，把后端排盘逻辑移植为 Python 镜像，再与 reference_anxing.py 生成的 golden-cases.json 比对。没有编译，没有运行 Maven 或服务，没有修改后端代码。
- 结论：**36 个默认用例和 23 组切换口径期望，共核对 3128 项，排盘结果差异为 0**。另对 2020–2025 年的 148 个月末及十五日日期做了农历/公历 23 时换日核对，参考脚本与后端镜像一致。原 GC01–GC28 的已有期望值未变；仅在每个用例中新增天伤、天使，并在原有 11 组切换口径期望中新增 solarDate 字段。

## 1. 上次问题 D1–D5 的处理状态

| 编号 | 原问题 | 状态 | 复核依据 |
|---|---|---|---|
| D1 | api-contract.md 第 2 节示例命盘错误 | **已处理**（第 2 节） | 第 2 节示例已改为土五局、身宫丑为福德宫，四化、十二宫、全部星曜、亮度、大小限与 GC01 逐项一致。第 3 节解读示例仍残留旧的“火六局”，另记为 D6。 |
| D2 | 农历输入时 ZI_START_23 不生效 | **已处理** | ZiweiChartEngine.java 54–65 行：农历转公历，加一天，再转回农历；solarDate 保留原始日期。与用户描述一致。参考脚本已同步。GC29–GC35 覆盖普通换日、跨月、跨年、进入闰月、闰月内十五至十六、离开闰月。 |
| D3 | 只传 hourBranch=子 无法区分早晚子时 | **已处理**（通过补充文档说明） | 行为未变：ZiweiChartEngine.java 33 行仍将未传的 hour 设为 hourIdx×2。api-contract.md 99、110 行明确说明按早子时处理，不换日。GC36 记录该行为。 |
| D4 | 晚子时时柱按次日日干、日柱仍为当日 | **已处理**（通过补充文档说明） | 行为未变：ZiweiChartEngine.java 91–92 行。api-contract.md 111 行明确记录 MIDNIGHT_0 下 dayGanZhi 为当日、hourGanZhi 按次日日干起，仅用于展示；ZI_START_23 下两者均按次日。 |
| D5 | 未安天伤、天使 | **已处理** | ZiweiChartEngine.java 178–180 行：天伤在交友宫（命宫 − 7），天使在疾厄宫（命宫 − 5），输出到 palaces[].miscStars，category=MISC。阳男、阴女、阳女、阴男均固定，不互换，与 rules-analysis 2.4 一致。 |

## 2. 新发现

### D6. 契约第 3 节解读示例仍写旧五行局（文档残留）

- docs/ziwei/api-contract.md 第 455 行，ReadingResult 示例的 summary 为“命宫在亥（火六局），共命中 28 条规则断语。”
- 该节请求体第 427–445 行与第 2 节相同，即 1995-06-15 14:30 男。正确五行局为**土五局**。
- 不影响排盘引擎。建议把该示例改为土五局。

### D7. 同步新用例后，后端测试需要相应调整（测试兼容性，不是排盘错误）

后端 ZiweiGoldenCasesTest.java 读取 backend/src/test/resources 下的 /ziwei/golden-cases.json 副本。本次新生成的 golden-cases.json 若直接复制过去：

1. 第 48–58 行固定断言 28 个用例、11 组切换口径；新文件为 **36 个用例、23 组切换口径**。
2. 第 35–36、110–115 行把天伤、天使从实际 starBranches 中排除，只单独检查宫名；新文件的 expected.starBranches 已包含这两颗星。同步后 starBranches 整体比较会失败。建议保留单独检查，同时把两颗星加入实际 starBranches；或者让验证逻辑兼容两星。
3. 所有切换口径期望新增的字段均可被当前 verify() 读取（solarDate、dayGanZhi、hourBranch 都是 ChartResult 字段）。用例顶层新增的 equivalentSolarCase 不在 expected 内，不影响比较。
4. lunarLateZiHourMatchesSolarAndGoldenCases 第 273–275 行读取 GC07、GC19、GC20 的第一个切换口径；这三个用例保持不变。

本次未修改后端，也未同步其后端测试资源。

## 3. 逐项对照

| 项目 | 后端位置（ZiweiChartEngine.java，另注除外） | 结果 |
|---|---|---|
| 历法换算、子时换日 | 36–79 行 | 公历、农历输入一致 |
| 命宫、身宫 | 97–98 行 | 一致 |
| 十二宫逆布、五虎遁宫干 | 101–109 行 | 一致 |
| 五行局 | 112–113 行；ZiweiTables.java BUREAU_GRID | 一致 |
| 十四主星、紫微起例 | 129–136 行；303–313 行 | 一致 |
| 辅星、煞星 | 138–155 行 | 一致 |
| 杂曜，含天伤、天使 | 158–180 行 | 一致 |
| 生年四化 | ZiweiTables.java SIHUA_DEFAULT、sihuaFor | 一致，默认庚阳武阴同、壬梁紫左武 |
| 大小限 | 186–231 行 | 一致 |
| 命主、身主、斗君 | 257–266 行 | 一致 |
| 闰月折算 | 331–338 行 | 一致，使用换日后的日期 |
| 亮度 | backend/src/main/resources/rules/ziwei/brightness.json | 上轮核对 240 格差异 0；本轮契约 GC01 中的亮度也一致 |

## 4. 仍存在的流派口径分歧

- 《全书》简体提取文本仍没有安星专章，安星依据主要为 M05。
- 大限、小限在《全书》正文与注文中有不同方向；默认采用从命宫起、阳男阴女顺行、阴男阳女逆行的大限，以及男顺女逆的小限。
- 庚、壬四化异说作为可选项保留。
- 天伤、天使：当前项目文档和后端都固定安置；所查资料未见互换之说。

## 5. 建议转告后端开发员

1. 同步新的 golden-cases.json，并按 D7 调整 ZiweiGoldenCasesTest.java。
2. 修正 D6 的契约解读示例文字。
