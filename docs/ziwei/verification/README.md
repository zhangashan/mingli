# 紫微斗数排盘校验（verification）

本目录存放紫微斗数标准命盘校验资料。所有文件均为 UTF-8 无 BOM。未修改 backend/、frontend/ 或其他目录。

## 文件

| 文件 | 内容 |
|---|---|
| anxing-tables.md | 安星查表：命身宫、五虎遁、五行局、紫微起例（五行局 × 生日）、天府与十四主星、禄存/羊陀/魁钺、四化及庚壬异说、月系星、时系星、火铃/天马/小限起点、命主身主、大小限与斗君、闰月与子时、亮度表、杂曜。每张表注明出处。 |
| reference_anxing.py | 独立推算脚本，不调用后端代码。golden-cases.json 的期望值全部由它算出。 |
| golden-cases.json | 36 个标准命盘，含输入、默认口径期望、部分口径切换后的期望。 |
| golden-cases.md | 同一批用例的人工核对版。 |
| diff-report.md | 与后端 ZiweiChartEngine / ZiweiTables 的静态比对结果。 |
| vendor/ | 农历换算库 lunar_python 1.5.2（MIT，6tail，与后端 cn.6tail:lunar 同源）与 lunardate 0.2.2（交叉核对用），便于脚本离线运行。 |

## 依据

1. 《紫微斗数全书》简体版提取文本（batch1/extracted/紫微斗数全书-简体版.txt）。该文本从“紫微在十二宫命垣吉凶诀”开始，注明“起自98页”，**没有安星、起例专章**。可直接引用的是大限专论、小限专论、太岁专论、斗君专论、大限顺逆起始之论。
2. batch1/rules-analysis.md 第 2 节与 batch1/rules-draft.json 的 tables。安星步骤来自第一批现代资料 M05，rules-analysis 写明尚未与扫描本《全书》核对。
3. docs/ziwei/api-contract.md 的默认口径。

## 采用的口径

| 事项 | 默认 | 可切换 |
|---|---|---|
| 年界 | 农历正月初一，不用立春 | — |
| 子时换日 | MIDNIGHT_0：23:00–23:59 为当日晚子时 | ZI_START_23 |
| 天伤、天使 | 天伤固定在奴仆宫（交友宫），天使固定在疾厄宫；四种阴阳男女均不互换 | — |
| 闰月 | AS_NEXT_MONTH：闰月作下月 | AS_CURRENT_MONTH、SPLIT_15（十五日及以前作本月，十六日起作下月） |
| 生年四化 | QUANSHU_MAINSTREAM：庚阳武阴同、壬梁紫左武 | GENG_FU_TONG、REN_LIANG_ZI_FU_WU |
| 大限 | 从命宫起，起限虚岁 = 局数；阳男阴女顺行，阴男阳女逆行 | ALL_REVERSE_BROTHER |
| 小限 | 男顺女逆 | YIN_YANG_GENDER |
| 真太阳时 | 不校正 | — |

### 子时换日细则（2026-12-31 同步后端修改）

- ZI_START_23 对公历、农历输入采用同一口径。农历输入先转成公历，加一天，再转回农历；跨普通月、进入闰月、离开闰月、跨年都由这一步自然处理。闰月折算使用换日后的日期。
- 换日时，solarDate 仍为输入对应的原始公历日期；农历字段为换日后实际排盘日期。
- 只传 hourBranch=子 时按早子时处理，ZI_START_23 下也不换日。晚子时须明确传 hour=23。
- 默认 MIDNIGHT_0 下，后端晚子时的 hourGanZhi 按次日日干起，dayGanZhi 仍为当日。契约已记录该展示口径，不影响安星。参考脚本默认结果中的 dayGanZhi 仍取原始日期；农历输入的 ZI_START_23 切换期望记录换日后的实际日柱。
- 天伤、天使：后端和 rules-analysis 均为固定位置。项目已提取资料未见按阳女、阴男互换的记载。

## 未决或有分歧的口径

- 《全书》简体提取文本没有安星口诀，安星表只能以 M05 / 草案为准，待扫描本 OCR 后再核对。
- 大限：《全书·大限专论》正文为阳男阴女顺行、阴男阳女逆走；注文又说阳男阴女先行父母宫，并载不论阴阳男女悉自兄弟宫逆行。《大限顺逆起始之论》注文则主张都从命宫起。默认采用从命宫起。
- 小限：正文男顺女逆；注文主张按阴阳男女。默认男顺女逆。
- 庚、壬四化异说在本批文本中没有明文。
- 子时换日：rules-analysis 曾指出 0 时换日与常见 23 时换日不同；契约已把 0 时换日定为默认。
- M05 口诀说明出现“木一局”，与表格的木三局矛盾。采用木三局。五行局共五种。
- 亮度表只有 M05 一份。

## 农历换算

- 主库 lunar_python 1.5.2；lunardate 0.2.2 交叉核对。
- 1900-01-31 至 2099-12-31 共 73019 天中，两库有 120 天不一致，集中在四段：1933-07-22～08-20、1954-11-25～12-24、1978-09-02～10-01、2057-09-28～10-27。
- 公开万年历对 1954、1978、2057 三段与 lunar_python 一致；1933-07-22 多数黄历作闰五月三十，也与 lunar_python 一致，但 calendar411 的月历页显示为六月初一，来源之间有冲突。
- 本批用例没有落在这四段日期内。公历输入的用例 calendarCrossCheck 均为 true。

## 复算

在本目录执行：

    python -B reference_anxing.py            # 重新生成 golden-cases.json
    python -B reference_anxing.py --check    # 重新推算并与 golden-cases.json 比对
    python -B reference_anxing.py --solar 1995-06-15 --hour 14 --minute 30 --gender MALE
    python -B reference_anxing.py --lunar 2023-2-10 --leap --hour 10 --gender MALE

若 vendor/ 不存在，脚本会尝试导入已安装的 lunar_python 与 lunardate。

## 用例覆盖

共 36 例，另有 23 组切换口径期望。五行局：水二、木三、金四、土五、火六全部覆盖。阴阳男女：阳男、阴女、阴男、阳女全部覆盖。另覆盖闰月上半月与下半月、闰十一月、早子时、晚子时、晚子时跨农历月、晚子时跨农历年、农历初一、农历三十、立春前仍属农历正月、公历年初仍属上一年腊月、亥时、午时与子时命身同宫、只给 hourBranch、农历输入与公历输入等价、庚年、壬年。

GC29–GC31 是 GC07、GC19、GC20 对应的农历输入；GC32–GC35 覆盖农历晚子时进入闰月、闰月十五跨十六、离开闰月；GC36 为只传 hourBranch=子。
