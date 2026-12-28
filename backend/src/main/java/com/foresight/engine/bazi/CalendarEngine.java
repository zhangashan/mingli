package com.foresight.engine.bazi;

import com.nlf.calendar.Lunar;
import com.nlf.calendar.LunarMonth;
import com.nlf.calendar.LunarYear;
import com.nlf.calendar.Solar;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Gregorian/lunar conversion and the twelve 节 solar terms (Beijing time). */
public final class CalendarEngine {
    public static final int MIN_YEAR = 1900;
    public static final int MAX_YEAR = 2100;

    /** Ordered from 立春; index i corresponds to month branch (i + 2) % 12. */
    public static final List<String> JIE = List.of("立春", "惊蛰", "清明", "立夏", "芒种", "小暑", "立秋", "白露", "寒露", "立冬", "大雪", "小寒");
    /** 各节气月内的中气，下标与 JIE 对应。 */
    public static final List<String> QI = List.of("雨水", "春分", "谷雨", "小满", "夏至", "大暑", "处暑", "秋分", "霜降", "小雪", "冬至", "大寒");
    private static final Map<Integer, List<LocalDateTime>> QI_CACHE = new ConcurrentHashMap<>();

    public record Term(String name, int index, LocalDateTime time) {
        public int zhiIndex() { return (index + 2) % 12; }
    }

    private static final Map<Integer, List<Term>> CACHE = new ConcurrentHashMap<>();
    /** 2000-01-07 is a 甲子 day. */
    private static final LocalDate DAY_ANCHOR = LocalDate.of(2000, 1, 7);

    private CalendarEngine() {}

    public static List<Term> termsOf(int year) {
        return CACHE.computeIfAbsent(year, y -> {
            Map<String, Solar> table = Solar.fromYmd(y, 6, 1).getLunar().getJieQiTable();
            List<Term> out = new ArrayList<>();
            for (int i = 0; i < JIE.size(); i++) {
                LocalDateTime t = toLdt(table.get(JIE.get(i))).truncatedTo(ChronoUnit.MINUTES);
                if (t.getYear() != y) throw new IllegalStateException("solar term year mismatch " + JIE.get(i) + " " + t);
                out.add(new Term(JIE.get(i), i, t));
            }
            out.sort(Comparator.comparing(Term::time));
            return List.copyOf(out);
        });
    }

    /** 该节所开启的节气月内的中气时刻（北京时间）。 */
    public static LocalDateTime qiAfter(Term jie) {
        int y = jie.time().getYear();
        List<LocalDateTime> qs = QI_CACHE.computeIfAbsent(y, yy -> {
            // 6tail 的 getJieQiTable() 含上一年冬至（键名 "冬至"），本年冬至在次年表或 "DONG_ZHI"
            Map<String, Solar> table = Solar.fromYmd(yy, 6, 1).getLunar().getJieQiTable();
            Map<String, Solar> next = Solar.fromYmd(yy + 1, 6, 1).getLunar().getJieQiTable();
            List<LocalDateTime> out = new ArrayList<>();
            for (String name : QI) {
                Solar s = table.get(name);
                if (s == null || s.getYear() != yy) s = next.get(name);
                if (s == null) throw new IllegalStateException("missing solar term " + name);
                LocalDateTime t = toLdt(s).truncatedTo(ChronoUnit.MINUTES);
                if (t.getYear() != yy) throw new IllegalStateException("solar term year mismatch " + name + " " + t);
                out.add(t);
            }
            return List.copyOf(out);
        });
        return qs.get(jie.index());
    }

    public static Term term(int year, String name) {
        return termsOf(year).stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    private static List<Term> around(int year) {
        List<Term> all = new ArrayList<>();
        all.addAll(termsOf(year - 1));
        all.addAll(termsOf(year));
        all.addAll(termsOf(year + 1));
        return all;
    }

    /** Latest 节 at or before t. */
    public static Term prevTerm(LocalDateTime t) {
        Term found = null;
        for (Term x : around(t.getYear())) if (!x.time().isAfter(t)) found = x;
        return found;
    }

    /** First 节 after t. */
    public static Term nextTerm(LocalDateTime t) {
        for (Term x : around(t.getYear())) if (x.time().isAfter(t)) return x;
        throw new IllegalStateException();
    }

    public static int baziYear(LocalDateTime t) {
        return t.isBefore(term(t.getYear(), "立春").time()) ? t.getYear() - 1 : t.getYear();
    }

    public static int yearIndex(LocalDateTime t) { return BaziTables.yearIndex(baziYear(t)); }

    public static int monthIndex(LocalDateTime t) {
        Term term = prevTerm(t);
        int yearStem = yearIndex(t) % 10;
        int stem = ((yearStem % 5) * 2 + 2 + term.index()) % 10;
        return BaziTables.indexOf(BaziTables.GAN.get(stem) + BaziTables.ZHI.get(term.zhiIndex()));
    }

    public static int dayIndex(LocalDate d) {
        return (int) Math.floorMod(ChronoUnit.DAYS.between(DAY_ANCHOR, d), 60L);
    }

    public static int hourBranch(int hour) { return ((hour + 1) / 2) % 12; }

    public static int hourIndex(int dayStem, int branch) {
        int stem = ((dayStem % 5) * 2 + branch) % 10;
        return BaziTables.indexOf(BaziTables.GAN.get(stem) + BaziTables.ZHI.get(branch));
    }

    public static LocalDate lunarToSolar(int y, int m, int d, boolean leap) {
        if (y < MIN_YEAR || y > MAX_YEAR) throw new ApiException(ErrorCode.INVALID_DATE, "农历年份超出支持范围（1900–2100）");
        if (m < 1 || m > 12) throw new ApiException(ErrorCode.INVALID_DATE, "农历月份无效");
        if (leap && LunarYear.fromYear(y).getLeapMonth() != m) throw new ApiException(ErrorCode.INVALID_DATE, "该年不存在此闰月");
        int lm = leap ? -m : m;
        LunarMonth month = LunarMonth.fromYm(y, lm);
        if (month == null || d < 1 || d > month.getDayCount()) throw new ApiException(ErrorCode.INVALID_DATE, "农历日期不存在");
        Solar s = Lunar.fromYmd(y, lm, d).getSolar();
        return LocalDate.of(s.getYear(), s.getMonth(), s.getDay());
    }

    public static String lunarText(LocalDate d) {
        Lunar l = Solar.fromYmd(d.getYear(), d.getMonthValue(), d.getDayOfMonth()).getLunar();
        return l.getYearInChinese() + "年" + l.getMonthInChinese() + "月" + l.getDayInChinese();
    }

    /** Equation of time in minutes (NOAA approximation). */
    public static double equationOfTime(LocalDateTime t) {
        double hour = t.getHour() + t.getMinute() / 60.0;
        double g = 2 * Math.PI / 365 * (t.getDayOfYear() - 1 + (hour - 12) / 24);
        return 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g)
                - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
    }

    public static LocalDateTime trueSolar(LocalDateTime beijing, double longitude) {
        double minutes = (longitude - 120.0) * 4.0 + equationOfTime(beijing);
        return beijing.plusSeconds(Math.round(minutes * 60));
    }

    public static long minutesBetween(LocalDateTime a, LocalDateTime b) {
        return Duration.between(a, b).toMinutes();
    }

    private static LocalDateTime toLdt(Solar s) {
        return LocalDateTime.of(s.getYear(), s.getMonth(), s.getDay(), s.getHour(), s.getMinute(), s.getSecond());
    }
}
