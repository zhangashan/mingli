字占辅助表（索引 = 码位 - 0x4E00，覆盖 U+4E00–U+9FFF）

tones.txt：四至十字声调占所用四声，1 平 2 上 3 去 4 入 0 未知。
  据《广韵》（nk2028/tshet-uinh-data，CC0）整理，并按「今日动静如何」占例口径将全浊上声归去声；
  繁简对照与多音字取舍参考 Unicode Unihan 数据库（© 2026 Unicode, Inc.，https://www.unicode.org/terms_of_use.html）。
  《广韵》未收之字，依普通话声调归类，粤语入声者归入声。

left-strokes.txt：一字占自动估算的左侧笔画（字符码 - 48）。
  依 Unicode Unihan 部首（kRSUnicode）的左右位置拆分；其余字形对半分画。总笔画复用 rules/xiaoliuren/strokes.txt。

glyphs.tsv：测字所用字形表，每行一字，按码位顺序排列，以制表符分 10 列：
  字 | 部首 | 对应繁体 | 结构 | 标记 | 展示部件 | 检索部件 | 上部 | 下部 | 笔画分类计数
  结构：S 独体、L 左右、T 上下、H 半包围、E 全包围。标记：3 三段式，l 阝在左，r 阝在右。
  笔画分类计数每位为「字符码 - 48」，依次为横、竖、折、撇、捺、提、点、勾、口形、水旁（含走之底）、四点。
  部首与繁简对照取自 Unicode Unihan 数据库 18.0.0 及 CJKRadicals.txt，
  © 1991-2026 Unicode, Inc.，按 Unicode License V3 使用，许可全文见同目录 UNICODE-LICENSE.txt。
  结构与部件据 BabelStone IDS（Andrew West 等整理，2025-06-27 版，https://babelstone.co.uk/CJK/IDS.TXT），
  维护者声明该数据可自由用于个人或商业用途，并放弃格式上的版权主张。
  笔画分类由部件模板估算，属本项目的工程约定，不是标准笔顺数据。总笔画复用 rules/xiaoliuren/strokes.txt。
