package com.foresight.retention;

import com.foresight.domain.Times;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.CalendarEngine;
import com.foresight.exception.ApiException;
import com.nlf.calendar.Lunar;
import com.nlf.calendar.Solar;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * 每日干支历与节气：使用项目现有历法（6tail lunar 与 CalendarEngine）计算。
 * 只输出干支、农历与节气时刻，不含神煞、宜忌、吉凶。
 */
@Service
public class AlmanacService {
    private static final DateTimeFormatter MIN = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final String[] WEEK = {"一", "二", "三", "四", "五", "六", "日"};
    /** 二十四节气，按立春起。 */
    static final List<String> TERMS_24 = List.of("立春", "雨水", "惊蛰", "春分", "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
            "小暑", "大暑", "立秋", "处暑", "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至", "小寒", "大寒");

    public record Pillar(String ganZhi, String gan, String zhi) {
        static Pillar of(String gz) { return new Pillar(gz, gz.substring(0, 1), gz.substring(1, 2)); }
    }
    public record TermInfo(String name, String time, boolean jie) {}
    public record DayGanzhi(String date, String dayGanzhi, String lunarText) {}
    public record Almanac(String date, String weekday, String lunarText, String lunarYearGanzhi, int lunarMonth, int lunarDay,
                          boolean leapMonth, String zodiac, Pillar year, Pillar month, Pillar day,
                          TermInfo currentTerm, TermInfo nextTerm, TermInfo previousTerm, List<TermInfo> yearTerms,
                          List<DayGanzhi> monthDays, String note) {}

    private static String fmt(LocalDateTime t) { return t.atOffset(Times.BEIJING).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME); }

    /** 某公历年的 24 节气（北京时间），按时间排序。 */
    static List<Map.Entry<String, LocalDateTime>> termsOfYear(int year) {
        List<Map.Entry<String, LocalDateTime>> out = new ArrayList<>();
        for (int y : new int[]{year - 1, year, year + 1}) {
            Map<String, Solar> table = Solar.fromYmd(y, 6, 1).getLunar().getJieQiTable();
            for (String name : TERMS_24) {
                Solar s = table.get(name);
                if (s == null) continue;
                LocalDateTime t = LocalDateTime.of(s.getYear(), s.getMonth(), s.getDay(), s.getHour(), s.getMinute(), s.getSecond());
                if (t.getYear() == year && out.stream().noneMatch(e -> e.getKey().equals(name))) out.add(Map.entry(name, t));
            }
        }
        out.sort(Map.Entry.comparingByValue());
        return out;
    }

    private static List<Map.Entry<String, LocalDateTime>> around(int year) {
        List<Map.Entry<String, LocalDateTime>> out = new ArrayList<>();
        out.addAll(termsOfYear(year - 1));
        out.addAll(termsOfYear(year));
        out.addAll(termsOfYear(year + 1));
        out.sort(Map.Entry.comparingByValue());
        return out;
    }

    private static TermInfo info(Map.Entry<String, LocalDateTime> e) {
        return e == null ? null : new TermInfo(e.getKey(), fmt(e.getValue()), CalendarEngine.JIE.contains(e.getKey()));
    }

    public Almanac almanac(String date, String time) {
        LocalDate d;
        if (date == null || date.isBlank()) d = LocalDate.now(Times.BEIJING);
        else {
            try { d = LocalDate.parse(date.trim()); } catch (DateTimeParseException e) { throw ApiException.invalid("date", "日期格式应为 YYYY-MM-DD"); }
        }
        if (d.getYear() < CalendarEngine.MIN_YEAR || d.getYear() > CalendarEngine.MAX_YEAR)
            throw ApiException.invalid("date", "日期超出支持范围（1900–2100）");
        LocalDateTime at;
        if (time != null && !time.isBlank()) {
            try { at = d.atTime(java.time.LocalTime.parse(time.trim())); } catch (DateTimeParseException e) { throw ApiException.invalid("time", "时间格式应为 HH:mm"); }
        } else if (d.equals(LocalDate.now(Times.BEIJING))) {
            at = LocalDateTime.now(Times.BEIJING);
        } else {
            at = d.atTime(12, 0);
        }

        // 年柱以立春为界，月柱以十二节为界，与排盘口径一致；日柱以当日 0 点为界。
        String year = BaziTables.ganZhi(CalendarEngine.yearIndex(at));
        String month = BaziTables.ganZhi(CalendarEngine.monthIndex(at));
        String day = BaziTables.ganZhi(CalendarEngine.dayIndex(d));

        Lunar lunar = Solar.fromYmd(d.getYear(), d.getMonthValue(), d.getDayOfMonth()).getLunar();
        String lunarText = lunar.getYearInChinese() + "年" + lunar.getMonthInChinese() + "月" + lunar.getDayInChinese();

        List<Map.Entry<String, LocalDateTime>> all = around(d.getYear());
        Map.Entry<String, LocalDateTime> prev = null, next = null;
        for (Map.Entry<String, LocalDateTime> e : all) {
            if (!e.getValue().isAfter(at)) prev = e;
            else { next = e; break; }
        }

        List<TermInfo> yearTerms = termsOfYear(d.getYear()).stream().map(AlmanacService::info).toList();

        List<DayGanzhi> days = new ArrayList<>();
        LocalDate first = d.withDayOfMonth(1);
        for (int i = 0; i < d.lengthOfMonth(); i++) {
            LocalDate x = first.plusDays(i);
            Lunar lx = Solar.fromYmd(x.getYear(), x.getMonthValue(), x.getDayOfMonth()).getLunar();
            days.add(new DayGanzhi(x.toString(), BaziTables.ganZhi(CalendarEngine.dayIndex(x)), lx.getDayInChinese()));
        }

        return new Almanac(d.toString(), "星期" + WEEK[d.getDayOfWeek().getValue() - 1], lunarText, lunar.getYearInGanZhi(),
                Math.abs(lunar.getMonth()), lunar.getDay(), lunar.getMonth() < 0, lunar.getYearShengXiao(),
                Pillar.of(year), Pillar.of(month), Pillar.of(day), info(prev), info(next), info(prev), yearTerms, days,
                "年柱以立春为界，月柱以十二节交节为界：查询今天时按当前北京时间判断，查询其他日期时按当天中午 12 点判断。若当天恰逢交节（十二节之一），交节时刻之前仍属上一个月柱。日柱以当日 0 点为界。");
    }
}
