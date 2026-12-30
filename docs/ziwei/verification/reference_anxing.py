# -*- coding: utf-8 -*-
"""
知微札记 · 紫微斗数独立安星推算脚本（reference_anxing.py）

用途：按 anxing-tables.md 所载安星口诀与查表，独立推算标准命盘，生成 golden-cases.json。
本脚本不依赖、也不调用 backend/ 的任何代码。

口径（与 docs/ziwei/api-contract.md 默认值、batch1/rules-analysis.md 一致）：
  - 年界：农历正月初一（不用立春）
  - 子时换日：MIDNIGHT_0（23:00–23:59 为当日晚子时，不换日）；可选 ZI_START_23。
    ZI_START_23 同时适用于公历和农历输入；农历输入先转公历加一天，再转回农历。
    只传 hourBranch=子 时按早子时处理，不换日。
  - 闰月：AS_NEXT_MONTH（闰月作下月）；可选 AS_CURRENT_MONTH、SPLIT_15
  - 生年四化：QUANSHU_MAINSTREAM（庚阳武阴同、壬梁紫左武）；可选 GENG_FU_TONG、REN_LIANG_ZI_FU_WU
  - 大限：第一大限在命宫，起限虚岁 = 局数；阳男阴女顺行，阴男阳女逆行；可选 ALL_REVERSE_BROTHER
  - 小限：男顺女逆；可选 YIN_YANG_GENDER

农历换算：优先 lunar_python（6tail，与后端 cn.6tail:lunar 同源），并用 lunardate 交叉核对；
两者不一致的日期会在结果中标记 calendarCrossCheck=false。库的查找顺序：
  1) 本目录 vendor/lunar_python、vendor/lunardate.py
  2) 已安装的同名包
若都不可用，可用 --lunar 直接给农历输入（此时不做公历换算）。

用法：
  python reference_anxing.py                      # 生成同目录 golden-cases.json
  python reference_anxing.py --check              # 重新推算并与已有 golden-cases.json 比对
  python reference_anxing.py --solar 1995-06-15 --hour 14 --minute 30 --gender MALE
  python reference_anxing.py --lunar 2023-2-10 --leap --hour 10 --gender MALE
仅使用 Python 标准库（外加可选的上述农历库）。
"""
import argparse
import datetime
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
for _p in (os.path.join(HERE, "vendor"), os.path.join(HERE, "vendor", "lunar_python")):
    if os.path.isdir(_p):
        sys.path.insert(0, _p)

STEMS = "甲乙丙丁戊己庚辛壬癸"
BRANCHES = "子丑寅卯辰巳午未申酉戌亥"
PALACE_ORDER = ["命宫", "兄弟宫", "夫妻宫", "子女宫", "财帛宫", "疾厄宫",
                "迁移宫", "交友宫", "官禄宫", "田宅宫", "福德宫", "父母宫"]
PALACE_ORDER_CLASSIC = ["命宫", "兄弟", "夫妻", "子女", "财帛", "疾厄",
                        "迁移", "奴仆", "官禄", "田宅", "福德", "父母"]

DEFAULT_OPTIONS = {
    "sihuaSchool": "QUANSHU_MAINSTREAM",
    "majorLimitRule": "YIN_YANG_GENDER",
    "minorLimitRule": "GENDER_ONLY",
    "ziHourDayChange": "MIDNIGHT_0",
    "leapMonthRule": "AS_NEXT_MONTH",
}


def mod12(x):
    return x % 12


def bidx(b):
    return BRANCHES.index(b)


def sidx(s):
    return STEMS.index(s)


# ---------------------------------------------------------------- 安星表
# 五虎遁：年干 -> 寅宫天干
WUHU_YIN_STEM = {"甲": "丙", "己": "丙", "乙": "戊", "庚": "戊", "丙": "庚",
                 "辛": "庚", "丁": "壬", "壬": "壬", "戊": "甲", "癸": "甲"}

# 六十甲子纳音（按干支序 0..59，每两个一组）
NAYIN_PAIRS = ["海中金", "炉中火", "大林木", "路旁土", "剑锋金", "山头火", "涧下水", "城头土",
               "白蜡金", "杨柳木", "泉中水", "屋上土", "霹雳火", "松柏木", "长流水", "砂中金",
               "山下火", "平地木", "壁上土", "金箔金", "覆灯火", "天河水", "大驿土", "钗钏金",
               "桑柘木", "大溪水", "沙中土", "天上火", "石榴木", "大海水"]
ELEMENT_BUREAU = {"水": ("水二局", 2), "木": ("木三局", 3), "金": ("金四局", 4),
                  "土": ("土五局", 5), "火": ("火六局", 6)}

# 紫微星系（相对紫微逆行）与天府星系（相对天府顺行）
ZIWEI_SERIES = [("紫微", 0), ("天机", -1), ("太阳", -3), ("武曲", -4), ("天同", -5), ("廉贞", -8)]
TIANFU_SERIES = [("天府", 0), ("太阴", 1), ("贪狼", 2), ("巨门", 3), ("天相", 4),
                 ("天梁", 5), ("七杀", 6), ("破军", 10)]
MAIN_STARS = [s for s, _ in ZIWEI_SERIES] + [s for s, _ in TIANFU_SERIES]

LUCUN = {"甲": "寅", "乙": "卯", "丙": "巳", "丁": "午", "戊": "巳",
         "己": "午", "庚": "申", "辛": "酉", "壬": "亥", "癸": "子"}
KUI = {"甲": "丑", "戊": "丑", "庚": "丑", "乙": "子", "己": "子", "辛": "午",
       "丙": "亥", "丁": "亥", "壬": "卯", "癸": "卯"}
YUE = {"甲": "未", "戊": "未", "庚": "未", "乙": "申", "己": "申", "辛": "寅",
       "丙": "酉", "丁": "酉", "壬": "巳", "癸": "巳"}


def _group(mapping):
    out = {}
    for keys, v in mapping.items():
        for k in keys:
            out[k] = v
    return out


TIANMA = _group({"寅午戌": "申", "申子辰": "寅", "巳酉丑": "亥", "亥卯未": "巳"})
HUO_START = _group({"寅午戌": "丑", "申子辰": "寅", "巳酉丑": "卯", "亥卯未": "酉"})
LING_START = _group({"寅午戌": "卯", "申子辰": "戌", "巳酉丑": "戌", "亥卯未": "戌"})
MINOR_START = _group({"寅午戌": "辰", "申子辰": "戌", "亥卯未": "丑", "巳酉丑": "未"})
HUAGAI = _group({"申子辰": "辰", "亥卯未": "未", "寅午戌": "戌", "巳酉丑": "丑"})
XIANCHI = _group({"申子辰": "酉", "亥卯未": "子", "寅午戌": "卯", "巳酉丑": "午"})
GUCHEN = _group({"寅卯辰": "巳", "巳午未": "申", "申酉戌": "亥", "亥子丑": "寅"})
GUASU = _group({"寅卯辰": "丑", "巳午未": "辰", "申酉戌": "未", "亥子丑": "戌"})
TIANGUAN = {"甲": "未", "乙": "辰", "丙": "巳", "丁": "寅", "戊": "卯",
            "己": "酉", "庚": "亥", "辛": "酉", "壬": "戌", "癸": "午"}
TIANFU_STAR = {"甲": "酉", "乙": "申", "丙": "子", "丁": "亥", "戊": "卯",
               "己": "寅", "庚": "午", "辛": "巳", "壬": "午", "癸": "巳"}
JIEKONG = {"甲": "申酉", "己": "申酉", "乙": "午未", "庚": "午未", "丙": "辰巳",
           "辛": "辰巳", "丁": "寅卯", "壬": "寅卯", "戊": "子丑", "癸": "子丑"}

SIHUA = {
    "甲": ["廉贞", "破军", "武曲", "太阳"],
    "乙": ["天机", "天梁", "紫微", "太阴"],
    "丙": ["天同", "天机", "文昌", "廉贞"],
    "丁": ["太阴", "天同", "天机", "巨门"],
    "戊": ["贪狼", "太阴", "右弼", "天机"],
    "己": ["武曲", "贪狼", "天梁", "文曲"],
    "庚": ["太阳", "武曲", "太阴", "天同"],
    "辛": ["巨门", "太阳", "文曲", "文昌"],
    "壬": ["天梁", "紫微", "左辅", "武曲"],
    "癸": ["破军", "巨门", "太阴", "贪狼"],
}
SIHUA_TYPES = ["禄", "权", "科", "忌"]

MING_ZHU = {"子": "贪狼", "丑": "巨门", "寅": "禄存", "卯": "文曲", "辰": "廉贞", "巳": "武曲",
            "午": "破军", "未": "武曲", "申": "廉贞", "酉": "文曲", "戌": "禄存", "亥": "巨门"}
SHEN_ZHU = {"子": "铃星", "丑": "天相", "寅": "天梁", "卯": "天同", "辰": "文昌", "巳": "天机",
            "午": "火星", "未": "天相", "申": "天梁", "酉": "天同", "戌": "文昌", "亥": "天机"}

# 亮度表（来源：batch1/rules-draft.json tables.brightness，源自 M05；后端 brightness.json 与之逐格一致）
# 顺序：子丑寅卯辰巳午未申酉戌亥；None 表示该星不入此宫（擎羊不入四生、陀罗不入四正）
BRIGHTNESS = {
    "紫微": "平庙庙旺地旺庙庙旺旺地旺",
    "天机": "庙陷地旺利平庙陷地旺利平",
    "太阳": "陷不得地旺庙旺旺庙地利平陷陷",
    "武曲": "旺庙地利庙平旺庙地利庙平",
    "天同": "旺不得地利庙平庙陷不得地旺平平庙",
    "廉贞": "平利庙平利陷平利庙平利陷",
    "天府": "庙庙庙地旺地旺庙地旺旺地",
    "太阴": "庙庙不得地陷陷陷陷平利旺旺庙",
    "贪狼": "旺庙平地庙陷旺庙平利庙陷",
    "巨门": "旺不得地庙庙平平旺平庙庙平旺",
    "天相": "庙庙庙陷平地地地庙陷地地",
    "天梁": "庙旺庙旺庙陷庙旺陷地庙陷",
    "七杀": "旺庙庙旺地平旺庙庙旺庙平",
    "破军": "庙旺地陷旺平庙旺地陷旺平",
    "火星": "陷地庙利陷地庙利陷地庙利",
    "铃星": "陷地庙利陷地庙利陷地庙利",
    "擎羊": "旺庙陷陷庙陷陷庙陷旺庙陷",
    "陀罗": "陷庙陷陷庙陷陷庙陷陷庙陷",
    "文昌": "地庙陷旺地庙陷利地庙陷利",
    "文曲": "地庙平旺地庙陷旺地庙陷旺",
}
BRIGHTNESS_TOKENS = ["不得地", "庙", "旺", "地", "利", "平", "陷"]


def brightness_of(star, branch):
    row = BRIGHTNESS.get(star)
    if row is None:
        return None
    tokens = []
    i = 0
    while i < len(row):
        for t in BRIGHTNESS_TOKENS:
            if row.startswith(t, i):
                tokens.append(t)
                i += len(t)
                break
        else:
            raise ValueError("亮度表解析失败: " + star)
    assert len(tokens) == 12, star
    v = tokens[bidx(branch)]
    if _blank(star, branch):
        return None
    return v


def _blank(star, branch):
    return (star == "擎羊" and branch in "寅巳申亥") or (star == "陀罗" and branch in "子午卯酉")


# ---------------------------------------------------------------- 历法
_LUNAR_PY = None
_LUNARDATE = None
try:
    from lunar_python import Solar as _LP_Solar, Lunar as _LP_Lunar  # type: ignore
    _LUNAR_PY = True
except Exception:  # pragma: no cover
    _LUNAR_PY = False
try:
    from lunardate import LunarDate as _LD  # type: ignore
    _LUNARDATE = True
except Exception:  # pragma: no cover
    _LUNARDATE = False


def calendar_libs():
    return {"lunar_python": bool(_LUNAR_PY), "lunardate": bool(_LUNARDATE)}


def solar_to_lunar(y, m, d):
    """返回 dict(year, month, day, leap)。以 lunar_python 为主，lunardate 交叉核对。"""
    if not _LUNAR_PY:
        raise RuntimeError("缺少 lunar_python，无法做公历→农历换算")
    l = _LP_Solar.fromYmd(y, m, d).getLunar()
    res = {"year": l.getYear(), "month": abs(l.getMonth()), "day": l.getDay(), "leap": l.getMonth() < 0}
    if _LUNARDATE:
        a = _LD.fromSolarDate(y, m, d)
        res["crossCheck"] = (a.year, a.month, a.day, bool(a.isLeapMonth)) == (
            res["year"], res["month"], res["day"], res["leap"])
    else:
        res["crossCheck"] = None
    return res


def lunar_to_solar(y, m, d, leap):
    l = _LP_Lunar.fromYmd(y, -m if leap else m, d)
    s = l.getSolar()
    return datetime.date(s.getYear(), s.getMonth(), s.getDay())


def lunar_month_days(y, m, leap):
    from lunar_python import LunarMonth  # type: ignore
    lm = LunarMonth.fromYm(y, -m if leap else m)
    return lm.getDayCount()


def leap_month_of_year(y):
    from lunar_python import LunarYear  # type: ignore
    return LunarYear.fromYear(y).getLeapMonth()


def ganzhi_of_lunar_year(y):
    return STEMS[(y - 4) % 10] + BRANCHES[(y - 4) % 12]


def day_ganzhi(solar_date):
    l = _LP_Solar.fromYmd(solar_date.year, solar_date.month, solar_date.day).getLunar()
    return l.getDayInGanZhi()


def hour_index_from_clock(hour):
    return ((hour + 1) // 2) % 12


# ---------------------------------------------------------------- 核心推算
def ziwei_branch(bureau_num, day):
    """紫微起例：生日除局数，商数自寅起顺数；不整除则补足整除，补数为奇数退、偶数进。"""
    rem = day % bureau_num
    if rem == 0:
        q = day // bureau_num
        return mod12(2 + q - 1), {"quotient": q, "pad": 0, "direction": "整除，不进退"}
    pad = bureau_num - rem
    q = (day + pad) // bureau_num
    base = mod12(2 + q - 1)
    if pad % 2 == 1:
        return mod12(base - pad), {"quotient": q, "pad": pad, "direction": "补数奇，退"}
    return mod12(base + pad), {"quotient": q, "pad": pad, "direction": "补数偶，进"}


def tianfu_branch(ziwei_idx):
    return mod12(4 - ziwei_idx)


def ganzhi_index(stem, branch):
    for i in range(60):
        if i % 10 == sidx(stem) and i % 12 == bidx(branch):
            return i
    raise ValueError("干支阴阳不配: " + stem + branch)


def nayin_of(stem, branch):
    return NAYIN_PAIRS[ganzhi_index(stem, branch) // 2]


def effective_month(month, day, leap, rule):
    if not leap:
        return month
    if rule == "AS_CURRENT_MONTH":
        return month
    if rule == "AS_NEXT_MONTH":
        return month % 12 + 1
    if rule == "SPLIT_15":
        return month if day <= 15 else month % 12 + 1
    raise ValueError(rule)


def resolve_birth(birth, opts):
    """birth: dict(calendarType, year, month, day, hour, minute, hourBranch, leapMonth, gender)"""
    cal = birth.get("calendarType") or "SOLAR"
    hour = birth.get("hour")
    hb = birth.get("hourBranch")
    if hour is not None:
        hidx = hour_index_from_clock(hour)
    elif hb:
        hidx = bidx(hb.replace("时", ""))
        hour = hidx * 2
    else:
        raise ValueError("需要 hour 或 hourBranch")
    notes = []
    if cal == "LUNAR":
        ly, lm, ld = birth["year"], birth["month"], birth["day"]
        leap = bool(birth.get("leapMonth"))
        solar = lunar_to_solar(ly, lm, ld, leap)
        cross = None
        if hour == 23 and opts["ziHourDayChange"] == "ZI_START_23":
            # 农历与公历输入口径一致：转公历加一天，再转回农历；solarDate 保留原始日期。
            eff = solar + datetime.timedelta(days=1)
            lu = solar_to_lunar(eff.year, eff.month, eff.day)
            ly, lm, ld, leap = lu["year"], lu["month"], lu["day"], lu["leap"]
            cross = lu["crossCheck"]
            notes.append("ZI_START_23：23 时按次日日期换算农历（农历转公历加一天后再转回农历）")
    else:
        solar = datetime.date(birth["year"], birth["month"], birth["day"])
        eff = solar
        if hour == 23 and opts["ziHourDayChange"] == "ZI_START_23":
            eff = solar + datetime.timedelta(days=1)
            notes.append("ZI_START_23：23 时按次日日期换算农历")
        lu = solar_to_lunar(eff.year, eff.month, eff.day)
        ly, lm, ld, leap = lu["year"], lu["month"], lu["day"], lu["leap"]
        cross = lu["crossCheck"]
    return {
        "solarDate": solar.isoformat(),
        "lunarYear": ly, "lunarMonth": lm, "lunarDay": ld, "leapMonth": leap,
        "hour": hour, "hourIndex": hidx, "hourBranch": BRANCHES[hidx],
        "gender": birth["gender"], "calendarCrossCheck": cross, "notes": notes,
    }


def build_chart(birth, options=None, target_year=2026):
    opts = dict(DEFAULT_OPTIONS)
    if options:
        opts.update({k: v for k, v in options.items() if v is not None})
    rb = resolve_birth(birth, opts)
    ly, lm, ld, leap = rb["lunarYear"], rb["lunarMonth"], rb["lunarDay"], rb["leapMonth"]
    hidx = rb["hourIndex"]
    male = rb["gender"] == "MALE"
    eff_month = effective_month(lm, ld, leap, opts["leapMonthRule"])

    ygz = ganzhi_of_lunar_year(ly)
    ystem, ybranch = ygz[0], ygz[1]
    ys, yb = sidx(ystem), bidx(ybranch)

    ming = mod12(2 + (eff_month - 1) - hidx)
    shen = mod12(2 + (eff_month - 1) + hidx)

    yin_stem = WUHU_YIN_STEM[ystem]
    palace_stems = [STEMS[(sidx(yin_stem) + mod12(b - 2)) % 10] for b in range(12)]
    palace_names = [None] * 12
    for k, name in enumerate(PALACE_ORDER):
        palace_names[mod12(ming - k)] = name

    nayin = nayin_of(palace_stems[ming], BRANCHES[ming])
    bureau, bureau_num = ELEMENT_BUREAU[nayin[-1]]

    zw, zw_detail = ziwei_branch(bureau_num, ld)
    tf = tianfu_branch(zw)
    stars = {}
    for s, off in ZIWEI_SERIES:
        stars[s] = mod12(zw + off)
    for s, off in TIANFU_SERIES:
        stars[s] = mod12(tf + off)
    assert len(set(stars.values())) <= 12 and len(stars) == 14

    lucun = bidx(LUCUN[ystem])
    stars["左辅"] = mod12(4 + eff_month - 1)
    stars["右弼"] = mod12(10 - (eff_month - 1))
    stars["文昌"] = mod12(10 - hidx)
    stars["文曲"] = mod12(4 + hidx)
    stars["天魁"] = bidx(KUI[ystem])
    stars["天钺"] = bidx(YUE[ystem])
    stars["禄存"] = lucun
    stars["天马"] = bidx(TIANMA[ybranch])
    stars["擎羊"] = mod12(lucun + 1)
    stars["陀罗"] = mod12(lucun - 1)
    stars["火星"] = mod12(bidx(HUO_START[ybranch]) + hidx)
    stars["铃星"] = mod12(bidx(LING_START[ybranch]) + hidx)
    stars["地空"] = mod12(11 - hidx)
    stars["地劫"] = mod12(11 + hidx)
    hongluan = mod12(3 - yb)
    stars["红鸾"] = hongluan
    stars["天喜"] = mod12(hongluan + 6)
    stars["天刑"] = mod12(9 + eff_month - 1)
    stars["天姚"] = mod12(1 + eff_month - 1)
    stars["孤辰"] = bidx(GUCHEN[ybranch])
    stars["寡宿"] = bidx(GUASU[ybranch])
    stars["华盖"] = bidx(HUAGAI[ybranch])
    stars["咸池"] = bidx(XIANCHI[ybranch])
    stars["龙池"] = mod12(4 + yb)
    stars["凤阁"] = mod12(10 - yb)
    stars["天哭"] = mod12(6 - yb)
    stars["天虚"] = mod12(6 + yb)
    stars["台辅"] = mod12(6 + hidx)
    stars["封诰"] = mod12(2 + hidx)
    stars["天官"] = bidx(TIANGUAN[ystem])
    stars["天福"] = bidx(TIANFU_STAR[ystem])
    # 天伤固定在奴仆宫（交友宫），天使固定在疾厄宫；阳女、阴男不互换。
    stars["天伤"] = mod12(ming - PALACE_ORDER.index("交友宫"))
    stars["天使"] = mod12(ming - PALACE_ORDER.index("疾厄宫"))
    assert palace_names[stars["天伤"]] == "交友宫" and palace_names[stars["天使"]] == "疾厄宫"
    jiekong = [bidx(x) for x in JIEKONG[ystem]]

    sihua_stars = list(SIHUA[ystem])
    if opts["sihuaSchool"] == "GENG_FU_TONG" and ystem == "庚":
        sihua_stars = ["太阳", "武曲", "天府", "天同"]
    if opts["sihuaSchool"] == "REN_LIANG_ZI_FU_WU" and ystem == "壬":
        sihua_stars = ["天梁", "紫微", "天府", "武曲"]
    sihua = []
    for t, s in zip(SIHUA_TYPES, sihua_stars):
        b = stars[s]
        sihua.append({"type": t, "star": s, "palaceBranch": BRANCHES[b], "palaceName": palace_names[b]})

    yang_year = ys % 2 == 0
    yyg = ("阳" if yang_year else "阴") + ("男" if male else "女")
    yang_male_yin_female = (yang_year and male) or ((not yang_year) and (not male))
    if opts["majorLimitRule"] == "ALL_REVERSE_BROTHER":
        major_dir, major_start = -1, mod12(ming - 1)
    else:
        major_dir, major_start = (1 if yang_male_yin_female else -1), ming
    major_limits = []
    major_by_branch = {}
    for k in range(12):
        b = mod12(major_start + k * major_dir)
        sa = bureau_num + 10 * k
        major_by_branch[b] = (sa, sa + 9)
        major_limits.append({"order": k + 1, "palaceBranch": BRANCHES[b], "palaceName": palace_names[b],
                             "ganZhi": palace_stems[b] + BRANCHES[b], "startAge": sa, "endAge": sa + 9})

    minor_start = bidx(MINOR_START[ybranch])
    if opts["minorLimitRule"] == "YIN_YANG_GENDER":
        minor_dir = 1 if yang_male_yin_female else -1
    else:
        minor_dir = 1 if male else -1
    minor_by_branch = {b: [] for b in range(12)}
    for age in range(1, 97):
        minor_by_branch[mod12(minor_start + (age - 1) * minor_dir)].append(age)

    palaces = []
    for b in range(12):
        br = BRANCHES[b]
        main = [{"name": s, "brightness": brightness_of(s, br)} for s in MAIN_STARS if stars[s] == b]
        palaces.append({
            "index": b, "branch": br, "stem": palace_stems[b], "ganZhi": palace_stems[b] + br,
            "name": palace_names[b], "isMing": b == ming, "isShen": b == shen,
            "mainStars": main,
            "majorLimit": {"startAge": major_by_branch[b][0], "endAge": major_by_branch[b][1]},
            "minorLimitAges": minor_by_branch[b][:8],
        })

    nominal = max(1, target_year - ly + 1)
    tyb = mod12(target_year - 4)
    doujun = mod12(tyb - (eff_month - 1) + hidx)

    star_branches = {s: BRANCHES[v] for s, v in stars.items()}
    star_branches["截空"] = [BRANCHES[x] for x in jiekong]
    brightness = {s: brightness_of(s, BRANCHES[stars[s]]) for s in MAIN_STARS}

    solar_date = datetime.date.fromisoformat(rb["solarDate"])
    result = {
        "solarDate": rb["solarDate"],
        "lunarYear": ly, "lunarMonth": lm, "lunarDay": ld, "leapMonth": leap,
        "effectiveLunarMonth": eff_month,
        "hourBranch": rb["hourBranch"],
        "gender": rb["gender"],
        "yinYangGender": yyg,
        "yearGanZhi": ygz,
        "dayGanZhi": day_ganzhi(solar_date) if _LUNAR_PY else None,
        "mingPalaceBranch": BRANCHES[ming],
        "shenPalaceBranch": BRANCHES[shen],
        "shenPalaceName": palace_names[shen],
        "mingShenSamePalace": ming == shen,
        "fiveElementBureau": bureau,
        "bureauNumber": bureau_num,
        "mingPalaceNaYin": nayin,
        "ziweiBranch": BRANCHES[zw],
        "ziweiDerivation": zw_detail,
        "tianfuBranch": BRANCHES[tf],
        "yinStemOfYinPalace": yin_stem,
        "mingZhu": MING_ZHU[BRANCHES[ming]],
        "shenZhu": SHEN_ZHU[ybranch],
        "sihua": sihua,
        "starBranches": star_branches,
        "mainStarBrightness": brightness,
        "palaces": palaces,
        "majorLimitDirection": "顺行" if major_dir == 1 else "逆行",
        "majorLimitStartAge": bureau_num,
        "majorLimits": major_limits,
        "minorLimitStartBranch": BRANCHES[minor_start],
        "minorLimitDirection": "顺行" if minor_dir == 1 else "逆行",
        "targetYear": target_year,
        "nominalAge": nominal,
        "targetYearTaiSuiBranch": BRANCHES[tyb],
        "currentMinorLimitBranch": BRANCHES[mod12(minor_start + (nominal - 1) * minor_dir)],
        "douJunBranch": BRANCHES[doujun],
        "appliedOptions": opts,
        "calendarCrossCheck": rb["calendarCrossCheck"],
        "notes": rb["notes"],
    }
    return result


# ---------------------------------------------------------------- 自检：表与口诀
def self_check():
    problems = []
    # 紫微起例：与 batch1 草案 ziweiPositionByBureauAndDay 的抽样例子核对
    samples = {(2, 1): "丑", (2, 2): "寅", (2, 28): "卯", (4, 1): "亥", (5, 1): "午",
               (6, 1): "酉", (3, 25): "子", (6, 15): "丑"}
    for (bn, d), exp in samples.items():
        got = BRANCHES[ziwei_branch(bn, d)[0]]
        if got != exp:
            problems.append("紫微起例 %s局 %s日 期望%s 实得%s" % (bn, d, exp, got))
    # 紫微起例：逐日复算，检查宫位范围与补数确实补成整除
    for bn in (2, 3, 4, 5, 6):
        for d in range(1, 31):
            pos, det = ziwei_branch(bn, d)
            if not 0 <= pos < 12:
                problems.append("紫微位置越界：局%s 日%s" % (bn, d))
            if (d + det["pad"]) % bn != 0:
                problems.append("紫微补数错误：局%s 日%s" % (bn, d))
    # 纳音定局：与草案 fiveElementBureau 对照（抽样全部 60 甲子合法性）
    for i in range(60):
        st, br = STEMS[i % 10], BRANCHES[i % 12]
        nayin_of(st, br)
    # 天府对称
    for z in range(12):
        t = tianfu_branch(z)
        if tianfu_branch(t) != z:
            problems.append("天府对称失败 %d" % z)
    if tianfu_branch(2) != 2 or tianfu_branch(8) != 8:
        problems.append("寅申紫府同宫失败")
    return problems


# ---------------------------------------------------------------- 用例定义
# 每个用例：id, title, tags, birth, 可选 options / variants / targetYear
CASES = [
    {"id": "GC01", "title": "接口契约示例：1995-06-15 未时 男（乙亥年，阴男）", "tags": ["契约示例", "阴男", "土五局"],
     "birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hour": 14, "minute": 30, "gender": "MALE"}},
    {"id": "GC02", "title": "契约示例同盘女命（乙亥年，阴女）", "tags": ["阴女"],
     "birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hour": 14, "minute": 30, "gender": "FEMALE"}},
    {"id": "GC03", "title": "1990-05-10 巳时 男（庚午年，阳男，庚年四化）", "tags": ["阳男", "庚年"],
     "birth": {"calendarType": "SOLAR", "year": 1990, "month": 5, "day": 10, "hour": 10, "minute": 0, "gender": "MALE"},
     "variants": [{"sihuaSchool": "GENG_FU_TONG"}]},
    {"id": "GC04", "title": "1990-08-12 巳时 女（庚午年，阳女）", "tags": ["阳女", "庚年"],
     "birth": {"calendarType": "SOLAR", "year": 1990, "month": 8, "day": 12, "hour": 9, "minute": 0, "gender": "FEMALE"}},
    {"id": "GC05", "title": "1992-05-10 巳时 女（壬申年，阳女，壬年四化）", "tags": ["阳女", "壬年"],
     "birth": {"calendarType": "SOLAR", "year": 1992, "month": 5, "day": 10, "hour": 10, "minute": 0, "gender": "FEMALE"},
     "variants": [{"sihuaSchool": "REN_LIANG_ZI_FU_WU"}]},
    {"id": "GC06", "title": "1992-05-10 巳时 男（壬申年，阳男）", "tags": ["阳男", "壬年"],
     "birth": {"calendarType": "SOLAR", "year": 1992, "month": 5, "day": 10, "hour": 10, "minute": 0, "gender": "MALE"}},
    {"id": "GC07", "title": "晚子时 23:30（默认 0 时换日，仍为当日）", "tags": ["晚子时", "子时"],
     "birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 15, "hour": 23, "minute": 30, "gender": "MALE"},
     "variants": [{"ziHourDayChange": "ZI_START_23"}]},
    {"id": "GC08", "title": "早子时 00:30（当日）", "tags": ["早子时", "子时", "命身同宫"],
     "birth": {"calendarType": "SOLAR", "year": 1995, "month": 6, "day": 16, "hour": 0, "minute": 30, "gender": "MALE"}},
    {"id": "GC09", "title": "闰月上半月：农历 2023 闰二月初十 巳时 男", "tags": ["闰月", "上半月"],
     "birth": {"calendarType": "LUNAR", "year": 2023, "month": 2, "day": 10, "hour": 10, "minute": 0, "leapMonth": True, "gender": "MALE"},
     "variants": [{"leapMonthRule": "AS_CURRENT_MONTH"}, {"leapMonthRule": "SPLIT_15"}]},
    {"id": "GC10", "title": "闰月下半月：农历 2023 闰二月二十 巳时 女", "tags": ["闰月", "下半月"],
     "birth": {"calendarType": "LUNAR", "year": 2023, "month": 2, "day": 20, "hour": 10, "minute": 0, "leapMonth": True, "gender": "FEMALE"},
     "variants": [{"leapMonthRule": "AS_CURRENT_MONTH"}, {"leapMonthRule": "SPLIT_15"}]},
    {"id": "GC11", "title": "农历输入：1995 年五月十八 未时 男（与 GC01 同盘）", "tags": ["农历输入", "等价校验"],
     "birth": {"calendarType": "LUNAR", "year": 1995, "month": 5, "day": 18, "hourBranch": "未", "leapMonth": False, "gender": "MALE"}},
    {"id": "GC12", "title": "农历正月初一（年初边界）", "tags": ["初一", "正月"],
     "birth": {"calendarType": "LUNAR", "year": 2000, "month": 1, "day": 1, "hour": 6, "minute": 0, "gender": "MALE"}},
    {"id": "GC13", "title": "农历腊月三十（年末边界）", "tags": ["三十", "腊月"],
     "birth": {"calendarType": "LUNAR", "year": 1995, "month": 12, "day": 30, "hour": 20, "minute": 0, "gender": "FEMALE"}},
    {"id": "GC14", "title": "立春前、农历正月内（年界用正月初一而非立春）", "tags": ["年界", "立春"],
     "birth": {"calendarType": "SOLAR", "year": 1995, "month": 2, "day": 2, "hour": 12, "minute": 0, "gender": "MALE"}},
    {"id": "GC15", "title": "公历年初、农历仍属上一年腊月（年界）", "tags": ["年界"],
     "birth": {"calendarType": "SOLAR", "year": 1995, "month": 1, "day": 15, "hour": 12, "minute": 0, "gender": "FEMALE"}},
    {"id": "GC16", "title": "亥时出生", "tags": ["亥时"],
     "birth": {"calendarType": "SOLAR", "year": 1988, "month": 9, "day": 9, "hour": 22, "minute": 0, "gender": "MALE"}},
    {"id": "GC17", "title": "午时出生（命身同宫）", "tags": ["午时", "命身同宫"],
     "birth": {"calendarType": "SOLAR", "year": 1984, "month": 3, "day": 20, "hour": 12, "minute": 0, "gender": "FEMALE"}},
    {"id": "GC18", "title": "闰十二月：农历 2033 闰十一月？占位", "tags": ["闰月"],
     "birth": {"calendarType": "LUNAR", "year": 2033, "month": 11, "day": 25, "hour": 8, "minute": 0, "leapMonth": True, "gender": "MALE"},
     "variants": [{"leapMonthRule": "AS_CURRENT_MONTH"}, {"leapMonthRule": "SPLIT_15"}]},
    {"id": "GC19", "title": "晚子时跨农历月：月末 23:30", "tags": ["晚子时", "月末"],
     "birth": None, "variants": [{"ziHourDayChange": "ZI_START_23"}]},
    {"id": "GC20", "title": "晚子时跨农历年：除夕 23:30", "tags": ["晚子时", "除夕", "年界"],
     "birth": None, "variants": [{"ziHourDayChange": "ZI_START_23"}]},
    {"id": "GC21", "title": "只给时辰地支、不给小时（hourBranch）", "tags": ["hourBranch"],
     "birth": {"calendarType": "SOLAR", "year": 2001, "month": 10, "day": 1, "hourBranch": "戌", "gender": "FEMALE"}},
    {"id": "GC22", "title": "水二局代表", "tags": ["水二局"], "birth": None},
    {"id": "GC23", "title": "木三局代表", "tags": ["木三局"], "birth": None},
    {"id": "GC24", "title": "金四局代表", "tags": ["金四局"], "birth": None},
    {"id": "GC25", "title": "土五局代表", "tags": ["土五局"], "birth": None},
    {"id": "GC26", "title": "火六局代表", "tags": ["火六局"], "birth": None},
    {"id": "GC27", "title": "农历三十日、紫微起例整除边界", "tags": ["三十"], "birth": None},
    {"id": "GC28", "title": "农历初一、紫微起例补数边界", "tags": ["初一"], "birth": None},
]


def find_month_end_late_zi():
    """找一个公历日：当日为农历某月最后一天，且次日为初一。"""
    d = datetime.date(2000, 1, 1)
    while True:
        a = solar_to_lunar(d.year, d.month, d.day)
        n = d + datetime.timedelta(days=1)
        b = solar_to_lunar(n.year, n.month, n.day)
        if b["day"] == 1 and a["day"] >= 29 and a["crossCheck"] and b["crossCheck"] and not a["leap"]:
            return d, a
        d = n


def find_new_year_eve():
    d = datetime.date(2000, 1, 1)
    while True:
        a = solar_to_lunar(d.year, d.month, d.day)
        n = d + datetime.timedelta(days=1)
        b = solar_to_lunar(n.year, n.month, n.day)
        if b["month"] == 1 and b["day"] == 1 and not b["leap"] and a["crossCheck"]:
            return d, a
        d = n


def find_bureau_case(bureau_name, gender, want_yang=None, day_pref=None):
    """在 1980–2005 年中寻找命宫五行局为指定局的日期，保证两库换算一致。"""
    d = datetime.date(1980, 1, 1)
    end = datetime.date(2005, 12, 31)
    hours = [3, 7, 9, 13, 17, 21]
    while d <= end:
        lu = solar_to_lunar(d.year, d.month, d.day)
        if lu["crossCheck"] and not lu["leap"] and (day_pref is None or lu["day"] == day_pref):
            for h in hours:
                birth = {"calendarType": "SOLAR", "year": d.year, "month": d.month, "day": d.day,
                         "hour": h, "minute": 0, "gender": gender}
                c = build_chart(birth)
                if c["fiveElementBureau"] == bureau_name:
                    if want_yang is None or (c["yinYangGender"][0] == "阳") == want_yang:
                        return birth, c
        d += datetime.timedelta(days=1)
    raise RuntimeError("未找到 " + bureau_name)


def materialize_cases():
    cases = [dict(c) for c in CASES]
    by_id = {c["id"]: c for c in cases}
    d, a = find_month_end_late_zi()
    by_id["GC19"]["birth"] = {"calendarType": "SOLAR", "year": d.year, "month": d.month, "day": d.day,
                              "hour": 23, "minute": 30, "gender": "FEMALE"}
    by_id["GC19"]["title"] = "晚子时跨农历月：公历 %s 23:30 女（当日农历%s月%s日）" % (d.isoformat(), a["month"], a["day"])
    d, a = find_new_year_eve()
    by_id["GC20"]["birth"] = {"calendarType": "SOLAR", "year": d.year, "month": d.month, "day": d.day,
                              "hour": 23, "minute": 30, "gender": "MALE"}
    by_id["GC20"]["title"] = "晚子时跨农历年：除夕 %s 23:30 男（当日农历%s年%s月%s日）" % (d.isoformat(), a["year"], a["month"], a["day"])
    specs = [("GC22", "水二局", "MALE", True, None), ("GC23", "木三局", "FEMALE", False, None),
             ("GC24", "金四局", "MALE", False, None), ("GC25", "土五局", "FEMALE", True, None),
             ("GC26", "火六局", "MALE", True, None), ("GC27", "土五局", "FEMALE", None, 30),
             ("GC28", "金四局", "MALE", None, 1)]
    for cid, bureau, gender, yang, day_pref in specs:
        try:
            birth, c = find_bureau_case(bureau, gender, yang, day_pref)
        except RuntimeError:
            birth, c = find_bureau_case(bureau, gender, None, None)
        by_id[cid]["birth"] = birth
        extra = "" if day_pref is None else ("，农历%s日" % day_pref)
        by_id[cid]["title"] = "%s代表：公历 %s %s时 %s（%s%s）" % (
            bureau, c["solarDate"], c["hourBranch"], "男" if gender == "MALE" else "女", c["yinYangGender"], extra)
    # 闰月标题校正
    leap = leap_month_of_year(2033)
    by_id["GC18"]["birth"]["month"] = leap
    by_id["GC18"]["title"] = "闰月下半月：农历 2033 闰%s月二十五 辰时 男" % "十一"

    # 农历输入的晚子时：对应 GC07、GC19、GC20，以及进入/离开闰月的边界。
    specs = []
    for src_id, desc in [("GC07", "普通换日"), ("GC19", "跨农历月"), ("GC20", "跨农历年")]:
        c = by_id[src_id]["birth"]
        lu = solar_to_lunar(c["year"], c["month"], c["day"])
        specs.append((lu["year"], lu["month"], lu["day"], lu["leap"], c["hour"], c["minute"], c["gender"],
                      desc + "（对应 " + src_id + "）", src_id))
    specs += [
        (2023, 2, lunar_month_days(2023, 2, False), False, 23, 59, "FEMALE", "二月末换日进入闰二月", None),
        (2023, 2, 15, True, 23, 0, "FEMALE", "闰二月十五换日至闰二月十六", None),
        (2023, 2, lunar_month_days(2023, 2, True), True, 23, 59, "FEMALE", "闰二月末换日进入三月", None),
        (2033, 11, lunar_month_days(2033, 11, True), True, 23, 59, "FEMALE", "闰十一月末换日进入十二月", None),
    ]
    for n, (y, m, d, lp, h, mi, g, desc, src_id) in enumerate(specs, start=len(cases) + 1):
        birth = {"calendarType": "LUNAR", "year": y, "month": m, "day": d, "hour": h, "minute": mi,
                 "leapMonth": lp, "gender": g}
        variants = [{"ziHourDayChange": "ZI_START_23"}]
        if src_id is None:
            variants += [{"ziHourDayChange": "ZI_START_23", "leapMonthRule": "SPLIT_15"}]
        c = {"id": "GC%02d" % n,
             "title": "农历输入晚子时 %02d:%02d：农历%d年%s%d月%d日，%s" % (h, mi, y, "闰" if lp else "", m, d, desc),
             "tags": ["农历输入", "晚子时", "子时"] + (["闰月"] if lp or (y == 2023) else []),
             "birth": birth, "variants": variants}
        if src_id:
            c["equivalentSolarCase"] = src_id
        cases.append(c)
    cases.append({
        "id": "GC%02d" % (len(cases) + 1),
        "title": "农历输入只传 hourBranch=子：按早子时，ZI_START_23 不换日",
        "tags": ["农历输入", "hourBranch", "子时", "早子时"],
        "birth": {"calendarType": "LUNAR", "year": 2023, "month": 2,
                  "day": lunar_month_days(2023, 2, True), "hourBranch": "子", "leapMonth": True, "gender": "MALE"},
        "variants": [{"ziHourDayChange": "ZI_START_23"}],
    })
    return cases


def slim_variant(chart):
    keep = ["lunarYear", "lunarMonth", "lunarDay", "leapMonth", "effectiveLunarMonth", "yearGanZhi",
            "mingPalaceBranch", "shenPalaceBranch", "fiveElementBureau", "ziweiBranch", "tianfuBranch",
            "sihua", "majorLimitDirection", "minorLimitDirection", "yinYangGender", "solarDate"]
    return {k: chart[k] for k in keep}


def switched_day_ganzhi(birth, chart):
    d = datetime.date.fromisoformat(chart["solarDate"])
    opts = chart["appliedOptions"]
    if birth.get("hour") == 23 and opts["ziHourDayChange"] == "ZI_START_23":
        d += datetime.timedelta(days=1)
    return day_ganzhi(d)


def generate():
    problems = self_check()
    cases = materialize_cases()
    out_cases = []
    for c in cases:
        chart = build_chart(c["birth"], c.get("options"), c.get("targetYear", 2026))
        item = {"id": c["id"], "title": c["title"], "tags": c["tags"], "input": c["birth"],
                "options": chart["appliedOptions"], "expected": chart}
        if c.get("variants"):
            vs = []
            for v in c["variants"]:
                vc = build_chart(c["birth"], v)
                ve = slim_variant(vc)
                if c["birth"].get("calendarType") == "LUNAR" and "ziHourDayChange" in v:
                    ve["dayGanZhi"] = switched_day_ganzhi(c["birth"], vc)
                    ve["hourBranch"] = vc["hourBranch"]
                vs.append({"options": v, "expected": ve})
            item["variants"] = vs
        if c.get("equivalentSolarCase"):
            item["equivalentSolarCase"] = c["equivalentSolarCase"]
        out_cases.append(item)

    by_out = {c["id"]: c for c in out_cases}
    for c in out_cases:
        sid = c.get("equivalentSolarCase")
        if not sid:
            continue
        other = by_out[sid]
        for a, b in [(c["expected"], other["expected"]),
                     (c["variants"][0]["expected"], other["variants"][0]["expected"])]:
            for k in a:
                if k in b and k not in ("calendarCrossCheck", "notes") and a[k] != b[k]:
                    problems.append("%s 与 %s 农历/公历结果不一致：%s" % (c["id"], sid, k))
    coverage = summarize(out_cases)
    doc = {
        "title": "紫微斗数标准命盘校验用例（golden cases）",
        "generatedBy": "reference_anxing.py",
        "generatedAt": datetime.datetime.now().strftime("%Y-%m-%d %H:%M (UTC+8)"),
        "calendarLibraries": calendar_libs(),
        "defaultOptions": DEFAULT_OPTIONS,
        "conventions": {
            "yearBoundary": "农历正月初一",
            "palaceOrder": PALACE_ORDER,
            "palaceOrderClassic": PALACE_ORDER_CLASSIC,
            "branchIndex": "子=0 … 亥=11",
            "age": "虚岁",
        },
        "selfCheckProblems": problems,
        "coverage": coverage,
        "cases": out_cases,
    }
    return doc


def summarize(cases):
    cov = {"count": len(cases), "bureaus": {}, "yinYangGender": {}, "leapMonth": 0, "lateZi": 0,
           "earlyZi": 0, "day1": 0, "day30": 0, "gengYear": 0, "renYear": 0, "mingShenSame": 0}
    for c in cases:
        e = c["expected"]
        cov["bureaus"][e["fiveElementBureau"]] = cov["bureaus"].get(e["fiveElementBureau"], 0) + 1
        cov["yinYangGender"][e["yinYangGender"]] = cov["yinYangGender"].get(e["yinYangGender"], 0) + 1
        cov["leapMonth"] += 1 if e["leapMonth"] else 0
        h = c["input"].get("hour")
        if h == 23:
            cov["lateZi"] += 1
        if h == 0:
            cov["earlyZi"] += 1
        cov["day1"] += 1 if e["lunarDay"] == 1 else 0
        cov["day30"] += 1 if e["lunarDay"] == 30 else 0
        cov["gengYear"] += 1 if e["yearGanZhi"][0] == "庚" else 0
        cov["renYear"] += 1 if e["yearGanZhi"][0] == "壬" else 0
        cov["mingShenSame"] += 1 if e["mingShenSamePalace"] else 0
    return cov


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--solar")
    ap.add_argument("--lunar")
    ap.add_argument("--leap", action="store_true")
    ap.add_argument("--hour", type=int)
    ap.add_argument("--minute", type=int, default=0)
    ap.add_argument("--hour-branch")
    ap.add_argument("--gender", default="MALE")
    ap.add_argument("--out", default=os.path.join(HERE, "golden-cases.json"))
    args = ap.parse_args()
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if args.solar or args.lunar:
        src = args.solar or args.lunar
        y, m, d = [int(x) for x in src.split("-")]
        birth = {"calendarType": "SOLAR" if args.solar else "LUNAR", "year": y, "month": m, "day": d,
                 "hour": args.hour, "minute": args.minute, "hourBranch": args.hour_branch,
                 "leapMonth": args.leap, "gender": args.gender}
        print(json.dumps(build_chart(birth), ensure_ascii=False, indent=2))
        return
    doc = generate()
    if args.check:
        old = json.load(open(args.out, encoding="utf-8"))
        a = json.dumps(old["cases"], ensure_ascii=False, sort_keys=True)
        b = json.dumps(doc["cases"], ensure_ascii=False, sort_keys=True)
        print("一致" if a == b else "不一致")
        print(json.dumps(doc["coverage"], ensure_ascii=False))
        print("selfCheck", doc["selfCheckProblems"])
        return
    with open(args.out, "w", encoding="utf-8", newline="\n") as f:
        json.dump(doc, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("written", args.out)
    print(json.dumps(doc["coverage"], ensure_ascii=False))
    print("selfCheck", doc["selfCheckProblems"])
    print("libs", doc["calendarLibraries"])


if __name__ == "__main__":
    main()
