package com.foresight.engine.bazi;

import com.foresight.config.BaziProperties;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.nlf.calendar.util.LunarUtil;
import org.springframework.stereotype.Component;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class ChartEngine {
    private static final List<String> ZODIAC = List.of("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private final BaziTables tables;
    private final BaziProperties props;
    private final FeatureExtractor features;

    public ChartEngine(BaziTables tables, BaziProperties props, FeatureExtractor features) {
        this.tables = tables;
        this.props = props;
        this.features = features;
    }

    public static LocalDate parseDate(String s, String field) {
        if (s == null || s.isBlank()) throw ApiException.invalid(field, "请提供出生日期");
        if (!s.matches("\\d{4}-\\d{2}-\\d{2}")) throw ApiException.invalid(field, "日期格式错误");
        try { return LocalDate.parse(s, DATE); }
        catch (DateTimeParseException e) { throw new ApiException(ErrorCode.INVALID_DATE, "公历日期不存在"); }
    }

    public static LocalTime parseTime(String s, String field) {
        if (s == null || s.isBlank()) throw ApiException.invalid(field, "请提供出生时间，或选择时辰不详");
        if (!s.matches("\\d{2}:\\d{2}")) throw ApiException.invalid(field, "时间格式错误");
        try { return LocalTime.parse(s, TIME); }
        catch (DateTimeParseException e) { throw ApiException.invalid(field, "时间格式错误"); }
    }

    public static void checkYear(Integer y, String field) {
        if (y == null || y < CalendarEngine.MIN_YEAR || y > CalendarEngine.MAX_YEAR)
            throw ApiException.invalid(field, "年份须在1900–2100之间");
    }

    /** Normalize input so stored/returned BirthInput has canonical fields. */
    public BirthInput normalize(BirthInput b) {
        if (b == null) throw ApiException.invalid("birth", "请提供出生信息");
        if (b.calendarType() == null) throw ApiException.invalid("birth.calendarType", "请选择输入方式");
        if (b.gender() == null) {
            if (b.calendarType() == CalendarType.PILLARS) throw new ApiException(ErrorCode.GENDER_REQUIRED);
            throw ApiException.invalid("birth.gender", "请选择性别");
        }
        boolean unknown = b.unknownHour();
        switch (b.calendarType()) {
            case SOLAR -> {
                LocalDate d = parseDate(b.solarDate(), "birth.solarDate");
                if (d.getYear() < CalendarEngine.MIN_YEAR || d.getYear() > CalendarEngine.MAX_YEAR)
                    throw new ApiException(ErrorCode.INVALID_DATE, "日期超出支持范围（1900–2100）");
                String time = unknown ? null : Times.hhmm(parseTime(b.birthTime(), "birth.birthTime"));
                return new BirthInput(CalendarType.SOLAR, b.gender(), d.toString(), null, null, null, false, time, unknown, null, null);
            }
            case LUNAR -> {
                if (b.lunarYear() == null) throw ApiException.invalid("birth.lunarYear", "请提供农历年份");
                if (b.lunarMonth() == null) throw ApiException.invalid("birth.lunarMonth", "请提供农历月份");
                if (b.lunarDay() == null) throw ApiException.invalid("birth.lunarDay", "请提供农历日期");
                CalendarEngine.lunarToSolar(b.lunarYear(), b.lunarMonth(), b.lunarDay(), b.leap());
                String time = unknown ? null : Times.hhmm(parseTime(b.birthTime(), "birth.birthTime"));
                return new BirthInput(CalendarType.LUNAR, b.gender(), null, b.lunarYear(), b.lunarMonth(), b.lunarDay(), b.leap(), time, unknown, null, null);
            }
            default -> {
                BirthInput.PillarInput p = b.pillars();
                if (p == null) throw ApiException.invalid("birth.pillars", "请提供四柱八字");
                String y = pillar(p.year(), "birth.pillars.year");
                String m = pillar(p.month(), "birth.pillars.month");
                String d = pillar(p.day(), "birth.pillars.day");
                boolean noHour = unknown || p.hour() == null || p.hour().isBlank();
                String h = noHour ? null : pillar(p.hour(), "birth.pillars.hour");
                if (b.birthYear() != null) {
                    checkYear(b.birthYear(), "birth.birthYear");
                    int idx = BaziTables.indexOf(y);
                    if (BaziTables.yearIndex(b.birthYear()) != idx && BaziTables.yearIndex(b.birthYear() - 1) != idx)
                        throw ApiException.invalid("birth.birthYear", "出生年份与年柱不符");
                }
                return new BirthInput(CalendarType.PILLARS, b.gender(), null, null, null, null, false, null, noHour,
                        new BirthInput.PillarInput(y, m, d, h), b.birthYear());
            }
        }
    }

    private static String pillar(String s, String field) {
        if (s == null || s.isBlank()) throw ApiException.invalid(field, "请提供干支");
        String v = s.trim();
        if (BaziTables.indexOf(v) < 0) throw new ApiException(ErrorCode.INVALID_PILLAR, "八字非法，干支组合不存在：" + v);
        return v;
    }

    public Chart calculate(BirthInput input, ChartOptions options) {
        BirthInput b = normalize(input);
        ChartOptions o = options == null ? ChartOptions.defaults() : options;
        if (o.solar() && (o.birthplace() == null || o.birthplace().longitude() == null))
            throw new ApiException(ErrorCode.BIRTHPLACE_REQUIRED);
        String policy = props.lateZiChangesDay() ? "NEXT_DAY" : "NO_CHANGE";

        int y, m, d;
        Integer h = null;
        Chart.CalendarInfo cal;
        Chart.MonthCommand cmd;
        LocalDateTime luckBase;
        boolean knownYear = true;

        if (b.calendarType() == CalendarType.PILLARS) {
            y = BaziTables.indexOf(b.pillars().year());
            m = BaziTables.indexOf(b.pillars().month());
            d = BaziTables.indexOf(b.pillars().day());
            if (b.pillars().hour() != null) h = BaziTables.indexOf(b.pillars().hour());
            cal = new Chart.CalendarInfo(null, null, null, false, null, o.birthplace(), policy);
            String mz = BaziTables.ZHI.get(m % 12);
            BaziTables.Command c = tables.command(mz);
            cmd = new Chart.MonthCommand(mz, c.solarTerm(), null, tables.mainStem(mz));
            knownYear = b.birthYear() != null;
            int baseYear = knownYear ? (BaziTables.yearIndex(b.birthYear()) == y ? b.birthYear() : b.birthYear() - 1) : recentYear(y);
            luckBase = estimateBirth(baseYear, m, d, h);
        } else {
            LocalDate date = b.calendarType() == CalendarType.SOLAR ? LocalDate.parse(b.solarDate())
                    : CalendarEngine.lunarToSolar(b.lunarYear(), b.lunarMonth(), b.lunarDay(), b.leap());
            LocalTime time = b.unknownHour() ? LocalTime.NOON : LocalTime.parse(b.birthTime());
            LocalDateTime beijing = date.atTime(time);
            boolean apply = o.solar() && !b.unknownHour();
            LocalDateTime local = apply ? CalendarEngine.trueSolar(beijing, o.birthplace().longitude()) : beijing;

            y = CalendarEngine.yearIndex(beijing);
            m = CalendarEngine.monthIndex(beijing);
            d = CalendarEngine.dayIndex(local.toLocalDate());
            if (!b.unknownHour()) {
                boolean lateZi = local.getHour() == 23;
                if (lateZi && props.lateZiChangesDay()) d = (d + 1) % 60;
                int stemForHour = lateZi && !props.lateZiChangesDay() ? (d + 1) % 10 : d % 10;
                h = CalendarEngine.hourIndex(stemForHour, CalendarEngine.hourBranch(local.getHour()));
            }
            String lunar = CalendarEngine.lunarText(date);
            if (h != null) lunar += " " + BaziTables.ZHI.get(h % 12) + "时";
            cal = new Chart.CalendarInfo(Times.format(beijing), lunar, Times.format(beijing), apply,
                    apply ? Times.format(local) : null, o.birthplace(), policy);

            CalendarEngine.Term term = CalendarEngine.prevTerm(beijing);
            String mz = BaziTables.ZHI.get(m % 12);
            int days = (int) ChronoUnit.DAYS.between(term.time(), beijing);
            cmd = new Chart.MonthCommand(mz, term.name(), days, rulingStem(mz, days));
            luckBase = beijing;
        }

        String dm = BaziTables.GAN.get(d % 10);
        Chart.Pillars pillars = new Chart.Pillars(
                pillarOf(y, dm, "祖基", false), pillarOf(m, dm, "父母", false),
                pillarOf(d, dm, "夫妻", true), h == null ? null : pillarOf(h, dm, "子女", false));
        Chart.Luck luck = luck(y, m, dm, b.gender(), luckBase, knownYear);
        Chart draft = new Chart(pillars, dm, b.gender(), ZODIAC.get(y % 12), h == null, cal, cmd, luck, null);
        return new Chart(pillars, dm, b.gender(), draft.zodiac(), draft.threePillarsOnly(), cal, cmd, luck, features.summary(draft));
    }

    public String rulingStem(String zhi, int daysAfter) {
        List<BaziTables.Segment> segs = tables.command(zhi).segments();
        int acc = 0;
        for (BaziTables.Segment s : segs) {
            acc += s.days();
            if (daysAfter < acc) return s.stem();
        }
        return segs.get(segs.size() - 1).stem();
    }

    private Chart.Pillar pillarOf(int idx, String dm, String palace, boolean isDay) {
        String gz = BaziTables.ganZhi(idx);
        String g = gz.substring(0, 1), z = gz.substring(1);
        List<Chart.HiddenStem> hs = tables.hidden(z).stream()
                .map(x -> new Chart.HiddenStem(x.gan(), tables.tenGod(dm, x.gan()), x.weight())).toList();
        return new Chart.Pillar(g, z, gz, isDay ? "日主" : tables.tenGod(dm, g), hs, LunarUtil.NAYIN.get(gz), palace);
    }

    private static int recentYear(int yearIdx) {
        int now = Times.now().getYear();
        int yr = now - Math.floorMod(BaziTables.yearIndex(now) - yearIdx, 60);
        return yr < CalendarEngine.MIN_YEAR ? yr + 60 : yr;
    }

    /** For direct pillar input, locate the matching day inside that solar month to estimate luck start. */
    private static LocalDateTime estimateBirth(int baziYear, int monthIdx, int dayIdx, Integer hourIdx) {
        int termIdx = Math.floorMod(monthIdx % 12 - 2, 12);
        int gregYear = termIdx == 11 ? baziYear + 1 : baziYear;
        LocalDateTime start = CalendarEngine.term(gregYear, CalendarEngine.JIE.get(termIdx)).time();
        LocalDateTime end = CalendarEngine.nextTerm(start).time();
        int hour = hourIdx == null ? 12 : (hourIdx % 12) * 2;
        for (LocalDate day = start.toLocalDate(); !day.isAfter(end.toLocalDate()); day = day.plusDays(1)) {
            if (CalendarEngine.dayIndex(day) == dayIdx) {
                LocalDateTime c = day.atTime(hour, 0);
                if (!c.isBefore(start) && c.isBefore(end)) return c;
            }
        }
        return start.plusMinutes(CalendarEngine.minutesBetween(start, end) / 2);
    }

    private Chart.Luck luck(int y, int m, String dm, Gender gender, LocalDateTime birth, boolean knownYear) {
        boolean yang = (y % 10) % 2 == 0;
        boolean forward = yang == (gender == Gender.MALE);
        LocalDateTime target = forward ? CalendarEngine.nextTerm(birth).time() : CalendarEngine.prevTerm(birth).time();
        long diff = Math.abs(CalendarEngine.minutesBetween(birth, target));
        // 3 days = 1 year (360 days): 1 minute of offset = 120 minutes of age
        long ageMinutes = diff * 120;
        long years = ageMinutes / (360L * 1440); ageMinutes %= 360L * 1440;
        long months = ageMinutes / (30L * 1440); ageMinutes %= 30L * 1440;
        long days = ageMinutes / 1440; ageMinutes %= 1440;
        long hours = ageMinutes / 60;
        String text = years + "年" + months + "月" + days + "天" + hours + "时";
        LocalDateTime startAt = birth.plusYears(years).plusMonths(months).plusDays(days).plusHours(hours);
        int startAge = startAt.getYear() - birth.getYear() + 1;
        List<Chart.Decade> decades = new ArrayList<>();
        for (int i = 1; i <= props.luckDecades(); i++) {
            String gz = BaziTables.ganZhi(m + (forward ? i : -i));
            Integer sy = knownYear ? startAt.getYear() + (i - 1) * 10 : null;
            decades.add(new Chart.Decade(i, gz, sy, sy == null ? null : sy + 9, startAge + (i - 1) * 10,
                    tables.tenGod(dm, gz.substring(0, 1))));
        }
        return new Chart.Luck(forward ? "FORWARD" : "BACKWARD", text, knownYear ? Times.format(startAt) : null, decades);
    }

    public static String birthText(BirthInput b, Chart c) {
        return switch (b.calendarType()) {
            case LUNAR -> "农历" + c.calendar().lunarText();
            case SOLAR -> "公历" + b.solarDate() + (b.unknownHour() ? " 时辰不详" : " " + b.birthTime());
            case PILLARS -> "直接输入八字" + (b.birthYear() == null ? "" : "（" + b.birthYear() + "年）");
        };
    }

    public static LocalDateTime solarDateTime(Chart c) {
        String s = c.calendar().solarDateTime();
        return s == null ? null : OffsetDateTime.parse(s).toLocalDateTime();
    }
}
