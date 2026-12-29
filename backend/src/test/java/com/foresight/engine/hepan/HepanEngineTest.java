package com.foresight.engine.hepan;

import com.foresight.domain.Gender;
import com.foresight.dto.Chart;
import com.foresight.dto.Hepan;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static com.foresight.engine.hepan.HepanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class HepanEngineTest {
    static final String BASE_A = "戊寅 甲子 甲辰 甲戌";

    static String facts(Hepan.Item i) { return String.join("；", i.facts()); }

    static Hepan.Item rel(Hepan.Result r, String type) {
        return items(r, "RELATIONS").stream().filter(i -> i.type().equals(type)).findFirst()
                .orElseThrow(() -> new AssertionError("缺少 " + type));
    }

    static void sourced(Hepan.Item i) {
        assertTrue(i.sourced(), i.title());
        assertFalse(i.conclusion().isBlank());
        assertFalse(i.plainText().isBlank());
        assertFalse(i.ruleIds().isEmpty());
        assertFalse(i.citations().isEmpty());
        i.citations().forEach(c -> { assertNotNull(c.book()); assertNotNull(c.chapter()); assertNotNull(c.quote()); });
        assertNull(i.note());
    }

    static void factOnly(Hepan.Item i) {
        assertFalse(i.sourced(), i.title());
        assertNull(i.conclusion());
        assertNull(i.plainText());
        assertTrue(i.ruleIds().isEmpty());
        assertTrue(i.citations().isEmpty());
        assertFalse(i.facts().isEmpty());
        assertNotNull(i.note());
    }

    static Chart withFeatures(Chart c, Chart.Features f) {
        return new Chart(c.pillars(), c.dayMaster(), c.gender(), c.zodiac(), c.threePillarsOnly(), c.calendar(), c.monthCommand(), c.luck(), f);
    }

    @Test
    void allConfiguredRulesResolveFromLibrary() {
        assertEquals(List.of(), ENGINE.rules().unresolved());
        assertEquals(HepanEngine.SECTIONS, compare(BASE_A, "庚辰 壬午 丙申 丙申").sections().stream().map(Hepan.Section::key).toList());
    }

    @ParameterizedTest
    @CsvSource({
            "甲子,丙子,GENERATE_A_TO_B,木生火",
            "丙子,甲子,GENERATE_B_TO_A,木生火",
            "甲子,戊子,CONTROL_A_TO_B,木克土",
            "甲子,庚子,CONTROL_B_TO_A,金克木",
            "壬子,丙子,CONTROL_A_TO_B,水克火",
            "甲子,乙丑,SAME,日主同属木"})
    void dayMasterElements(String a, String b, String type, String title) {
        Hepan.Item i = items(compare("丙寅 丙寅 " + a, "丙寅 丙寅 " + b), "DAY_MASTER").get(0);
        assertEquals(type, i.type());
        assertEquals(title, i.title());
        sourced(i);
    }

    @Test
    void everyDayMasterPairIsCovered() {
        for (int x = 0; x < 10; x++) for (int y = 0; y < 10; y++) {
            Hepan.Result r = compare("丙寅 丙寅 " + BaziTables.ganZhi(x), "丙寅 丙寅 " + BaziTables.ganZhi(y));
            sourced(items(r, "DAY_MASTER").get(0));
            assertEquals(TABLES.tenGod(BaziTables.GAN.get(y), BaziTables.GAN.get(x)), items(r, "TEN_GODS").get(0).type());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "HE,丙寅 丙寅 甲子,丙寅 丙寅 己巳,甲方日干甲与乙方日干己：甲己相合",
            "LIUHE,丙寅 丙寅 甲子,丙寅 丙寅 乙丑,甲方日支子与乙方日支丑：子丑六合",
            "CHONG,丙寅 丙寅 甲子,丙寅 丙寅 丙午,甲方日支子与乙方日支午：子午相冲",
            "XING,丙寅 丙寅 甲子,丙寅 丙寅 丁卯,甲方日支子与乙方日支卯：子卯相刑",
            "HAI,丙寅 丙寅 甲子,丙寅 丙寅 辛未,甲方日支子与乙方日支未：子未相害"})
    void pairRelations(String type, String a, String b, String fact) {
        Hepan.Item i = rel(compare(a, b), type);
        assertTrue(i.facts().contains(fact), facts(i));
        assertEquals(i.facts().size(), i.links().size());
        sourced(i);
    }

    @Test
    void sanheNeedsBothSides() {
        Hepan.Item i = rel(compare("丙申 丙子 丙子", "丙辰 丙辰 丙辰"), "SANHE");
        assertEquals("申子辰三合水局（甲方：年支申、月支子、日支子；乙方：年支辰、月支辰、日支辰）", i.facts().get(0));
        sourced(i);
        Hepan.Result alone = compare("丙申 丙子 丙辰", "丙辰 丙辰 丙辰");
        assertTrue(items(alone, "RELATIONS").stream().noneMatch(x -> x.type().equals("SANHE")));
    }

    @Test
    void noRelationsGivesEmptyText() {
        Hepan.Section s = compare("甲子 甲子 甲子", "甲子 甲子 甲子").sections().get(1);
        assertTrue(s.items().isEmpty());
        assertNotNull(s.emptyText());
    }

    @Test
    void mutualTenGods() {
        List<Hepan.Item> g = items(compare(BASE_A, "庚辰 壬午 丙申 丙申"), "TEN_GODS");
        assertEquals("以乙方日主丙为准，甲方日主甲为偏印", g.get(0).facts().get(0));
        assertEquals("以甲方日主甲为准，乙方日主丙为食神", g.get(1).facts().get(0));
        factOnly(g.get(0));
        sourced(g.get(1));
    }

    @Test
    void tiaoHouCitesQiongtong() {
        Hepan.Item hit = items(compare(BASE_A, "庚辰 壬午 丙申 丙申"), "TIAO_HOU").get(0);
        assertEquals("PROVIDED", hit.type());
        assertTrue(facts(hit).contains("首选调候用神为丁、庚"), facts(hit));
        assertTrue(facts(hit).contains("庚见于乙方的年干"), facts(hit));
        assertTrue(facts(hit).contains("丁为乙方月支的本气"), facts(hit));
        sourced(hit);
        assertTrue(hit.citations().get(0).book().contains("穷通宝鉴"));
        assertTrue(hit.ruleIds().get(0).startsWith("QT-MATRIX-"));

        Hepan.Item miss = items(compare(BASE_A, "壬子 壬子 壬子"), "TIAO_HOU").get(0);
        assertEquals("NOT_PROVIDED", miss.type());
        sourced(miss);
    }

    @Test
    void usefulGodRoles() {
        Chart a = withFeatures(chart(BASE_A), new Chart.Features("STRONG", 60, "正印", "食神", List.of("财"), List.of("印"), List.of()));
        String[][] cases = {{"丙子", "USEFUL"}, {"戊子", "FAVORABLE"}, {"壬子", "UNFAVORABLE"}, {"庚子", "IDLE"}};
        for (String[] c : cases) {
            Hepan.Item i = items(compare(ENGINE, a, chart("丙寅 丙寅 " + c[0])), "USEFUL_GOD").get(0);
            assertEquals(c[1], i.type());
            assertEquals("甲方用神为食神（火），喜财（土），忌印（水）", i.facts().get(0));
            if (c[1].equals("IDLE")) factOnly(i); else sourced(i);
        }
    }

    @Test
    void missingUsefulGodIsFactOnly() {
        Chart a = withFeatures(chart(BASE_A), new Chart.Features(null, null, null, null, List.of(), List.of(), List.of()));
        Hepan.Item i = items(compare(ENGINE, a, chart("丙寅 丙寅 丙子")), "USEFUL_GOD").get(0);
        assertEquals("UNKNOWN", i.type());
        factOnly(i);
    }

    @ParameterizedTest
    @CsvSource({
            "甲子,丙午,CHONG,日支子午相冲",
            "甲子,乙丑,LIUHE,日支子丑六合",
            "甲子,丙辰,SANHE,日支子辰同属申子辰三合",
            "甲子,丁卯,XING,日支子卯相刑",
            "甲子,辛未,HAI,日支子未相害",
            "甲子,丙子,SAME,日支同为子",
            "甲子,丙寅,NONE,日支子与寅之间无合、冲、刑、害关系"})
    void palaceIsFactOnly(String a, String b, String type, String fact) {
        Hepan.Item i = items(compare("丙寅 丙寅 " + a, "丙寅 丙寅 " + b), "PALACE").get(0);
        assertEquals(type, i.type());
        assertEquals(fact, i.facts().get(0));
        factOnly(i);
    }

    @Test
    void withoutLibraryEverythingIsFactOnly() {
        HepanEngine bare = new HepanEngine(TABLES, TiaoHouEngine.standalone().ruleSet(), new HepanRules(List.of()));
        Hepan.Result r = compare(bare, chart(BASE_A), chart("庚辰 壬午 丙申 丙申"));
        for (Hepan.Section s : r.sections()) if (!s.key().equals("TIAO_HOU")) s.items().forEach(HepanEngineTest::factOnly);
    }

    @Test
    void unknownHourAndGenderIndependence() {
        Hepan.Result r = compare("戊寅 甲子 甲辰", "庚辰 壬午 丙申 丙申");
        assertTrue(r.notices().get(0).startsWith("甲方时辰不详"));
        Hepan.Result other = compare(ENGINE, chart("戊寅 甲子 甲辰", Gender.FEMALE), chart("庚辰 壬午 丙申 丙申", Gender.FEMALE));
        assertEquals(r.sections(), other.sections());
    }
}
