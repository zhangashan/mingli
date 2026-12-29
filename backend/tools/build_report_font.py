#!/usr/bin/env python3
"""生成 PDF 报告用的子集字体。

来源：Noto Serif SC 可变字体（与思源宋体同源，SIL OFL 1.1）
https://github.com/google/fonts/raw/main/ofl/notoserifsc/NotoSerifSC%5Bwght%5D.ttf
依赖：pip install fonttools
用法：python3 tools/build_report_font.py NotoSerifSC.ttf

字符集 = ASCII + 常用标点 + GB2312 全部字符 + 八字规则库、出生地数据与后端源码中出现的全部字符。
新增规则后若引入了 GB2312 以外的生僻字，需重新生成（ReportFontTest 会检查覆盖率）。
"""
import os
import sys
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "fonts", "ZhiweiSerifSC-Regular.ttf")
SKIP = {"liuyao", "meihua", "xiaoliuren", "fonts"}


def charset():
    chars = set(range(0x20, 0x7F)) | set(range(0xA0, 0x100)) | set(range(0x2000, 0x2070))
    chars |= set(range(0x3000, 0x3040)) | set(range(0xFF00, 0xFF66))
    for hi in range(0xA1, 0xF8):
        for lo in range(0xA1, 0xFF):
            try:
                chars.add(ord(bytes([hi, lo]).decode("gb2312")))
            except UnicodeDecodeError:
                pass
    for base in (RES, os.path.join(ROOT, "src", "main", "java")):
        for d, dirs, files in os.walk(base):
            dirs[:] = [x for x in dirs if x not in SKIP]
            for f in files:
                with open(os.path.join(d, f), encoding="utf-8", errors="ignore") as fh:
                    chars |= {ord(c) for c in fh.read() if ord(c) >= 0x80}
    return chars


def main(src):
    font = TTFont(src)
    opts = subset.Options()
    opts.layout_features = []
    opts.hinting = False
    opts.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]
    opts.notdef_outline = True
    opts.drop_tables += ["BASE", "GPOS", "GSUB", "GDEF", "vhea", "vmtx", "VORG", "STAT"]
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=charset())
    sub.subset(font)
    font = instancer.instantiateVariableFont(font, {"wght": 400})
    name = font["name"]
    for rec in list(name.names):
        if rec.nameID in (1, 2, 3, 4, 6, 16, 17, 25):
            name.removeNames(nameID=rec.nameID)
    for i, v in {1: "Zhiwei Serif SC", 2: "Regular", 3: "ZhiweiSerifSC-Regular;subset of Noto Serif SC",
                 4: "Zhiwei Serif SC Regular", 6: "ZhiweiSerifSC-Regular"}.items():
        name.setName(v, i, 3, 1, 0x409)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    font.save(OUT)
    print(OUT, os.path.getsize(OUT), "bytes,", len(font.getBestCmap()), "chars")


if __name__ == "__main__":
    main(sys.argv[1])
