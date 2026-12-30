package com.foresight.engine.ziwei;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 紫微斗数流派与排盘口径配置。
 * 默认口径全部遵循《紫微斗数全书》及通行主流，所有存在流派差异的口径均抽象为可切换枚举常量。
 */
public final class ZiweiConfig {
    private ZiweiConfig() {}

    /** 生年四化流派（主要差异在庚干、壬干）。 */
    public enum SihuaSchool {
        /** 默认：庚阳武阴同、壬梁紫左武（通行主流与本批文献口径）。 */
        QUANSHU_MAINSTREAM,
        /** 异说：庚阳武府同（庚干化科为天府）。 */
        GENG_FU_TONG,
        /** 异说：壬梁紫府武（壬干化科为天府）。 */
        REN_LIANG_ZI_FU_WU
    }

    /** 大限顺逆口径。 */
    public enum MajorLimitRule {
        /** 默认：阳男阴女顺行、阴男阳女逆行（《紫微斗数全书》大限专论正文）。 */
        YIN_YANG_GENDER,
        /** 异说：全书注文所载不论阴阳男女皆自兄弟宫逆行之说。 */
        ALL_REVERSE_BROTHER
    }

    /** 小限顺逆口径。 */
    public enum MinorLimitRule {
        /** 默认：不论阴阳，男顺女逆（《紫微斗数全书》小限专论正文及主流）。 */
        GENDER_ONLY,
        /** 异说：阳男阴女顺行、阴男阳女逆行（《紫微斗数全书》小限注文）。 */
        YIN_YANG_GENDER
    }

    /** 子时换日口径。 */
    public enum ZiHourDayChange {
        /** 默认：00:00 换日（23:00–23:59 为当日晚子时，不跨日）。 */
        MIDNIGHT_0,
        /** 异说：23:00 起即按次日农历日期排盘。 */
        ZI_START_23
    }

    /** 农历闰月处理口径。 */
    public enum LeapMonthRule {
        /** 默认：闰月作下月论。 */
        AS_NEXT_MONTH,
        /** 异说：闰月作本月论。 */
        AS_CURRENT_MONTH,
        /** 异说：闰月十五日及以前作本月，十六日起作下月。 */
        SPLIT_15
    }

    public static final SihuaSchool DEFAULT_SIHUA_SCHOOL = SihuaSchool.QUANSHU_MAINSTREAM;
    public static final MajorLimitRule DEFAULT_MAJOR_LIMIT_RULE = MajorLimitRule.YIN_YANG_GENDER;
    public static final MinorLimitRule DEFAULT_MINOR_LIMIT_RULE = MinorLimitRule.GENDER_ONLY;
    public static final ZiHourDayChange DEFAULT_ZI_HOUR_DAY_CHANGE = ZiHourDayChange.MIDNIGHT_0;
    public static final LeapMonthRule DEFAULT_LEAP_MONTH_RULE = LeapMonthRule.AS_NEXT_MONTH;

    public static Map<String, String> optionDescriptions() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("sihuaSchool", "QUANSHU_MAINSTREAM(默认: 庚阳武阴同/壬梁紫左武) | GENG_FU_TONG(庚阳武府同) | REN_LIANG_ZI_FU_WU(壬梁紫府武)");
        m.put("majorLimitRule", "YIN_YANG_GENDER(默认: 阳男阴女顺行、阴男阳女逆行) | ALL_REVERSE_BROTHER(全书注文异说)");
        m.put("minorLimitRule", "GENDER_ONLY(默认: 男顺女逆) | YIN_YANG_GENDER(阳男阴女顺行、阴男阳女逆行)");
        m.put("ziHourDayChange", "MIDNIGHT_0(默认: 0时换日) | ZI_START_23(23时换日)");
        m.put("leapMonthRule", "AS_NEXT_MONTH(默认: 闰月作下月) | AS_CURRENT_MONTH(闰月作本月) | SPLIT_15(十五日前作本月、十六日起作下月)");
        return Map.copyOf(m);
    }
}
