package com.foresight.engine.bazi;

import com.foresight.config.BaziProperties;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.nlf.calendar.EightChar;
import com.nlf.calendar.Solar;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.*;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

class ChartEngineTest {
    static final BaziTables TABLES = new BaziTables();
    static final ChartEngine ENGINE = engine(false);

    static ChartEngine engine(boolean lateZi) {
        BaziProperties d = BaziProperties.defaults();
        BaziProperties p = new BaziProperties(lateZi, d.luckDecades(), d.strength());
        return new ChartEngine(TABLES, p, new FeatureExtractor(TABLES, p));
    }

    static BirthInput solar(String date, String time, Gender g) {
        return new BirthInput(CalendarType.SOLAR, g, date, null, null, null, false, time, time == null, null, null);
    }
    static BirthInput lunar(int y, int m, int d, boolean leap, String time, Gender g) {
        return new BirthInput(CalendarType.LUNAR, g, null, y, m, d, leap, time, time == null, null, null);
    }
    static BirthInput pillars(String y, String m, String d, String h, Gender g, Integer by) {
        return new BirthInput(CalendarType.PILLARS, g, null, null, null, null, false, null, h == null, new BirthInput.PillarInput(y, m, d, h), by);
    }
    static Chart at(LocalDateTime t) { return ENGINE.calculate(solar(t.toLocalDate().toString(), Times.hhmm(t.toLocalTime()), Gender.MALE), null); }
    static ErrorCode err(Runnable r) { return assertThrows(ApiException.class, r::run).error(); }

    @Test
    void userSample() {
        Chart c = ENGINE.calculate(lunar(1998, 11, 5, false, "20:30", Gender.MALE), null);
        assertEquals("戊寅 甲子 甲辰 甲戌", c.pillarsText());
        assertEquals("1998-12-23T20:30:00+08:00", c.calendar().solarDateTime());
        assertEquals("一九九八年冬月初五 戌时", c.calendar().lunarText());
        assertEquals("甲", c.dayMaster());
        assertEquals("虎", c.zodiac());
        assertEquals("偏财", c.pillars().year().ganTenGod());
        assertEquals("比肩", c.pillars().month().ganTenGod());
        assertEquals("日主", c.pillars().day().ganTenGod());
        assertEquals("比肩", c.pillars().hour().ganTenGod());
        assertEquals("城头土", c.pillars().year().naYin());
        assertEquals("海中金", c.pillars().month().naYin());
        assertEquals("覆灯火", c.pillars().day().naYin());
        assertEquals("山头火", c.pillars().hour().naYin());
        assertEquals(new Chart.HiddenStem("甲", "比肩", "MAIN"), c.pillars().year().hiddenStems().get(0));
        assertEquals("大雪", c.monthCommand().solarTerm());
        assertEquals("癸", c.monthCommand().rulingStem());
        assertEquals("FORWARD", c.luck().direction());
        assertTrue(c.luck().startAgeText().startsWith("4年5月"), c.luck().startAgeText());
        assertTrue(c.luck().startDateTime().startsWith("2003-05"), c.luck().startDateTime());
        var d = c.luck().decades();
        assertEquals(8, d.size());
        assertEquals("乙丑", d.get(0).ganZhi()); assertEquals(2003, d.get(0).startYear()); assertEquals(2012, d.get(0).endYear());
        assertEquals("丙寅", d.get(1).ganZhi()); assertEquals(2013, d.get(1).startYear());
        assertEquals("丁卯", d.get(2).ganZhi()); assertEquals(2023, d.get(2).startYear()); assertEquals(2032, d.get(2).endYear());
        assertEquals("戊辰", d.get(3).ganZhi()); assertEquals(2033, d.get(3).startYear());
        assertEquals("劫财", d.get(0).ganTenGod());
        assertFalse(c.calendar().trueSolarTimeApplied());
        assertNull(c.calendar().trueSolarDateTime());
        assertEquals("NO_CHANGE", c.calendar().lateZiDayPolicy());
        assertNotNull(c.features().dayMasterStrength());
    }

    @Test
    void secondSampleFemale() {
        Chart c = ENGINE.calculate(lunar(2000, 5, 6, false, "16:00", Gender.FEMALE), null);
        assertEquals("庚辰 壬午 丙申 丙申", c.pillarsText());
        assertEquals("偏财", c.pillars().year().ganTenGod());
        assertEquals("七煞", c.pillars().month().ganTenGod());
        assertEquals("比肩", c.pillars().hour().ganTenGod());
        assertEquals("BACKWARD", c.luck().direction());
        assertTrue(c.luck().startAgeText().startsWith("0年7月25天"), c.luck().startAgeText());
        assertEquals("辛巳", c.luck().decades().get(0).ganZhi());
        assertEquals("庚辰", c.luck().decades().get(1).ganZhi());
    }

    @Test
    void threeInputsAgree() {
        Chart s = ENGINE.calculate(solar("1998-12-23", "20:30", Gender.MALE), null);
        Chart l = ENGINE.calculate(lunar(1998, 11, 5, false, "20:30", Gender.MALE), null);
        Chart p = ENGINE.calculate(pillars("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE, 1998), null);
        assertEquals(s.pillars(), l.pillars());
        assertEquals(s.pillars(), p.pillars());
        assertEquals(s.luck(), l.luck());
        assertEquals("乙丑", p.luck().decades().get(0).ganZhi());
        assertEquals(2003, p.luck().decades().get(0).startYear());
        Chart n = ENGINE.calculate(pillars("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE, null), null);
        assertNull(n.luck().startDateTime());
        assertNull(n.luck().decades().get(0).startYear());
        assertNull(n.luck().decades().get(0).endYear());
        assertNotNull(n.luck().decades().get(0).startAge());
    }

    @ParameterizedTest
    @CsvFileSource(resources = "/hko-lunar-months.csv")
    void lunarMonthStartMatchesHko(int y, int m, boolean leap, String date) {
        assertEquals(LocalDate.parse(date), CalendarEngine.lunarToSolar(y, m, 1, leap));
    }

    @ParameterizedTest
    @CsvFileSource(resources = "/hko-jie.csv")
    void jieDateMatchesHko(int y, String name, String date) {
        assertEquals(LocalDate.parse(date), CalendarEngine.term(y, name).time().toLocalDate());
    }

    @ParameterizedTest
    @CsvFileSource(resources = "/hko-jie-times.csv")
    void jieMinuteMatchesHko(int y, String name, String time) {
        LocalDateTime hko = LocalDateTime.parse(time);
        LocalDateTime ours = CalendarEngine.term(y, name).time();
        assertTrue(Math.abs(ChronoUnit.MINUTES.between(hko, ours)) <= 1, name + " ours=" + ours + " hko=" + hko);
    }

    @ParameterizedTest
    @CsvSource({"1924", "1949", "1984", "1998", "2000", "2024", "2026", "2050"})
    void boundariesSwitchAtTheMinute(int year) {
        for (CalendarEngine.Term t : CalendarEngine.termsOf(year)) {
            Chart before = at(t.time().minusMinutes(1));
            Chart after = at(t.time());
            int bi = BaziTables.indexOf(before.pillars().month().ganZhi());
            int ai = BaziTables.indexOf(after.pillars().month().ganZhi());
            assertEquals((bi + 1) % 60, ai, t.name());
            assertEquals(BaziTables.ZHI.get(t.zhiIndex()), after.pillars().month().zhi());
            int yb = BaziTables.indexOf(before.pillars().year().ganZhi()), ya = BaziTables.indexOf(after.pillars().year().ganZhi());
            if (t.name().equals("立春")) {
                assertEquals(BaziTables.yearIndex(year - 1), yb);
                assertEquals(BaziTables.yearIndex(year), ya);
            } else assertEquals(yb, ya);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "1949-10-01,10:00,己丑 癸酉 甲子 己巳",
            "2000-01-01,12:00,己卯 丙子 戊午 戊午",
            "2000-01-07,00:30,己卯 丁丑 甲子 甲子",
            "1984-02-02,08:00,癸亥 乙丑 丙寅 壬辰",
            "2024-02-10,12:00,甲辰 丙寅 甲辰 庚午",
            "2026-01-01,09:00,乙巳 戊子 乙亥 辛巳",
            "1999-12-31,22:00,己卯 丙子 丁巳 辛亥"
    })
    void knownPillars(String date, String time, String expected) {
        assertEquals(expected, ENGINE.calculate(solar(date, time, Gender.MALE), null).pillarsText());
    }

    @Test
    void matchesReferenceLibraryAcrossDecades() {
        LocalDateTime t = LocalDateTime.of(1901, 1, 3, 1, 17);
        int n = 0;
        while (t.getYear() < 2100) {
            Solar s = Solar.fromYmdHms(t.getYear(), t.getMonthValue(), t.getDayOfMonth(), t.getHour(), t.getMinute(), 0);
            EightChar e = s.getLunar().getEightChar();
            e.setSect(2);
            CalendarEngine.Term prev = CalendarEngine.prevTerm(t), next = CalendarEngine.nextTerm(t);
            if (ChronoUnit.MINUTES.between(prev.time(), t) > 1 && ChronoUnit.MINUTES.between(t, next.time()) > 1) {
                assertEquals(e.toString(), at(t).pillarsText(), t.toString());
                n++;
            }
            t = t.plusDays(97).plusMinutes(173);
        }
        assertTrue(n > 500);
    }

    @Test
    void lateZi() {
        Chart late = ENGINE.calculate(solar("1998-12-23", "23:30", Gender.MALE), null);
        assertEquals("戊寅 甲子 甲辰 丙子", late.pillarsText());
        assertEquals("NO_CHANGE", late.calendar().lateZiDayPolicy());
        Chart early = ENGINE.calculate(solar("1998-12-24", "00:30", Gender.MALE), null);
        assertEquals("戊寅 甲子 乙巳 丙子", early.pillarsText());
        Chart changed = engine(true).calculate(solar("1998-12-23", "23:30", Gender.MALE), null);
        assertEquals("戊寅 甲子 乙巳 丙子", changed.pillarsText());
        assertEquals("NEXT_DAY", changed.calendar().lateZiDayPolicy());
    }

    @Test
    void trueSolarTime() {
        ChartOptions o = new ChartOptions(true, new Birthplace("520100", "贵州省贵阳市", 106.71), ChildrenSchool.ZHENQUAN_GUANSHA);
        Chart c = ENGINE.calculate(solar("1998-12-23", "19:10", Gender.MALE), o);
        assertTrue(c.calendar().trueSolarTimeApplied());
        assertEquals("1998-12-23T19:10:00+08:00", c.calendar().beijingTime());
        assertTrue(c.calendar().trueSolarDateTime().startsWith("1998-12-23T18:1"), c.calendar().trueSolarDateTime());
        assertEquals("酉", c.pillars().hour().zhi());
        assertEquals("戌", ENGINE.calculate(solar("1998-12-23", "19:10", Gender.MALE), null).pillars().hour().zhi());
        assertTrue(CalendarEngine.equationOfTime(LocalDateTime.of(2024, 2, 11, 12, 0)) < -13);
        assertTrue(CalendarEngine.equationOfTime(LocalDateTime.of(2024, 11, 3, 12, 0)) > 15);
        assertEquals(ErrorCode.BIRTHPLACE_REQUIRED, err(() -> ENGINE.calculate(solar("1998-12-23", "19:10", Gender.MALE), new ChartOptions(true, null, null))));
    }

    @Test
    void unknownHour() {
        Chart c = ENGINE.calculate(solar("1998-12-23", null, Gender.MALE), null);
        assertNull(c.pillars().hour());
        assertTrue(c.threePillarsOnly());
        assertEquals("戊寅 甲子 甲辰", c.pillarsText());
        assertEquals("一九九八年冬月初五", c.calendar().lunarText());
    }

    @Test
    void luckDirections() {
        assertEquals("BACKWARD", ENGINE.calculate(solar("1998-12-23", "20:30", Gender.FEMALE), null).luck().direction());
        assertEquals("BACKWARD", ENGINE.calculate(solar("1999-06-01", "10:00", Gender.MALE), null).luck().direction());
        assertEquals("FORWARD", ENGINE.calculate(solar("1999-06-01", "10:00", Gender.FEMALE), null).luck().direction());
        LocalDateTime next = CalendarEngine.term(1999, "小寒").time();
        Chart c = at(next.minusDays(3));
        assertEquals("1年0月0天0时", c.luck().startAgeText());
        assertEquals("0年4月0天0时", at(next.minusDays(1)).luck().startAgeText());
        assertEquals("0年0月10天0时", at(next.minusHours(2)).luck().startAgeText());
    }

    @Test
    void monthCommand() {
        assertEquals("壬", ENGINE.rulingStem("子", 0));
        assertEquals("壬", ENGINE.rulingStem("子", 9));
        assertEquals("癸", ENGINE.rulingStem("子", 10));
        assertEquals("戊", ENGINE.rulingStem("寅", 3));
        assertEquals("丙", ENGINE.rulingStem("寅", 8));
        assertEquals("甲", ENGINE.rulingStem("寅", 20));
    }

    @Test
    void invalidInputs() {
        assertEquals(ErrorCode.INVALID_DATE, err(() -> ENGINE.calculate(lunar(1999, 5, 1, true, "10:00", Gender.MALE), null)));
        assertEquals(ErrorCode.INVALID_DATE, err(() -> ENGINE.calculate(lunar(1998, 11, 31, false, "10:00", Gender.MALE), null)));
        assertEquals(ErrorCode.INVALID_DATE, err(() -> ENGINE.calculate(solar("2023-02-29", "10:00", Gender.MALE), null)));
        assertEquals(ErrorCode.VALIDATION, err(() -> ENGINE.calculate(solar("2023/02/01", "10:00", Gender.MALE), null)));
        assertEquals(ErrorCode.VALIDATION, err(() -> ENGINE.calculate(solar("2023-02-01", "25:00", Gender.MALE), null)));
        assertEquals(ErrorCode.INVALID_PILLAR, err(() -> ENGINE.calculate(pillars("甲丑", "甲子", "甲辰", "甲戌", Gender.MALE, null), null)));
        assertEquals(ErrorCode.GENDER_REQUIRED, err(() -> ENGINE.calculate(pillars("戊寅", "甲子", "甲辰", "甲戌", null, null), null)));
        assertEquals(ErrorCode.VALIDATION, err(() -> ENGINE.calculate(pillars("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE, 1997), null)));
    }
}
