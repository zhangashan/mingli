package com.foresight.engine.ziwei;

import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import com.foresight.dto.Ziwei.*;
import com.foresight.engine.bazi.CalendarEngine;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.nlf.calendar.Lunar;
import com.nlf.calendar.LunarMonth;
import com.nlf.calendar.LunarYear;
import com.nlf.calendar.Solar;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

import static com.foresight.engine.ziwei.ZiweiTables.*;

/**
 * 紫微斗数排盘核心引擎。
 * 复用项目既有 cn.6tail:lunar 历法依赖，输出十二宫、十四主星及亮度、辅煞杂曜、生年四化、大限小限与三方四正索引。
 */
@Component
public class ZiweiChartEngine {

    public ChartResult calculate(Birth birth, Options rawOptions) {
        if (birth == null) throw ApiException.invalid("birth", "缺少出生信息");
        Options opts = (rawOptions == null ? Options.defaults() : rawOptions).resolved(LocalDate.now().getYear());

        int hourIdx = resolveHourIndex(birth);
        String hourBranch = BRANCHES.get(hourIdx);
        int rawHour = birth.hour() != null ? birth.hour() : hourIdx * 2;
        int rawMinute = birth.resolvedMinute();

        // 1. 公历/农历互转
        LocalDate solarDate;
        int lunarYear, lunarMonth, lunarDay;
        boolean leapMonth;
        Lunar lunar;

        if (birth.resolvedCalendarType() == CalendarType.LUNAR) {
            int y = birth.year(), m = birth.month(), d = birth.day();
            boolean leap = birth.isLeapMonth();
            validateLunar(y, m, d, leap);
            int lm = leap ? -m : m;
            lunar = Lunar.fromYmdHms(y, lm, d, rawHour, rawMinute, 0);
            Solar s = lunar.getSolar();
            solarDate = LocalDate.of(s.getYear(), s.getMonth(), s.getDay());
            lunarYear = y;
            lunarMonth = m;
            lunarDay = d;
            leapMonth = leap;
            // 农历输入与公历输入采用同一换日口径，经公历进一天，自然处理跨月、闰月和跨年。
            // solarDate 保留用户输入的原始日期，与公历输入的输出保持一致。
            if (rawHour == 23 && opts.ziHourDayChange() == ZiweiConfig.ZiHourDayChange.ZI_START_23) {
                LocalDate effectiveSolar = solarDate.plusDays(1);
                lunar = Solar.fromYmdHms(effectiveSolar.getYear(), effectiveSolar.getMonthValue(), effectiveSolar.getDayOfMonth(),
                        0, rawMinute, 0).getLunar();
                lunarYear = lunar.getYear();
                int rawLm = lunar.getMonth();
                leapMonth = rawLm < 0;
                lunarMonth = Math.abs(rawLm);
                lunarDay = lunar.getDay();
            }
        } else {
            solarDate = validateSolar(birth.year(), birth.month(), birth.day());
            LocalDate effectiveSolar = (rawHour == 23 && opts.ziHourDayChange() == ZiweiConfig.ZiHourDayChange.ZI_START_23)
                    ? solarDate.plusDays(1)
                    : solarDate;
            int effHour = (rawHour == 23 && opts.ziHourDayChange() == ZiweiConfig.ZiHourDayChange.ZI_START_23) ? 0 : rawHour;
            lunar = Solar.fromYmdHms(effectiveSolar.getYear(), effectiveSolar.getMonthValue(), effectiveSolar.getDayOfMonth(),
                    effHour, rawMinute, 0).getLunar();
            lunarYear = lunar.getYear();
            int rawLm = lunar.getMonth();
            leapMonth = rawLm < 0;
            lunarMonth = Math.abs(rawLm);
            lunarDay = lunar.getDay();
        }

        // 2. 闰月折算有效生月（1..12）
        int effMonth = resolveEffectiveMonth(lunarMonth, lunarDay, leapMonth, opts.leapMonthRule());

        // 3. 四柱干支（紫微年干支以农历年为准）
        String yearStem = lunar.getYearGan();
        String yearBranch = lunar.getYearZhi();
        int yearStemIdx = stemIndex(yearStem);
        int yearBranchIdx = branchIndex(yearBranch);
        String yearGanZhi = yearStem + yearBranch;
        String monthGanZhi = lunar.getMonthInGanZhi();
        String dayGanZhi = lunar.getDayInGanZhi();
        String hourGanZhi = lunar.getTimeInGanZhi();
        String lunarDateText = lunar.getYearInChinese() + "年" + (leapMonth ? "闰" : "")
                + lunar.getMonthInChinese() + "月" + lunar.getDayInChinese();

        // 4. 命宫、身宫（寅宫=2 起正月顺数生月，再起子时逆数生时为命、顺数生时为身）
        int mingIdx = mod12(2 + (effMonth - 1) - hourIdx);
        int shenIdx = mod12(2 + (effMonth - 1) + hourIdx);

        // 5. 十二宫名称（命宫起逆行）与五虎遁宫干
        String[] palaceNames = new String[12];
        for (int k = 0; k < 12; k++) {
            palaceNames[mod12(mingIdx - k)] = PALACE_ORDER.get(k);
        }
        int yinStemIdx = ((yearStemIdx % 5) * 2 + 2) % 10;
        String[] palaceStems = new String[12];
        for (int b = 0; b < 12; b++) {
            palaceStems[b] = STEMS.get(mod10(yinStemIdx + mod12(b - 2)));
        }

        // 6. 五行局
        String bureau = bureauOf(stemIndex(palaceStems[mingIdx]), mingIdx);
        int bureauNum = BUREAU_NUMBER.get(bureau);

        // 7. 生年四化（星 -> 禄/权/科/忌）
        List<String> sihuaStars = sihuaFor(yearStem, opts.sihuaSchool());
        Map<String, String> starToSihua = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            starToSihua.put(sihuaStars.get(i), SIHUA_TYPES.get(i));
        }

        // 8. 安十四主星、常用辅煞星与杂曜
        List<List<StarInfo>> mainByBranch = initBuckets();
        List<List<StarInfo>> auxByBranch = initBuckets();
        List<List<StarInfo>> shaByBranch = initBuckets();
        List<List<StarInfo>> miscByBranch = initBuckets();
        Map<String, Integer> starBranch = new HashMap<>();

        int ziweiIdx = calcZiweiBranch(bureauNum, lunarDay);
        int tianfuIdx = mod12(4 - ziweiIdx);
        for (var e : ZIWEI_SERIES.entrySet()) {
            place(mainByBranch, starBranch, mod12(ziweiIdx + e.getValue()), e.getKey(), "MAIN", starToSihua);
        }
        for (var e : TIANFU_SERIES.entrySet()) {
            place(mainByBranch, starBranch, mod12(tianfuIdx + e.getValue()), e.getKey(), "MAIN", starToSihua);
        }

        // 常用辅星：左辅、右弼、文昌、文曲、天魁、天钺、禄存、天马
        place(auxByBranch, starBranch, mod12(4 + effMonth - 1), "左辅", "AUX", starToSihua);
        place(auxByBranch, starBranch, mod12(10 - (effMonth - 1)), "右弼", "AUX", starToSihua);
        place(auxByBranch, starBranch, mod12(10 - hourIdx), "文昌", "AUX", starToSihua);
        place(auxByBranch, starBranch, mod12(4 + hourIdx), "文曲", "AUX", starToSihua);
        place(auxByBranch, starBranch, branchIndex(KUI_BY_STEM.get(yearStem)), "天魁", "AUX", starToSihua);
        place(auxByBranch, starBranch, branchIndex(YUE_BY_STEM.get(yearStem)), "天钺", "AUX", starToSihua);
        int lucunIdx = branchIndex(LUCUN_BY_STEM.get(yearStem));
        place(auxByBranch, starBranch, lucunIdx, "禄存", "AUX", starToSihua);
        place(auxByBranch, starBranch, branchIndex(TIANMA_BY_BRANCH.get(yearBranch)), "天马", "AUX", starToSihua);

        // 六煞星：擎羊、陀罗、火星、铃星、地空、地劫
        place(shaByBranch, starBranch, mod12(lucunIdx + 1), "擎羊", "SHA", starToSihua);
        place(shaByBranch, starBranch, mod12(lucunIdx - 1), "陀罗", "SHA", starToSihua);
        place(shaByBranch, starBranch, mod12(branchIndex(HUO_START_BY_BRANCH.get(yearBranch)) + hourIdx), "火星", "SHA", starToSihua);
        place(shaByBranch, starBranch, mod12(branchIndex(LING_START_BY_BRANCH.get(yearBranch)) + hourIdx), "铃星", "SHA", starToSihua);
        place(shaByBranch, starBranch, mod12(11 - hourIdx), "地空", "SHA", starToSihua);
        place(shaByBranch, starBranch, mod12(11 + hourIdx), "地劫", "SHA", starToSihua);

        // 常见杂曜
        int hongluanIdx = mod12(3 - yearBranchIdx);
        place(miscByBranch, starBranch, hongluanIdx, "红鸾", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(hongluanIdx + 6), "天喜", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(9 + effMonth - 1), "天刑", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(1 + effMonth - 1), "天姚", "MISC", starToSihua);
        for (String jk : JIEKONG_BY_STEM.get(yearStem)) {
            place(miscByBranch, starBranch, branchIndex(jk), "截空", "MISC", starToSihua);
        }
        place(miscByBranch, starBranch, branchIndex(GUCHEN_BY_BRANCH.get(yearBranch)), "孤辰", "MISC", starToSihua);
        place(miscByBranch, starBranch, branchIndex(GUASU_BY_BRANCH.get(yearBranch)), "寡宿", "MISC", starToSihua);
        place(miscByBranch, starBranch, branchIndex(HUAGAI_BY_BRANCH.get(yearBranch)), "华盖", "MISC", starToSihua);
        place(miscByBranch, starBranch, branchIndex(XIANCHI_BY_BRANCH.get(yearBranch)), "咸池", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(4 + yearBranchIdx), "龙池", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(10 - yearBranchIdx), "凤阁", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(6 - yearBranchIdx), "天哭", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(6 + yearBranchIdx), "天虚", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(6 + hourIdx), "台辅", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(2 + hourIdx), "封诰", "MISC", starToSihua);
        place(miscByBranch, starBranch, branchIndex(TIANGUAN_BY_STEM.get(yearStem)), "天官", "MISC", starToSihua);
        place(miscByBranch, starBranch, branchIndex(TIANFU_STAR_BY_STEM.get(yearStem)), "天福", "MISC", starToSihua);
        // 天伤固定在奴仆宫（对外称交友宫），天使固定在疾厄宫。
        place(miscByBranch, starBranch, mod12(mingIdx - PALACE_ORDER.indexOf("交友宫")), "天伤", "MISC", starToSihua);
        place(miscByBranch, starBranch, mod12(mingIdx - PALACE_ORDER.indexOf("疾厄宫")), "天使", "MISC", starToSihua);

        // 9. 四化汇总
        List<SihuaInfo> sihuaList = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            String star = sihuaStars.get(i);
            Integer b = starBranch.get(star);
            sihuaList.add(new SihuaInfo(
                    SIHUA_TYPES.get(i),
                    star,
                    b != null ? BRANCHES.get(b) : null,
                    b != null ? palaceNames[b] : null
            ));
        }

        // 10. 阴阳男女、大限与小限
        boolean yangYear = (yearStemIdx % 2 == 0);
        boolean male = (birth.gender() == Gender.MALE);
        String yinYangGender = (yangYear ? "阳" : "阴") + (male ? "男" : "女");
        boolean yangMaleYinFemale = (yangYear && male) || (!yangYear && !male);

        int majorDir;
        int majorStartPalace;
        if (opts.majorLimitRule() == ZiweiConfig.MajorLimitRule.ALL_REVERSE_BROTHER) {
            majorDir = -1;
            majorStartPalace = mod12(mingIdx - 1);
        } else {
            majorDir = yangMaleYinFemale ? 1 : -1;
            majorStartPalace = mingIdx;
        }

        AgeRange[] majorByBranch = new AgeRange[12];
        List<MajorLimitInfo> majorLimits = new ArrayList<>(12);
        for (int k = 0; k < 12; k++) {
            int b = mod12(majorStartPalace + k * majorDir);
            int startAge = bureauNum + k * 10;
            int endAge = startAge + 9;
            majorByBranch[b] = new AgeRange(startAge, endAge);
            majorLimits.add(new MajorLimitInfo(k + 1, BRANCHES.get(b), palaceNames[b],
                    palaceStems[b] + BRANCHES.get(b), startAge, endAge));
        }

        int minorStart = branchIndex(MINOR_LIMIT_START.get(yearBranch));
        int minorDir = (opts.minorLimitRule() == ZiweiConfig.MinorLimitRule.YIN_YANG_GENDER)
                ? (yangMaleYinFemale ? 1 : -1)
                : (male ? 1 : -1);
        List<List<Integer>> minorAgesByBranch = new ArrayList<>(12);
        for (int i = 0; i < 12; i++) minorAgesByBranch.add(new ArrayList<>());
        for (int age = 1; age <= 96; age++) {
            int b = mod12(minorStart + (age - 1) * minorDir);
            minorAgesByBranch.get(b).add(age);
        }

        // 11. 组装十二宫（固定按子=0..亥=11）
        List<PalaceInfo> palaces = new ArrayList<>(12);
        for (int b = 0; b < 12; b++) {
            String br = BRANCHES.get(b);
            SanFangSiZheng sfsz = new SanFangSiZheng(
                    br,
                    BRANCHES.get(mod12(b + 6)),
                    List.of(BRANCHES.get(mod12(b + 4)), BRANCHES.get(mod12(b + 8))),
                    List.of(BRANCHES.get(mod12(b - 1)), BRANCHES.get(mod12(b + 1)))
            );
            palaces.add(new PalaceInfo(
                    b, br, palaceStems[b], palaceStems[b] + br, palaceNames[b],
                    b == mingIdx, b == shenIdx,
                    List.copyOf(mainByBranch.get(b)),
                    List.copyOf(auxByBranch.get(b)),
                    List.copyOf(shaByBranch.get(b)),
                    List.copyOf(miscByBranch.get(b)),
                    majorByBranch[b],
                    List.copyOf(minorAgesByBranch.get(b)),
                    sfsz
            ));
        }

        // 12. 命主、身主、流年虚岁、当值大限/小限、斗君
        String mingZhu = MING_ZHU_BY_BRANCH.get(BRANCHES.get(mingIdx));
        String shenZhu = SHEN_ZHU_BY_BRANCH.get(yearBranch);
        int targetYear = opts.targetYear();
        int nominalAge = Math.max(1, targetYear - lunarYear + 1);
        MajorLimitInfo currentMajor = majorLimits.stream()
                .filter(ml -> nominalAge >= ml.startAge() && nominalAge <= ml.endAge())
                .findFirst().orElse(null);
        String currentMinorBranch = BRANCHES.get(mod12(minorStart + (nominalAge - 1) * minorDir));
        int targetYearBranchIdx = mod12(targetYear - 4);
        String douJunBranch = BRANCHES.get(mod12(targetYearBranchIdx - (effMonth - 1) + hourIdx));

        return new ChartResult(
                solarDate.toString(),
                lunarDateText,
                lunarYear,
                lunarMonth,
                lunarDay,
                leapMonth,
                effMonth,
                hourBranch,
                birth.gender(),
                yinYangGender,
                yearGanZhi,
                monthGanZhi,
                dayGanZhi,
                hourGanZhi,
                BRANCHES.get(mingIdx),
                BRANCHES.get(shenIdx),
                palaceNames[shenIdx],
                bureau,
                bureauNum,
                mingZhu,
                shenZhu,
                List.copyOf(sihuaList),
                List.copyOf(palaces),
                List.copyOf(majorLimits),
                targetYear,
                nominalAge,
                currentMajor,
                currentMinorBranch,
                douJunBranch,
                opts
        );
    }

    /** 按五行局与农历生日（1..30）推紫微星所在地支索引（0=子..11=亥）。 */
    public static int calcZiweiBranch(int bureauNumber, int lunarDay) {
        int rem = lunarDay % bureauNumber;
        if (rem == 0) {
            int q = lunarDay / bureauNumber;
            return mod12(2 + q - 1);
        }
        int pad = bureauNumber - rem;
        int q = (lunarDay + pad) / bureauNumber;
        int base = mod12(2 + q - 1);
        return (pad % 2 == 1) ? mod12(base - pad) : mod12(base + pad);
    }

    private static int resolveHourIndex(Birth birth) {
        if (birth.hour() != null) {
            int h = birth.hour();
            if (h < 0 || h > 23) throw ApiException.invalid("birth.hour", "小时须在 0–23 之间");
            return ((h + 1) / 2) % 12;
        }
        if (birth.hourBranch() != null && !birth.hourBranch().isBlank()) {
            String hb = birth.hourBranch().trim();
            if (hb.endsWith("时") && hb.length() == 2) hb = hb.substring(0, 1);
            int idx = BRANCHES.indexOf(hb);
            if (idx < 0) throw ApiException.invalid("birth.hourBranch", "无效时辰地支: " + birth.hourBranch());
            return idx;
        }
        throw ApiException.invalid("birth.hour", "请提供出生小时（hour）或时辰地支（hourBranch）");
    }

    private static int resolveEffectiveMonth(int lunarMonth, int lunarDay, boolean leapMonth, ZiweiConfig.LeapMonthRule rule) {
        if (!leapMonth) return lunarMonth;
        return switch (rule) {
            case AS_CURRENT_MONTH -> lunarMonth;
            case AS_NEXT_MONTH -> (lunarMonth % 12) + 1;
            case SPLIT_15 -> lunarDay <= 15 ? lunarMonth : (lunarMonth % 12) + 1;
        };
    }

    private static LocalDate validateSolar(int y, int m, int d) {
        if (y < CalendarEngine.MIN_YEAR || y > CalendarEngine.MAX_YEAR) {
            throw new ApiException(ErrorCode.INVALID_DATE, "公历年份超出支持范围（1900–2100）");
        }
        try {
            return LocalDate.of(y, m, d);
        } catch (RuntimeException e) {
            throw new ApiException(ErrorCode.INVALID_DATE, "公历日期无效");
        }
    }

    private static void validateLunar(int y, int m, int d, boolean leap) {
        if (y < CalendarEngine.MIN_YEAR || y > CalendarEngine.MAX_YEAR) {
            throw new ApiException(ErrorCode.INVALID_DATE, "农历年份超出支持范围（1900–2100）");
        }
        if (m < 1 || m > 12) throw new ApiException(ErrorCode.INVALID_DATE, "农历月份无效");
        if (leap && LunarYear.fromYear(y).getLeapMonth() != m) {
            throw new ApiException(ErrorCode.INVALID_DATE, "该年不存在此闰月");
        }
        LunarMonth lm = LunarMonth.fromYm(y, leap ? -m : m);
        if (lm == null || d < 1 || d > lm.getDayCount()) {
            throw new ApiException(ErrorCode.INVALID_DATE, "农历日期不存在");
        }
    }

    private static List<List<StarInfo>> initBuckets() {
        List<List<StarInfo>> out = new ArrayList<>(12);
        for (int i = 0; i < 12; i++) out.add(new ArrayList<>());
        return out;
    }

    private static void place(List<List<StarInfo>> buckets, Map<String, Integer> starBranch,
                              int branchIdx, String starName, String category, Map<String, String> starToSihua) {
        String br = BRANCHES.get(branchIdx);
        Brightness b = brightnessOf(br, starName);
        buckets.get(branchIdx).add(new StarInfo(
                starName,
                category,
                b != null ? b.label() : null,
                b != null ? b.score() : null,
                starToSihua.get(starName)
        ));
        starBranch.putIfAbsent(starName, branchIdx);
    }
}
