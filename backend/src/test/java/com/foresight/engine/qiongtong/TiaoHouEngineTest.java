package com.foresight.engine.qiongtong;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.config.BaziProperties;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.CalendarEngine;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.feature.FeatureExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TiaoHouEngineTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final BaziTables TABLES = new BaziTables();
    static final ChartEngine CHARTS = new ChartEngine(TABLES, BaziProperties.defaults(),
            new FeatureExtractor(TABLES, BaziProperties.defaults(), List.of()));
    static final TiaoHouEngine ENGINE = TiaoHouEngine.standalone();
    static final QtRuleSet SET = ENGINE.ruleSet();
    static final ChildrenSchool SCHOOL = ChildrenSchool.ZHENQUAN_GUANSHA;

    static Chart pillars(String y, String m, String d, String h) { return pillars(y, m, d, h, null); }
    static Chart pillars(String y, String m, String d, String h, Integer year) {
        return CHARTS.calculate(new BirthInput(CalendarType.PILLARS, Gender.MALE, null, null, null, null, false, null, h == null,
                new BirthInput.PillarInput(y, m, d, h), year), null);
    }
    static Chart solar(LocalDateTime t) {
        return CHARTS.calculate(new BirthInput(CalendarType.SOLAR, Gender.MALE, t.toLocalDate().toString(), null, null, null, false,
                Times.hhmm(t.toLocalTime()), false, null, null), null);
    }
    static Chart sample() { return solar(LocalDateTime.of(1998, 12, 23, 20, 30)); }
    static Report report(Chart c) { return ENGINE.report(c, SCHOOL, null); }
    static List<Report.Conclusion> section(Report r, String key) {
        return r.sections().stream().filter(s -> s.key().equals(key)).findFirst().orElseThrow().conclusions();
    }
    static List<String> ids(Report r, String key) { return section(r, key).stream().map(Report.Conclusion::ruleId).toList(); }
    static TiaoHou.StemStatus stem(Report r, String g) {
        return r.tiaoHou().stems().stream().filter(s -> s.stem().equals(g)).findFirst().orElseThrow();
    }
    static QtChart q(String y, String m, String d, String h) { return new QtChart(y, m, d, h, "BALANCED", null); }
    static QtCondition cond(String json) throws Exception { return QtCondition.compile(OM.readTree(json), "寅", new HashSet<>()); }

    @Test
    void userSampleFallsBackToMatrix() {
        Chart c = sample();
        assertEquals("戊寅 甲子 甲辰 甲戌", c.pillarsText());
        Report r = report(c);
        assertEquals(Topic.TIAO_HOU, r.topic());
        assertEquals("穷通调候", r.topicName());
        assertEquals("1.0.0", r.ruleSetVersion());
        assertNull(r.targetYear());
        assertEquals(SCHOOL, r.childrenSchool());
        TiaoHou t = r.tiaoHou();
        assertEquals("TIAO_HOU", t.mode());
        assertEquals("甲", t.dayStem());
        assertEquals("子", t.monthBranch());
        assertEquals("十一月", t.monthName());
        assertEquals("LATE", t.monthHalf());
        assertEquals("仲冬严寒，癸水司权", t.climate());
        assertEquals(59, t.score());
        assertEquals("平", t.grade());
        assertEquals("FAIR", r.summary().level());
        assertTrue(r.summary().text().startsWith("甲木生于子月"), r.summary().text());
        assertNull(t.year());
        assertEquals(List.of("principle", "natal", "luck"), r.sections().stream().map(Report.Section::key).toList());
        assertEquals(List.of("调候总纲", "原局调候", "岁运配合"), r.sections().stream().map(Report.Section::title).toList());
        assertTrue(section(r, "natal").isEmpty());
        assertTrue(section(r, "luck").isEmpty());
        assertEquals(List.of(TiaoHouEngine.FALLBACK, TiaoHouEngine.DISCLAIMER), r.notices());

        Report.Conclusion p = section(r, "principle").get(0);
        assertEquals("QT-MATRIX-JIA-11", p.ruleId());
        assertEquals(t.corePrinciple().classical(), p.text());
        assertEquals(t.corePrinciple().plain(), p.plainText());
        assertEquals(SET.cell("甲", "子").citations(), p.citations());
        assertEquals("平", p.grade());
        assertEquals("principle", p.category());

        assertEquals(List.of("丁", "庚", "丙", "戊", "癸", "壬"), t.stems().stream().map(TiaoHou.StemStatus::stem).toList());
        assertEquals(new TiaoHou.StemStatus("丁", "PRIMARY", 1, "HIDDEN", true, List.of("hour")), stem(r, "丁"));
        assertEquals(new TiaoHou.StemStatus("庚", "PRIMARY", 2, "ABSENT", true, List.of()), stem(r, "庚"));
        assertEquals(new TiaoHou.StemStatus("戊", "SECONDARY", 2, "REVEALED", true, List.of("year")), stem(r, "戊"));
        assertEquals(new TiaoHou.StemStatus("癸", "TABOO", 1, "HIDDEN", true, List.of("month", "day")), stem(r, "癸"));
        assertEquals(c.luck().decades().size(), t.decades().size());
        assertEquals("乙丑", t.decades().get(0).ganZhi());
        assertEquals(2003, t.decades().get(0).startYear());
        assertEquals(2012, t.decades().get(0).endYear());
    }

    @ParameterizedTest
    @CsvSource({
            "癸亥,甲寅,甲子,丙寅,QT-JIA-01-01,QT-JIA-01-02,90,吉",
            "庚寅,戊子,甲子,丁卯,QT-JIA-11-01,QT-JIA-11-02,94,吉",
            "壬子,壬子,丙子,戊子,QT-BING-11-01,QT-BING-11-02,90,吉",
            "壬申,丙午,庚辰,甲申,QT-GENG-05-01,QT-GENG-05-02,80,吉",
            "癸酉,戊午,庚申,甲申,QT-GENG-05-04,QT-GENG-05-01,56,平",
            "己亥,乙亥,乙卯,戊寅,QT-YI-10-02,QT-YI-10-06,64,平",
            "丙子,丁酉,癸酉,辛酉,QT-GUI-08-01,QT-GUI-08-02,84,吉"})
    void referenceSmokeCases(String y, String m, String d, String h, String hit, String miss, int score, String grade) {
        QtChart c = q(y, m, d, h);
        QtRuleSet.Cell cell = SET.cell(c.dayStem, c.monthBranch);
        List<QtRuleSet.Rule> hits = TiaoHouEngine.natalHits(cell, c);
        List<String> got = hits.stream().map(QtRuleSet.Rule::id).toList();
        assertTrue(got.contains(hit), got.toString());
        assertFalse(got.contains(miss), got.toString());
        int s = TiaoHouEngine.natalScore(cell, c, hits);
        assertEquals(score, s);
        assertEquals(grade, QtGrade.ofScore(s).label);

        Report r = report(pillars(y, m, d, h));
        assertTrue(ids(r, "natal").contains(hit));
        assertFalse(r.notices().contains(TiaoHouEngine.FALLBACK));
        for (Report.Conclusion k : section(r, "natal")) {
            QtRuleSet.Rule rule = SET.rules().stream().filter(x -> x.id().equals(k.ruleId())).findFirst().orElseThrow();
            assertEquals(rule.textTemplate(), k.text());
            assertEquals(rule.plainTextTemplate(), k.plainText());
            assertEquals(rule.citations(), k.citations());
            assertEquals(rule.category().name(), k.category());
            assertEquals(rule.category().title, k.title());
            assertEquals(rule.grade().label, k.grade());
            assertEquals(rule.grade().level, k.level());
            assertEquals(rule.grade().polarity, k.polarity());
            assertEquals("ANY", k.school());
        }
    }

    @Test
    void primaryAuxiliaryAndTabooHits() {
        Report good = report(pillars("庚寅", "戊子", "甲子", "丁卯"));
        assertEquals("GOOD", good.summary().level());
        assertEquals("REVEALED", stem(good, "丁").status());
        assertEquals(List.of("hour"), stem(good, "丁").positions());
        assertEquals("REVEALED", stem(good, "庚").status());
        assertEquals("REVEALED", stem(good, "戊").status());
        assertEquals("primary_complete", section(good, "natal").get(0).category());

        Report assist = report(pillars("丙子", "庚子", "甲子", "丙寅"));
        assertTrue(ids(assist, "natal").contains("QT-JIA-11-03"));
        assertEquals(List.of("year", "hour"), stem(assist, "丙").positions());

        Report bad = report(pillars("癸未", "甲子", "甲戌", "丁卯"));
        Report.Conclusion k = section(bad, "natal").stream().filter(x -> x.ruleId().equals("QT-JIA-11-02")).findFirst().orElseThrow();
        assertEquals("taboo_break", k.category());
        assertEquals("凶", k.grade());
        assertEquals("CAUTION", k.level());
        assertEquals("NEGATIVE", k.polarity());
        assertEquals("REVEALED", stem(bad, "癸").status());
    }

    @Test
    void gradeMappingAndBands() {
        assertEquals("GOOD", QtGrade.of("吉").level);
        assertEquals("FAIR", QtGrade.of("平").level);
        assertEquals("MIXED", QtGrade.of("慎").level);
        assertEquals("CAUTION", QtGrade.of("凶").level);
        assertEquals("POSITIVE", QtGrade.JI.polarity);
        assertEquals("NEUTRAL", QtGrade.PING.polarity);
        assertEquals("CAUTION", QtGrade.SHEN.polarity);
        assertEquals("NEGATIVE", QtGrade.XIONG.polarity);
        assertEquals(QtGrade.JI, QtGrade.ofScore(75));
        assertEquals(QtGrade.PING, QtGrade.ofScore(74));
        assertEquals(QtGrade.PING, QtGrade.ofScore(50));
        assertEquals(QtGrade.SHEN, QtGrade.ofScore(49));
        assertEquals(QtGrade.SHEN, QtGrade.ofScore(30));
        assertEquals(QtGrade.XIONG, QtGrade.ofScore(29));
    }

    @Test
    void matchesReferenceImplementationAcrossAllCells() throws Exception {
        JsonNode cases;
        try (InputStream in = getClass().getResourceAsStream("/qiongtong-parity.json")) { cases = OM.readTree(in); }
        assertEquals(720, cases.size());
        Set<String> cells = new HashSet<>();
        for (JsonNode x : cases) {
            JsonNode p = x.get("p");
            QtChart c = new QtChart(p.get(0).asText(), p.get(1).asText(), p.get(2).asText(), p.get(3).isNull() ? null : p.get(3).asText(),
                    x.get("s").asText(), x.get("h").isNull() ? null : x.get("h").asText());
            QtRuleSet.Cell cell = SET.cell(c.dayStem, c.monthBranch);
            cells.add(c.dayStem + c.monthBranch);
            List<QtRuleSet.Rule> hits = TiaoHouEngine.natalHits(cell, c);
            assertEquals(strings(x.get("n")), hits.stream().map(QtRuleSet.Rule::id).toList(), x.toString());
            int s = TiaoHouEngine.natalScore(cell, c, hits);
            assertEquals(x.get("sc").asInt(), s, x.toString());
            assertEquals(x.get("g").asText(), QtGrade.ofScore(s).label);
            assertEquals(strings(x.get("k")), TiaoHouEngine.luck(cell, c, s, x.get("l").asText()).ruleIds(), x.toString());
        }
        assertEquals(120, cells.size());
    }

    static List<String> strings(JsonNode n) { List<String> l = new ArrayList<>(); n.forEach(x -> l.add(x.asText())); return l; }

    @Test
    void everyCellRendersAReport() {
        for (int d = 0; d < 10; d++) for (int m = 0; m < 12; m++) {
            int y = (d * 7 + m * 3) % 60;
            String month = QtTables.GAN.get(((y % 5) * 2 + 2 + m) % 10) + QtTables.MONTHS.get(m);
            String day = QtTables.GAN.get(d) + QtTables.ZHI.get((d % 2) + 2 * (m % 6));
            int hz = (d + m) % 12;
            String hour = QtTables.GAN.get(((d % 5) * 2 + hz) % 10) + QtTables.ZHI.get(hz);
            Report r = ENGINE.report(pillars(BaziTables.ganZhi(y), month, day, hour), SCHOOL, 2026);
            assertEquals(QtTables.GAN.get(d), r.tiaoHou().dayStem());
            assertEquals(QtTables.MONTHS.get(m), r.tiaoHou().monthBranch());
            assertTrue(r.tiaoHou().score() >= 0 && r.tiaoHou().score() <= 100);
            assertEquals("丙午", r.tiaoHou().year().ganZhi());
            for (Report.Section s : r.sections()) for (Report.Conclusion k : s.conclusions()) {
                assertFalse(k.citations().isEmpty());
                assertFalse(k.text().isBlank() || k.plainText().isBlank());
                assertNotNull(k.category());
                assertNotNull(k.grade());
            }
        }
    }

    @Test
    void conditionSemantics() throws Exception {
        QtChart c = q("丙子", "戊寅", "甲辰", "庚午");
        assertTrue(cond("{\"stemsRevealed\":[\"丙\",\"庚\"]}").eval(c));
        assertFalse(cond("{\"stemsRevealed\":[\"甲\"]}").eval(c), "日干不计入透干");
        assertTrue(cond("{\"stemsNotRevealed\":[\"甲\"]}").eval(c));
        assertTrue(cond("{\"anyRevealed\":[\"乙\",\"戊\"]}").eval(c));
        assertTrue(cond("{\"stemsPresent\":[\"癸\",\"丙\"]}").eval(c));
        assertTrue(cond("{\"anyPresent\":[\"辛\",\"丁\"]}").eval(c));
        assertTrue(cond("{\"stemsHidden\":[\"癸\"]}").eval(c));
        assertFalse(cond("{\"stemsHidden\":[\"丙\"]}").eval(c));
        assertTrue(cond("{\"stemsAbsent\":[\"辛\"]}").eval(c));
        assertTrue(cond("{\"hasRoot\":[\"丁\"]}").eval(c));
        assertTrue(cond("{\"noRoot\":[\"庚\"]}").eval(c));
        assertTrue(cond("{\"stemMin\":{\"丙\":1},\"stemMax\":{\"丙\":1}}").eval(c));
        assertTrue(cond("{\"branchesPresent\":[\"子\",\"午\"]}").eval(c));
        assertTrue(cond("{\"branchesAbsent\":[\"丑\"]}").eval(c));
        assertTrue(cond("{\"anyBranch\":[\"丑\",\"辰\"]}").eval(c));
        assertTrue(cond("{\"branchRelation\":[{\"type\":\"CHONG\",\"pair\":\"子午\"}]}").eval(c));
        assertFalse(cond("{\"branchRelation\":[{\"type\":\"LIUHE\",\"pair\":\"子丑\"}]}").eval(c));
        assertTrue(cond("{\"branchRelation\":[{\"type\":\"XING\",\"pair\":\"午午\"}]}").eval(q("丙午", "戊寅", "甲午", "庚午")));
        assertFalse(cond("{\"branchRelation\":[{\"type\":\"XING\",\"pair\":\"午午\"}]}").eval(c));
        assertTrue(cond("{\"elementPresent\":[\"METAL\"]}").eval(c));
        assertTrue(cond("{\"elementAbsent\":[\"METAL\"]}").eval(q("丙子", "戊寅", "甲辰", "丙寅")));
        assertTrue(cond("{\"elementExcess\":[\"EARTH\"]}").eval(q("戊辰", "戊寅", "甲辰", "戊辰")));
        assertTrue(cond("{\"branchCombo\":[\"水局\"]}").eval(q("壬申", "戊子", "甲辰", "甲子")));
        assertTrue(cond("{\"branchCombo\":[\"土局\"]}").eval(q("戊辰", "己未", "甲戌", "甲子")));
        assertFalse(cond("{\"branchCombo\":[\"水局\"]}").eval(c), "半合不算");
        assertTrue(cond("{\"stemCombine\":[\"甲己\"]}").eval(q("己巳", "丙寅", "甲子", "丙寅")), "五合含日干");
        assertTrue(cond("{\"stemsApart\":[\"丙辛\"]}").eval(q("丙子", "丁酉", "癸酉", "辛酉")));
        assertFalse(cond("{\"stemsApart\":[\"丙辛\"]}").eval(q("丙子", "辛酉", "癸酉", "甲子")));
        assertTrue(cond("{\"yearStem\":[\"丙\"],\"monthStem\":[\"戊\"],\"hourStem\":[\"庚\"],\"dayBranch\":[\"辰\"],\"hourBranch\":[\"午\"]}").eval(c));
        QtChart three = q("丙子", "戊寅", "甲辰", null);
        assertFalse(cond("{\"hourStem\":[\"庚\"]}").eval(three));
        assertFalse(cond("{\"hourBranch\":[\"午\"]}").eval(three));
        assertTrue(cond("{\"dayMasterStrong\":true}").eval(new QtChart("丙子", "戊寅", "甲辰", null, "VERY_STRONG", null)));
        assertTrue(cond("{\"dayMasterWeak\":true}").eval(new QtChart("丙子", "戊寅", "甲辰", null, "WEAK", null)));
        assertFalse(cond("{\"dayMasterWeak\":true}").eval(c));
        assertTrue(cond("{\"luckStems\":[\"丁\"],\"luckBranches\":[\"卯\"],\"luckElements\":[\"WOOD\"]}").eval(c, "丁卯"));
        assertFalse(cond("{\"luckStems\":[\"丁\"]}").eval(c));
        assertTrue(cond("{\"any\":[{\"stemsRevealed\":[\"乙\"]},{\"stemsRevealed\":[\"丙\"]}]}").eval(c));
        assertTrue(cond("{\"not\":{\"stemsRevealed\":[\"乙\"]}}").eval(c));
        assertFalse(cond("{\"monthHalf\":\"EARLY\"}").eval(c));
        assertTrue(cond("{\"monthHalf\":\"EARLY\"}").eval(new QtChart("丙子", "戊寅", "甲辰", null, "BALANCED", "EARLY")));
    }

    @Test
    void monthHalfSplitsAtZhongqi() {
        for (int year : List.of(1900, 1950, 1998, 2026, 2100)) {
            for (CalendarEngine.Term jie : CalendarEngine.termsOf(year)) {
                LocalDateTime qi = CalendarEngine.qiAfter(jie);
                assertTrue(qi.isAfter(jie.time()), jie + " " + qi);
                assertTrue(qi.isBefore(CalendarEngine.nextTerm(jie.time()).time()), jie + " " + qi);
            }
        }
        LocalDateTime dongzhi = CalendarEngine.qiAfter(CalendarEngine.term(1998, "大雪"));
        assertEquals("EARLY", report(solar(dongzhi.minusMinutes(1))).tiaoHou().monthHalf());
        assertEquals("LATE", report(solar(dongzhi)).tiaoHou().monthHalf());
        LocalDateTime dahan = CalendarEngine.qiAfter(CalendarEngine.term(2001, "小寒"));
        assertEquals("EARLY", TiaoHouEngine.monthHalf(solar(dahan.minusDays(3))));
        assertEquals("LATE", TiaoHouEngine.monthHalf(solar(dahan.plusDays(3))));

        Chart lunar = CHARTS.calculate(new BirthInput(CalendarType.LUNAR, Gender.MALE, null, 1998, 11, 5, false, "20:30", false, null, null), null);
        assertEquals("LATE", report(lunar).tiaoHou().monthHalf());

        Chart unknownSameDay = CHARTS.calculate(new BirthInput(CalendarType.SOLAR, Gender.MALE, dongzhi.toLocalDate().toString(),
                null, null, null, false, null, true, null, null), null);
        assertNull(TiaoHouEngine.monthHalf(unknownSameDay));
        Chart unknownOther = CHARTS.calculate(new BirthInput(CalendarType.SOLAR, Gender.MALE, dongzhi.toLocalDate().minusDays(5).toString(),
                null, null, null, false, null, true, null, null), null);
        assertEquals("EARLY", TiaoHouEngine.monthHalf(unknownOther));
    }

    /** 在 甲日未月 中找一个癸水透出的时刻。 */
    static Chart jiaWeiWithGui(LocalDate from, LocalDate to) {
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (CalendarEngine.dayIndex(d) % 10 != 0) continue;
            Chart c = solar(d.atTime(18, 0));
            if (c.pillars().month().zhi().equals("未") && c.pillars().hour().gan().equals("癸")) return c;
        }
        return null;
    }

    @Test
    void monthHalfRulesFollowBirthTime() {
        Chart early = null, late = null;
        for (int y = 1901; y < 2100 && (early == null || late == null); y++) {
            CalendarEngine.Term xiaoshu = CalendarEngine.term(y, "小暑");
            LocalDate dashu = CalendarEngine.qiAfter(xiaoshu).toLocalDate();
            if (early == null) early = jiaWeiWithGui(xiaoshu.time().toLocalDate().plusDays(1), dashu.minusDays(1));
            if (late == null) late = jiaWeiWithGui(dashu.plusDays(1), CalendarEngine.nextTerm(xiaoshu.time()).time().toLocalDate().minusDays(1));
        }
        Report e = report(early), l = report(late);
        assertEquals("EARLY", e.tiaoHou().monthHalf());
        assertTrue(ids(e, "natal").contains("QT-JIA-06-04"));
        assertEquals("LATE", l.tiaoHou().monthHalf());
        assertFalse(ids(l, "natal").contains("QT-JIA-06-04"));
        assertFalse(e.notices().contains(TiaoHouEngine.NO_HALF));

        Chart.Pillars p = early.pillars();
        Report direct = report(pillars(p.year().ganZhi(), p.month().ganZhi(), p.day().ganZhi(), p.hour().ganZhi()));
        assertNull(direct.tiaoHou().monthHalf());
        assertFalse(ids(direct, "natal").contains("QT-JIA-06-04"));
        assertTrue(direct.notices().contains(TiaoHouEngine.NO_HALF));
    }

    @Test
    void directPillarsSkipMonthHalf() {
        Report r = report(pillars("戊寅", "甲子", "甲辰", "甲戌", 1998));
        assertNull(r.tiaoHou().monthHalf());
        assertFalse(r.notices().contains(TiaoHouEngine.NO_HALF), "该组没有 monthHalf 规则");
        assertEquals(59, r.tiaoHou().score());
        Report noYear = report(pillars("戊寅", "甲子", "甲辰", "甲戌"));
        assertFalse(noYear.tiaoHou().decades().isEmpty());
        noYear.tiaoHou().decades().forEach(d -> assertNull(d.startYear()));
    }

    @Test
    void unknownHourNotice() {
        Report r = report(pillars("戊寅", "甲子", "甲辰", null));
        assertTrue(r.notices().contains(TiaoHouEngine.NO_HOUR));
        assertEquals("ABSENT", stem(r, "丁").status());
    }

    // ---------- §6.2 岁运效应 ----------
    static final QtRuleSet.Cell JIA_ZI = SET.cell("甲", "子");
    static List<TiaoHouEngine.Scored> fx(QtChart c, String gz) { return TiaoHouEngine.effects(JIA_ZI, c, gz); }
    static TiaoHouEngine.Scored e(String type, String stem, int delta) { return new TiaoHouEngine.Scored(new TiaoHou.Effect(type, stem), delta); }
    /** 甲子月，丁、庚均全无。 */
    static final QtChart NONE = q("甲子", "甲子", "甲子", "乙亥");
    /** 甲子月，丁、庚透出。 */
    static final QtChart BOTH = q("庚子", "甲子", "甲子", "丁卯");

    @Test
    void supplementByLuckStem() {
        assertEquals(List.of(e("SUPPLEMENT", "丁", 10)), fx(NONE, "丁卯"));
        assertEquals(List.of(e("SUPPLEMENT", "庚", 5)), fx(NONE, "庚子"));
        assertEquals(List.of(e("SUPPLEMENT", "丁", 10)), fx(NONE, "丁未"), "天干已补足时地支不重复");
        assertEquals(List.of(), fx(BOTH, "丁卯"));
    }

    @Test
    void supplementByLuckBranch() {
        assertEquals(List.of(e("SUPPLEMENT", "丁", 3)), fx(NONE, "甲午"));
        assertEquals(List.of(e("SUPPLEMENT", "庚", 3)), fx(NONE, "甲申"));
        QtChart hidden = q("甲戌", "甲子", "甲子", "乙亥");
        assertEquals(List.of(), fx(hidden, "甲午"), "原局已藏则地支不算补足");
        assertEquals(List.of(e("SUPPLEMENT", "丁", 10), e("SUPPLEMENT", "庚", 3)), fx(NONE, "丁申"));
    }

    @Test
    void breakByTabooControl() {
        assertEquals(List.of(e("BREAK", "丁", -10)), fx(BOTH, "癸亥"));
    }

    @Test
    void breakByCombination() {
        assertEquals(List.of(e("BREAK", "庚", -5)), fx(BOTH, "乙卯"));
        assertEquals(List.of(e("BREAK", "丁", -10), e("BREAK", "丁", -5)), fx(BOTH, "壬子"));
        // 丙为辅助，即使与首选五合也不算破局
        QtRuleSet.Cell cell = SET.cells().stream().filter(x -> x.secondaryStems().stream()
                .anyMatch(s -> x.primaryStems().stream().anyMatch(p -> QtTables.combines(s, p)))).findFirst().orElseThrow();
        String s = cell.secondaryStems().stream().filter(x -> cell.primaryStems().stream().anyMatch(p -> QtTables.combines(x, p))).findFirst().orElseThrow();
        String p = cell.primaryStems().stream().filter(x -> QtTables.combines(s, x)).findFirst().orElseThrow();
        QtChart c = q(p + "子", cell.dayStem() + cell.monthBranch(), cell.dayStem() + "子", null);
        assertEquals(List.of(e("ASSIST", s, 3)), TiaoHouEngine.effects(cell, c, s + "子").stream().filter(x -> !x.effect().type().equals("SUPPLEMENT")).toList());
    }

    @Test
    void assistBySecondary() {
        assertEquals(List.of(e("ASSIST", "丙", 3)), fx(BOTH, "丙子"));
        assertEquals(List.of(), fx(q("丙子", "甲子", "甲子", "乙亥"), "丙子"));
    }

    @Test
    void disturbByTaboo() {
        assertEquals(List.of(e("DISTURB", "癸", -4)), fx(NONE, "癸亥"));
        assertEquals(List.of(e("DISTURB", "壬", -4)), fx(NONE, "壬子"));
    }

    @Test
    void luckScoreCombinesEffectsAndRules() {
        QtChart c = q("己亥", "乙亥", "乙卯", "戊寅");
        QtRuleSet.Cell cell = SET.cell("乙", "亥");
        int natal = TiaoHouEngine.natalScore(cell, c, TiaoHouEngine.natalHits(cell, c));
        TiaoHouEngine.LuckResult r = TiaoHouEngine.luck(cell, c, natal, "丙午");
        assertEquals(List.of("QT-YI-10-06"), r.ruleIds());
        assertEquals(List.of(new TiaoHou.Effect("SUPPLEMENT", "丙")), r.effects());
        assertEquals(natal + 10 + 10, r.score());
        assertEquals("吉", r.grade().label);
        assertEquals(100, TiaoHouEngine.luck(cell, c, 95, "丙午").score());
        assertEquals(0, TiaoHouEngine.luck(JIA_ZI, BOTH, 5, "癸亥").score());
    }

    @Test
    void targetYearAddsLuckSection() {
        Chart c = pillars("己亥", "乙亥", "乙卯", "戊寅", 1959);
        Report none = report(c);
        assertTrue(section(none, "luck").isEmpty());
        assertNull(none.tiaoHou().year());
        assertTrue(none.tiaoHou().decades().stream().anyMatch(d -> d.ruleIds().contains("QT-YI-10-06")));

        Report r = ENGINE.report(c, SCHOOL, 2026);
        assertEquals(2026, r.targetYear());
        TiaoHou.Year y = r.tiaoHou().year();
        assertEquals(2026, y.year());
        assertEquals("丙午", y.ganZhi());
        assertEquals(List.of("QT-YI-10-06"), y.ruleIds());
        assertEquals(List.of("QT-YI-10-06"), ids(r, "luck"), "流年与大运同中一条规则时只列一次");
        assertEquals("luck_guidance", section(r, "luck").get(0).category());

        // 流年未命中而所属大运命中时，仍列入岁运配合
        TiaoHou.Decade d = r.tiaoHou().decades().stream().filter(x -> !x.ruleIds().isEmpty()).findFirst().orElseThrow();
        QtChart qc = QtChart.of(c, null);
        QtRuleSet.Cell cell = SET.cell("乙", "亥");
        for (int yr = d.startYear(); yr <= d.endYear(); yr++) {
            if (TiaoHouEngine.luck(cell, qc, 50, BaziTables.ganZhi(BaziTables.yearIndex(yr))).hits().isEmpty()) {
                Report x = ENGINE.report(c, SCHOOL, yr);
                assertTrue(x.tiaoHou().year().ruleIds().isEmpty());
                assertEquals(List.of("QT-YI-10-06"), ids(x, "luck"));
                return;
            }
        }
        fail("no year without luck hit");
    }

    @Test
    void placeholdersAreFilled() {
        assertEquals("甲子十一月丙午", TiaoHouEngine.fill("{dayStem}{monthBranch}{monthName}{luck}", JIA_ZI, "丙午"));
        assertEquals("甲", TiaoHouEngine.fill("{dayStem}{luck}", JIA_ZI, null));
    }

    @Test
    void maskingAndSerialization() throws Exception {
        Report r = ENGINE.report(sample(), SCHOOL, 2026);
        Report masked = r.withoutBirthDate();
        assertEquals(r.tiaoHou().decades().size(), masked.tiaoHou().decades().size());
        for (TiaoHou.Decade d : masked.tiaoHou().decades()) {
            assertNull(d.startYear());
            assertNull(d.endYear());
            assertNotNull(d.ganZhi());
        }
        assertEquals(r.tiaoHou().year(), masked.tiaoHou().year());
        assertEquals(r.sections(), masked.sections());
        assertFalse(OM.writeValueAsString(masked).contains("2003"));
        assertEquals(r, OM.readValue(OM.writeValueAsString(r), Report.class));

        String legacy = """
            {"topic":"DECADE","topicName":"十年大运","targetYear":null,"childrenSchool":"ZHENQUAN_GUANSHA","ruleSetVersion":"2.0.0",
             "summary":{"level":"GOOD","text":"概述"},
             "sections":[{"key":"luck","title":"大运","conclusions":[{"ruleId":"X","title":"t","text":"断语","polarity":"POSITIVE",
               "level":"GOOD","tags":[],"school":"ANY","citations":[],"plainText":"白话"}]}],
             "notices":[],"decadeInfo":{"index":1,"ganZhi":"乙丑","startAge":6,"endAge":15,"startYear":2003,"endYear":2012,"trend":[]}}
            """;
        Report old = OM.readValue(legacy, Report.class);
        assertNull(old.tiaoHou());
        Report.Conclusion k = old.sections().get(0).conclusions().get(0);
        assertNull(k.category());
        assertNull(k.grade());
        assertEquals("白话", k.plainText());
        String out = OM.writeValueAsString(old);
        assertFalse(out.contains("tiaoHou") || out.contains("\"category\"") || out.contains("\"grade\""));
        assertNull(old.withoutBirthDate().decadeInfo().startYear());
    }
}
