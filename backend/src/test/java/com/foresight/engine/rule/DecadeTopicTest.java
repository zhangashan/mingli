package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.feature.ChartFeatures;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

import static com.foresight.engine.rule.RuleEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

class DecadeTopicTest {
    static final Pattern UNRESOLVED = Pattern.compile("\\{[^}]*}");
    static final Set<String> LEVELS = Set.of("GOOD", "FAIR", "MIXED", "CAUTION");

    static Chart solar(String date, Gender g) {
        return CHARTS.calculate(new BirthInput(CalendarType.SOLAR, g, date, null, null, null, false, "10:00", false, null, null), null);
    }

    static List<Report.Conclusion> conclusions(Report r) {
        return r.sections().stream().flatMap(s -> s.conclusions().stream()).toList();
    }

    static Chart withLuck(Chart c, Chart.Luck luck) {
        return new Chart(c.pillars(), c.dayMaster(), c.gender(), c.zodiac(), c.threePillarsOnly(), c.calendar(), c.monthCommand(), luck, c.features());
    }

    @Test
    void thirtyFiveLuckOnlyRulesCarryDecade() {
        List<Rule> decade = SET.rules().stream().filter(r -> r.topics().contains("DECADE")).toList();
        assertEquals(43, decade.size());
        for (Rule r : decade) assertEquals(List.of("YEAR", "DECADE"), r.topics(), r.id());
        assertEquals("十年大运", Topic.DECADE.label);
        assertFalse(Topic.DECADE.requiresYear);
    }

    @Test
    void defaultSelectsCurrentDecadeAndFallsBackToFirst() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        int now = LocalDate.now(Times.BEIJING).getYear();
        Chart.Decade expected = FeatureExtractor.decadeFor(c, now);
        assertNotNull(expected, "sample should be inside a decade in " + now);
        Report r = ENGINE.report(c, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        assertEquals(expected.index(), r.decadeInfo().index());
        assertEquals(expected.ganZhi(), r.decadeInfo().ganZhi());
        assertEquals("十年大运", r.topicName());
        assertNull(r.targetYear());
        assertNull(r.yearInfo());

        // 起运前：把所有大运的公历年份整体推到未来
        List<Chart.Decade> future = c.luck().decades().stream()
                .map(d -> new Chart.Decade(d.index(), d.ganZhi(), d.startYear() + 200, d.endYear() + 200, d.startAge(), d.ganTenGod())).toList();
        Chart before = withLuck(c, new Chart.Luck(c.luck().direction(), c.luck().startAgeText(), c.luck().startDateTime(), future));
        assertNull(FeatureExtractor.decadeFor(before, now));
        assertEquals(1, ENGINE.report(before, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null).decadeInfo().index());

        // 超出最后一步大运
        List<Chart.Decade> past = c.luck().decades().stream()
                .map(d -> new Chart.Decade(d.index(), d.ganZhi(), d.startYear() - 300, d.endYear() - 300, d.startAge(), d.ganTenGod())).toList();
        Chart after = withLuck(c, new Chart.Luck(c.luck().direction(), c.luck().startAgeText(), c.luck().startDateTime(), past));
        assertEquals(1, ENGINE.report(after, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null).decadeInfo().index());

        // 无公历年份（直接输入八字且未给出生年）：大运无 startYear，回退第 1 步
        Chart noYear = CHARTS.calculate(new BirthInput(CalendarType.PILLARS, Gender.MALE, null, null, null, null, false, null, false,
                new BirthInput.PillarInput("戊寅", "甲子", "甲辰", "甲戌"), null), null);
        Report ny = ENGINE.report(noYear, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        if (noYear.luck().decades().get(0).startYear() == null) {
            assertEquals(1, ny.decadeInfo().index());
            assertNull(ny.decadeInfo().startYear());
            assertFalse(ny.summary().text().contains("（"), ny.summary().text());
            assertFalse(ny.summary().text().contains("{"), ny.summary().text());
        }
    }

    @Test
    void explicitIndexSwitchesAndOutOfRangeFails() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        List<Chart.Decade> ds = c.luck().decades();
        for (Chart.Decade d : ds) {
            Report r = ENGINE.report(c, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null, d.index());
            assertEquals(d.index(), r.decadeInfo().index());
            assertEquals(d.ganZhi(), r.decadeInfo().ganZhi());
            assertEquals(d.startYear(), r.decadeInfo().startYear());
            assertEquals(d.endYear(), r.decadeInfo().endYear());
        }
        for (int bad : new int[]{0, -1, ds.size() + 1, 99}) {
            ApiException e = assertThrows(ApiException.class, () -> ENGINE.report(c, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null, bad));
            assertEquals(40001, e.error().code);
        }
        // 非 DECADE 专项忽略 decadeIndex
        Report o = ENGINE.report(c, Topic.OVERALL, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        assertNull(o.decadeInfo());
    }

    @Test
    void trendCoversEveryDecadeWithAgesAndPlainText() {
        for (Chart c : List.of(CHARTS.calculate(sample(Gender.MALE, "甲戌"), null), solar("1990-05-10", Gender.FEMALE), solar("1977-03-03", Gender.MALE))) {
            List<Chart.Decade> ds = c.luck().decades();
            int hits = 0;
            for (Chart.Decade sel : ds) {
                Report r = ENGINE.report(c, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null, sel.index());
                Report.DecadeInfo di = r.decadeInfo();
                assertEquals(ds.size(), di.trend().size());
                for (int i = 0; i < ds.size(); i++) {
                    Chart.Decade d = ds.get(i);
                    Report.DecadeTrend t = di.trend().get(i);
                    assertEquals(d.index(), t.index());
                    assertEquals(d.ganZhi(), t.ganZhi());
                    assertEquals(d.startAge(), t.startAge());
                    if (d.startAge() != null) assertEquals(d.startAge() + 9, t.endAge());
                    assertEquals(d.startYear(), t.startYear());
                    assertEquals(d.endYear(), t.endYear());
                    if (t.level() != null) assertTrue(LEVELS.contains(t.level()), t.level());
                }
                assertEquals(sel.startAge() + 9, di.endAge());
                List<Report.Conclusion> cs = conclusions(r);
                hits += cs.size();
                if (cs.isEmpty()) assertNull(r.summary().level());
                else {
                    assertTrue(LEVELS.contains(r.summary().level()));
                    assertTrue(r.summary().text().startsWith(sel.ganZhi() + "大运（" + sel.startYear() + "–" + sel.endYear() + "）"), r.summary().text());
                    assertFalse(r.summary().text().contains("{"));
                }
                Report.DecadeTrend own = di.trend().stream().filter(t -> t.index() == sel.index()).findFirst().orElseThrow();
                assertEquals(r.summary().level(), own.level());
                for (Report.Conclusion k : cs) {
                    assertNotNull(k.plainText(), k.ruleId());
                    assertFalse(k.plainText().isBlank(), k.ruleId());
                    assertFalse(UNRESOLVED.matcher(k.plainText()).find(), k.ruleId() + " " + k.plainText());
                    assertFalse(k.citations().isEmpty());
                    assertTrue(decade.stream().anyMatch(x -> x.id().equals(k.ruleId())), k.ruleId() + " not a DECADE rule");
                }
            }
            assertTrue(hits > 0, c.pillarsText());
        }
    }

    static final List<Rule> decade = SET.rules().stream().filter(r -> r.topics().contains("DECADE")).toList();

    @Test
    void withDecadeUsesPreviousDecadeOrMonthPillarForTransition() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        ChartFeatures base = FX.extract(c);
        List<Chart.Decade> ds = c.luck().decades();
        for (Chart.Decade d : ds) {
            ChartFeatures f = FX.withDecade(c, base, d);
            assertEquals(d.ganZhi(), f.get("luck.ganZhi"));
            assertNotNull(f.get("luck.transition"));
            assertNull(f.get("year.ganZhi"));
            String prev = d.index() == 1 ? c.pillars().month().ganZhi()
                    : ds.stream().filter(x -> x.index() == d.index() - 1).findFirst().orElseThrow().ganZhi();
            String step = prev.substring(1) + d.ganZhi().substring(1);
            boolean expected = Set.of("丑寅", "辰巳", "未申", "戌亥").contains(step) || (prev.charAt(0) == '癸' && d.ganZhi().startsWith("甲"));
            assertEquals(expected, f.get("luck.transition"), d.ganZhi() + " prev " + prev);
        }
    }

    @Test
    void emptyDecadesGiveCleanReport() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        Chart none = withLuck(c, new Chart.Luck(c.luck().direction(), c.luck().startAgeText(), null, List.of()));
        Report r = ENGINE.report(none, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        assertNull(r.decadeInfo());
        assertNotNull(r.notices());
        assertThrows(ApiException.class, () -> ENGINE.report(none, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null, 1));
    }

    @Test
    void maskingAndLegacyDeserialization() throws Exception {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        Report r = ENGINE.report(c, Topic.DECADE, ChildrenSchool.ZHENQUAN_GUANSHA, null, 3);
        Report m = r.withoutBirthDate();
        assertNull(m.decadeInfo().startYear());
        assertNull(m.decadeInfo().endYear());
        assertEquals(r.decadeInfo().index(), m.decadeInfo().index());
        assertEquals(r.decadeInfo().ganZhi(), m.decadeInfo().ganZhi());
        assertEquals(r.decadeInfo().startAge(), m.decadeInfo().startAge());
        assertEquals(r.decadeInfo().endAge(), m.decadeInfo().endAge());
        for (int i = 0; i < r.decadeInfo().trend().size(); i++) {
            Report.DecadeTrend a = r.decadeInfo().trend().get(i), b = m.decadeInfo().trend().get(i);
            assertNull(b.startYear());
            assertNull(b.endYear());
            assertEquals(a.index(), b.index());
            assertEquals(a.ganZhi(), b.ganZhi());
            assertEquals(a.startAge(), b.startAge());
            assertEquals(a.endAge(), b.endAge());
            assertEquals(a.level(), b.level());
        }
        // 流年报告脱敏行为不变
        Report y = ENGINE.report(c, Topic.YEAR, ChildrenSchool.ZHENQUAN_GUANSHA, 2026);
        assertNull(y.withoutBirthDate().yearInfo().decade().startYear());
        assertNull(y.decadeInfo());

        ObjectMapper om = new ObjectMapper();
        assertEquals(r, om.readValue(om.writeValueAsString(r), Report.class));
        String legacy = """
            {"topic":"YEAR","topicName":"流年运势","targetYear":2026,"childrenSchool":"ZHENQUAN_GUANSHA","ruleSetVersion":"2.0.0",
             "summary":{"level":"FAIR","text":"概述"},"sections":[],"notices":[],
             "yearInfo":{"year":2026,"ganZhi":"丙午","decade":{"ganZhi":"丁卯","startYear":2023,"endYear":2032},"trend":[]}}
            """;
        Report old = om.readValue(legacy, Report.class);
        assertNull(old.decadeInfo());
        assertEquals("丁卯", old.yearInfo().decade().ganZhi());
    }
}
