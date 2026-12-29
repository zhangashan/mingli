字占辅助表（索引 = 码位 - 0x4E00，覆盖 U+4E00–U+9FFF）

tones.txt：四至十字声调占所用四声，1 平 2 上 3 去 4 入 0 未知。
  据《广韵》（nk2028/tshet-uinh-data，CC0）整理，并按「今日动静如何」占例口径将全浊上声归去声；
  繁简对照与多音字取舍参考 Unicode Unihan 数据库（© 2026 Unicode, Inc.，https://www.unicode.org/terms_of_use.html）。
  《广韵》未收之字，依普通话声调归类，粤语入声者归入声。

left-strokes.txt：一字占自动估算的左侧笔画（字符码 - 48）。
  依 Unicode Unihan 部首（kRSUnicode）的左右位置拆分；其余字形对半分画。总笔画复用 rules/xiaoliuren/strokes.txt。
