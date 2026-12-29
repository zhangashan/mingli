package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.config.BaziProperties;
import com.foresight.config.ForesightProperties;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.feature.ChartFeatures;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.exception.ErrorCode;
import com.foresight.exception.RuleLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class RuleEngineTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final BaziTables TABLES = new BaziTables();
    static final RuleLoader.RuleSet SET = new RuleLoader("classpath:rules/", true, true).load();
    static final FeatureExtractor FX = new FeatureExtractor(TABLES, BaziProperties.defaults(), SET.rules());
    static final ChartEngine CHARTS = new ChartEngine(TABLES, BaziProperties.defaults(), FX);
    static final RuleEngine ENGINE = new RuleEngine(SET, FX, new ForesightProperties.Level(3, 1, -1), 2);

    static BirthInput sample(Gender g, String hour) {
        return new BirthInput(CalendarType.PILLARS, g, null, null, null, null, false, null, hour == null,
                new BirthInput.PillarInput("戊寅", "甲子", "甲辰", hour), 1998);
    }

    @Test
    void loadsAllPhase2Rules() {
        assertEquals("2.1.0", SET.version());
        assertEquals(482, SET.rules().size());
        Set<String> books = new HashSet<>();
        int citations = 0;
        for (Rule r : SET.rules()) {
            assertFalse(r.citations().isEmpty(), r.id());
            citations += r.citations().size();
            r.citations().forEach(c -> books.add(c.book()));
            assertTrue(SET.templates().path("sections").has(r.then().section()), r.id());
        }
        assertEquals(761, citations);
        assertEquals(Set.of("原注滴天髓", "子平真诠评注", "滴天髓阐微", "渊海子平"), books);
        assertEquals(RuleLoader.PHASE2_BOOKS, books);
        assertTrue(RuleLoader.BOOKS.containsAll(books) && RuleLoader.BOOKS.contains("《三命通会》"));
        assertEquals(books.size() + 1, RuleLoader.BOOKS.size());
        for (Topic t : Topic.values()) {
            if (t == Topic.TIAO_HOU) continue; // 独立的穷通调候规则库
            assertTrue(SET.rules().stream().anyMatch(r -> r.topics().contains(t.name())), t.name());
            assertTrue(SET.templates().path("summary").has(t.name()), t.name());
        }
        assertEquals(482, new RuleLoader("classpath:rules/", false, true).load().rules().size());
    }

    @Test
    void draftRulesAreSkippedWhenDisabled(@TempDir Path dir) throws Exception {
        fixture(dir, a -> ((ObjectNode) a.get(0)).put("status", "draft"));
        int all = new RuleLoader(dir.toUri().toString(), true, false).load().rules().size();
        assertEquals(all - 1, new RuleLoader(dir.toUri().toString(), false, false).load().rules().size());
    }

    private Path fixture(Path dir, java.util.function.Consumer<ArrayNode> edit) throws Exception {
        Files.createDirectories(dir.resolve("rules"));
        Files.writeString(dir.resolve("manifest.json"), "{\"ruleSetVersion\":\"t\",\"files\":[\"rules/a.json\"]}");
        try (InputStream in = getClass().getResourceAsStream("/rules/marriage.json")) {
            ArrayNode arr = (ArrayNode) OM.readTree(in);
            edit.accept(arr);
            OM.writeValue(dir.resolve("rules/a.json").toFile(), arr);
        }
        return dir;
    }

    private RuleLoadException loadFails(Path dir) {
        RuleLoadException e = assertThrows(RuleLoadException.class, () -> new RuleLoader(dir.toUri().toString(), true, false).load());
        assertEquals(ErrorCode.RULE_LOAD, e.error());
        return e;
    }

    @Test
    void missingCitationsFailsFast(@TempDir Path dir) throws Exception {
        fixture(dir, a -> ((ObjectNode) a.get(0)).remove("citations"));
        assertTrue(loadFails(dir).getMessage().contains("ZPZQ-24-HQ-XI-001"));
    }

    @Test
    void emptyCitationsFailsFast(@TempDir Path dir) throws Exception {
        fixture(dir, a -> ((ObjectNode) a.get(1)).putArray("citations"));
        assertTrue(loadFails(dir).getMessage().contains("ZPZQ-24-HQ-JI-002"));
    }

    @Test
    void duplicateIdFailsFast(@TempDir Path dir) throws Exception {
        fixture(dir, a -> a.add(a.get(0).deepCopy()));
        assertTrue(loadFails(dir).getMessage().contains("重复"));
    }

    @Test
    void quoteMismatchFailsFast(@TempDir Path dir) throws Exception {
        Path src = Path.of("src/main/resources/rules");
        try (Stream<Path> s = Files.walk(src)) {
            for (Path p : s.toList()) {
                Path t = dir.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t); else Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Path f = dir.resolve("overall.json");
        ArrayNode arr = (ArrayNode) OM.readTree(f.toFile());
        ((ObjectNode) arr.get(0).get("citations").get(0)).put("quote", "不存在的原文");
        OM.writeValue(f.toFile(), arr);
        RuleLoadException e = assertThrows(RuleLoadException.class, () -> new RuleLoader(dir.toUri().toString(), true, true).load());
        assertTrue(e.getMessage().contains(arr.get(0).get("id").asText()));
    }

    @Test
    void overrideRemovesFailure() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        ChartFeatures f = FX.extract(c);
        f.put("pattern.name", "正官");
        f.put("tenGods.伤官.active", true);
        f.put("groups.印.active", true);
        f.put("xiangShen.damaged", false);
        List<String> ids = ENGINE.match(Topic.OVERALL, Gender.MALE, ChildrenSchool.ZHENQUAN_GUANSHA, f).stream().map(m -> m.rule().id()).toList();
        assertTrue(ids.contains("ZPZQ-09-ZG-JIU-003"));
        assertFalse(ids.contains("ZPZQ-09-ZG-BAI-002"));
    }

    @Test
    void placeholdersAreRendered() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        ChartFeatures f = FX.extract(c);
        f.put("health.organ", "肝");
        f.put("health.harmfulElementName", "金");
        f.put("health.targetElementName", "木");
        Report r = ENGINE.render(c, Topic.HEALTH, ChildrenSchool.ZHENQUAN_GUANSHA, null, f, f);
        Report.Conclusion x = r.sections().stream().flatMap(s -> s.conclusions().stream())
                .filter(k -> k.ruleId().equals("DTS-JB-003")).findFirst().orElseThrow();
        assertEquals("需留意肝", x.title());
        assertFalse(x.text().contains("{"), x.text());
        assertTrue(r.summary().text().contains("需留意肝"), r.summary().text());
        assertEquals("健康倾向", r.sections().stream().filter(s -> s.key().equals("health")).findFirst().orElseThrow().title());
        assertEquals("天干透伤官", RuleEngine.fill("{evidence}", f, List.of("天干透伤官")));
    }

    @Test
    void childrenSchoolSwitch() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, "甲戌"), null);
        ChartFeatures f = FX.extract(c);
        f.put("groups.官煞.present", true); f.put("groups.官煞.role", "USEFUL");
        f.put("groups.食伤.present", true); f.put("groups.食伤.role", "FAVORABLE");
        for (ChildrenSchool s : ChildrenSchool.values()) {
            var hits = ENGINE.match(Topic.CHILDREN, Gender.MALE, s, f);
            assertFalse(hits.isEmpty());
            for (var h : hits) assertTrue(h.rule().school().equals("ANY") || h.rule().school().equals(s.name()));
            assertTrue(hits.stream().anyMatch(h -> h.rule().school().equals(s.name())));
        }
    }

    @Test
    void notices() {
        Chart c = CHARTS.calculate(sample(Gender.MALE, null), null);
        Report r = ENGINE.report(c, Topic.CHILDREN, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        assertTrue(r.notices().contains(RuleEngine.NO_HOUR));
        r.sections().forEach(s -> s.conclusions().forEach(x -> assertNotEquals("ZPZQ-24-ZV-GONG-001", x.ruleId())));
        Report fem = ENGINE.report(CHARTS.calculate(sample(Gender.FEMALE, "甲戌"), null), Topic.CHILDREN, ChildrenSchool.DITIAN_SHISHANG, null);
        assertTrue(fem.notices().contains(RuleEngine.FEMALE_CHILDREN));
        ChartFeatures empty = new ChartFeatures();
        Report none = ENGINE.render(c, Topic.HEALTH, ChildrenSchool.ZHENQUAN_GUANSHA, null, empty, empty);
        assertTrue(none.sections().isEmpty());
        assertTrue(none.notices().contains(RuleEngine.NO_MATCH));
    }

    @Test
    void yearReport() {
        Chart c = CHARTS.calculate(new BirthInput(CalendarType.SOLAR, Gender.MALE, "1998-12-23", null, null, null, false, "20:30", false, null, null), null);
        Report r = ENGINE.report(c, Topic.YEAR, ChildrenSchool.ZHENQUAN_GUANSHA, 2026);
        assertEquals(2026, r.targetYear());
        assertEquals("丙午", r.yearInfo().ganZhi());
        assertEquals("丁卯", r.yearInfo().decade().ganZhi());
        assertEquals(5, r.yearInfo().trend().size());
    }
}
