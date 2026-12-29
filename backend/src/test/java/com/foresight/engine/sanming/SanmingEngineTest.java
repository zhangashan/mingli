package com.foresight.engine.sanming;

import com.fasterxml.jackson.databind.JsonNode;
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
import com.foresight.engine.feature.SanmingFeatures;
import com.foresight.engine.rule.*;
import com.foresight.exception.ApiException;
import com.foresight.exception.RuleLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SanmingEngineTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final BaziTables TABLES = new BaziTables();
    static final RuleLoader.RuleSet SET = new RuleLoader("classpath:rules/", true, true).load();
    static final FeatureExtractor FX = new FeatureExtractor(TABLES, BaziProperties.defaults(), SET.rules());
    static final ChartEngine CHARTS = new ChartEngine(TABLES, BaziProperties.defaults(), FX);
    static final SanmingEngine SM = new SanmingEngine(SanmingLoader.DEFAULT_LOCATION, FX);
    static final SanmingRuleSet RULES = SM.ruleSet();
    static final RuleEngine ENGINE = new RuleEngine(SET, FX, new ForesightProperties.Level(3, 1, -1), 2, null, SM);
    static final ChildrenSchool SCHOOL = ChildrenSchool.ZHENQUAN_GUANSHA;
    static final Map<String, Rule> BY_ID = new HashMap<>();
    static {
        RULES.rules().forEach(r -> BY_ID.put(r.id(), r));
        SET.rules().forEach(r -> BY_ID.put(r.id(), r));
    }

    static Chart chart(String pillars) { return chart(pillars, Gender.MALE); }
    static Chart chart(String pillars, Gender g) {
        String[] p = pillars.split(" ");
        return CHARTS.calculate(new BirthInput(CalendarType.PILLARS, g, null, null, null, null, false, null, p.length == 3,
                new BirthInput.PillarInput(p[0], p[1], p[2], p.length == 3 ? null : p[3]), null), null);
    }
    static int yearOf(String gz) { return 1984 + BaziTables.indexOf(gz); }
    static List<String> ids(List<Report.Conclusion> l) { return l.stream().map(Report.Conclusion::ruleId).toList(); }
    static String join(JsonNode a) { List<String> l = new ArrayList<>(); a.forEach(x -> l.add(x.asText())); return String.join(" ", l); }
    static Report.Section section(Report r) { return r.sections().stream().filter(s -> s.key().equals("sanming_topics")).findFirst().orElse(null); }
    static Report.Conclusion find(Report r, String id) {
        return r.sections().stream().flatMap(s -> s.conclusions().stream()).filter(c -> c.ruleId().equals(id)).findFirst().orElse(null);
    }

    // ---------- 加载 ----------

    @Test
    void loadsAllRulesWithVerifiedCitations() {
        assertEquals("sanming-1.0.0", RULES.version());
        assertEquals(1815, RULES.rules().size());
        assertEquals(1815, RULES.citationCount());
        assertEquals(1403, RULES.module("day_hour").ruleCount());
        assertEquals(198, RULES.module("nayin").ruleCount());
        assertEquals(50, RULES.module("special_patterns").ruleCount());
        assertEquals(164, RULES.module("topics").ruleCount());
        Set<String> sources = new HashSet<>();
        for (Rule r : RULES.rules()) {
            assertEquals(r.module().equals("topics") ? Rule.ENHANCE : Rule.INDEPENDENT, r.integration());
            for (Citation c : r.citations()) {
                assertEquals("《三命通会》", c.book());
                assertTrue(c.volume().startsWith("卷"));
                sources.add(c.source());
            }
        }
        assertEquals(Set.of("sanming_wan_utf8.txt", "sanming_pdf_clean.txt"), sources);
        assertEquals(471, SET.rules().size(), "phase2 规则库不受影响");
    }

    private RuleLoadException broken(Path dir, String file, Consumer<JsonNode> edit) throws Exception {
        Path src = Path.of("src/main/resources/rules/sanming");
        try (Stream<Path> s = Files.walk(src)) {
            for (Path p : s.toList()) {
                Path t = dir.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t); else Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        JsonNode n = OM.readTree(dir.resolve(file).toFile());
        edit.accept(n);
        OM.writeValue(dir.resolve(file).toFile(), n);
        RuleLoadException e = assertThrows(RuleLoadException.class, () -> new SanmingLoader(dir.toUri().toString()).load());
        assertTrue(e.getMessage().contains("三命通会"), e.getMessage());
        return e;
    }
    static ObjectNode cite(JsonNode n) { return (ObjectNode) n.at("/0/citations/0"); }
    static final String DM = "rules/topics/day_master.json";

    @Test void rejectsQuoteMismatch(@TempDir Path d) throws Exception {
        assertTrue(broken(d, DM, n -> cite(n).put("quote", "并不存在的原文")).getMessage().contains("不一致"));
    }
    @Test void rejectsWrongSource(@TempDir Path d) throws Exception {
        broken(d, DM, n -> cite(n).put("source", "sanming_pdf_clean.txt"));
    }
    @Test void rejectsUnknownSource(@TempDir Path d) throws Exception {
        assertTrue(broken(d, DM, n -> cite(n).put("source", "none.txt")).getMessage().contains("找不到原文"));
    }
    @Test void rejectsBadVolume(@TempDir Path d) throws Exception {
        assertTrue(broken(d, DM, n -> cite(n).put("volume", "卷十三")).getMessage().contains("卷次"));
    }
    @Test void rejectsBadIntegration(@TempDir Path d) throws Exception {
        assertTrue(broken(d, DM, n -> ((ObjectNode) n.get(0)).put("integration", "X")).getMessage().contains("integration"));
    }
    @Test void rejectsDuplicateId(@TempDir Path d) throws Exception {
        assertTrue(broken(d, DM, n -> ((ArrayNode) n).add(n.get(0).deepCopy())).getMessage().contains("重复"));
    }
    @Test void rejectsCountMismatch(@TempDir Path d) throws Exception {
        assertTrue(broken(d, "rules/manifest.json", n -> ((ObjectNode) n.at("/modules/0")).put("ruleCount", 1)).getMessage().contains("规则数"));
    }

    @Test
    void buildsIndexes() {
        assertEquals(710, RULES.dayHourIndex().size());
        assertEquals(119, RULES.stemHourIndex().size());
        assertEquals(60, RULES.nayinIndex().size());
        ChartFeatures f = FX.extract(chart("戊寅 甲子 甲辰 甲戌"));
        assertTrue(RULES.candidates("day_hour", f).size() < 15);
        List<Rule> ny = RULES.candidates("nayin", f);
        assertTrue(ny.size() < 20);
        assertTrue(ny.stream().anyMatch(r -> r.id().equals("SMTH-NY-IMG-08")));
    }

    // ---------- 特征 ----------

    static void paths(JsonNode c, List<JsonNode> out) {
        if (c.has("all")) c.get("all").forEach(x -> paths(x, out));
        else if (c.has("any")) c.get("any").forEach(x -> paths(x, out));
        else if (c.has("not")) paths(c.get("not"), out);
        else if (c.has("path")) out.add(c);
    }

    @Test
    void everyPathExistsAndDescribesInChinese() {
        Chart c = chart("戊寅 甲子 甲辰 甲戌");
        ChartFeatures f = FX.withYear(c, FX.extract(c), 2028, "丁卯");
        Set<String> seen = new HashSet<>();
        for (Rule r : RULES.rules()) {
            List<JsonNode> ls = new ArrayList<>();
            paths(r.when(), ls);
            for (JsonNode l : ls) {
                String p = l.get("path").asText();
                assertTrue(f.has(p), r.id() + " " + p);
                if (p.startsWith("sanming.") && seen.add(p)) {
                    String d = ConditionEvaluator.describe(l, f);
                    assertFalse(d.matches(".*[A-Za-z].*"), p + " -> " + d);
                    assertNotEquals("三命通会条件成立", d);
                }
            }
        }
        for (String p : f.values().keySet()) {
            if (!p.startsWith("sanming.")) continue;
            ObjectNode l = OM.createObjectNode().put("path", p).put("op", "eq").put("value", "甲子");
            String d = ConditionEvaluator.describe(l, f);
            assertFalse(d.matches(".*[A-Za-z].*"), p + " -> " + d);
            assertNotEquals("三命通会条件成立", d, p);
        }
        assertEquals("甲辰日甲戌时", ConditionEvaluator.describe(OM.createObjectNode().put("path", "sanming.dayHour").put("op", "eq"), f));
        assertEquals("月柱纳音为年命所生", ConditionEvaluator.describe(OM.createObjectNode().put("path", "sanming.nayin.relation.month").put("op", "eq"), f));
    }

    @Test
    void parityWithReferenceImplementation() throws Exception {
        JsonNode fx = OM.readTree(Path.of("src/test/resources/sanming-parity.json").toFile());
        for (JsonNode k : fx.get("cases")) {
            Chart c = chart(join(k.get("pillars")));
            ChartFeatures f = FX.withYear(c, FX.extract(c), yearOf(k.get("year").asText()), null);
            Map<String, Object> got = new HashMap<>();
            f.values().forEach((p, v) -> { if (p.startsWith("sanming.")) got.put(p, v); });
            assertEquals(k.get("features"), OM.valueToTree(got), c.pillarsText());
            List<String> hits = new ArrayList<>();
            for (String m : SanmingRuleSet.INDEPENDENT_MODULES) SM.hits(RULES.candidates(m, f), Gender.MALE, null, f).forEach(r -> hits.add(r.id()));
            Collections.sort(hits);
            assertEquals(k.get("hits"), OM.valueToTree(hits), c.pillarsText());
        }
        for (JsonNode s : fx.get("smoke")) {
            Gender g = Gender.valueOf(s.get("gender").asText());
            Chart c = chart(join(s.get("pillars")), g);
            ChartFeatures f = FX.extract(c);
            if (!s.get("year").isNull()) f = FX.withYear(c, f, yearOf(s.get("year").asText()), null);
            Iterator<Map.Entry<String, JsonNode>> it = s.get("phase2").fields();
            while (it.hasNext()) { var e = it.next(); f.put(e.getKey(), OM.convertValue(e.getValue(), Object.class)); }
            Set<String> hits = new HashSet<>();
            SM.hits(RULES.rules(), g, null, f).forEach(r -> hits.add(r.id()));
            for (JsonNode h : s.get("hit")) assertTrue(hits.contains(h.asText()), c.pillarsText() + " " + h);
            for (JsonNode h : s.get("miss")) assertFalse(hits.contains(h.asText()), c.pillarsText() + " " + h);
        }
    }

    @Test
    void smokeCasesOnRealFeatures() {
        // verify_sanming.py 冒烟用例中不依赖人工覆盖特征的命中项，用真实特征引擎复测
        record Case(String p, Gender g, String y, String luck, List<String> hit, List<String> miss) {}
        List<Case> cs = List.of(
                new Case("戊寅 甲子 甲辰 甲戌", Gender.MALE, "戊申", "丁卯", List.of("SMTH-DH-G0111", "SMTH-DH-4111-01", "SMTH-NY-IMG-08", "SMTH-NY-JZ-15", "SMTH-NY-IX-18", "SMTH-TP-DM-01", "SMTH-TP-MS-01", "SMTH-TP-SY-Y01"), List.of("SMTH-DH-G0101", "SMTH-NY-IMG-01", "SMTH-SP-NQLB", "SMTH-TP-SY-Y02")),
                new Case("庚辰 壬午 丙申 丙申", Gender.FEMALE, "丙申", null, List.of("SMTH-DH-3309-01", "SMTH-DH-3309-02", "SMTH-TP-DM-03", "SMTH-TP-SY-Y06"), List.of("SMTH-DH-3309-03", "SMTH-TP-LQ-02", "SMTH-TP-SY-Y07")),
                new Case("甲子 乙亥 甲子 甲子", Gender.MALE, null, null, List.of("SMTH-SP-ZYSL", "SMTH-DH-0101-01", "SMTH-DH-G0101", "SMTH-NY-IMG-01"), List.of("SMTH-DH-0101-02", "SMTH-DH-0101-03")),
                new Case("壬辰 甲辰 壬辰 壬寅", Gender.MALE, null, null, List.of("SMTH-SP-NQLB", "SMTH-TP-DM-09"), List.of("SMTH-SP-ZYSL")),
                new Case("甲戌 丙寅 甲寅 丙寅", Gender.MALE, null, null, List.of("SMTH-SP-RLGS", "SMTH-TP-DM-01"), List.of("SMTH-SP-NQLB")),
                new Case("甲子 甲戌 甲子 甲戌", Gender.MALE, "庚午", null, List.of("SMTH-SP-TYYQ", "SMTH-TP-SY-Y07"), List.of("SMTH-SP-DYYQ")));
        for (Case k : cs) {
            Chart c = chart(k.p(), k.g());
            ChartFeatures f = FX.extract(c);
            if (k.y() != null) f = FX.withYear(c, f, yearOf(k.y()), k.luck());
            Set<String> hits = new HashSet<>();
            SM.hits(RULES.rules(), k.g(), null, f).forEach(r -> hits.add(r.id()));
            for (String h : k.hit()) assertTrue(hits.contains(h), k.p() + " " + h);
            for (String h : k.miss()) assertFalse(hits.contains(h), k.p() + " " + h);
        }
    }

    @Test
    void specificFeatures() {
        ChartFeatures f = FX.extract(chart("戊申 辛亥 庚寅 辛巳"));
        assertEquals("四生", f.get("sanming.pureBranches"));
        assertNull(f.get("sanming.branchFrame"));
        assertEquals(0, f.get("sanming.count.子"));
        assertEquals(true, FX.extract(chart("乙巳 丁亥 癸亥 丁巳")).get("sanming.foodSameNest"));
        assertEquals(true, FX.extract(chart("庚寅 甲寅 庚寅 戊寅")).get("sanming.same.allBranches"));
        assertEquals("WOOD", FX.extract(chart("癸亥 乙卯 乙未 壬午")).get("sanming.branchFrame"));
        assertEquals("SAME", SanmingFeatures.relation("WOOD", "WOOD"));
        assertEquals("GENERATED_BY_YEAR", SanmingFeatures.relation("WOOD", "FIRE"));
        assertEquals("CONTROLLED_BY_YEAR", SanmingFeatures.relation("WOOD", "EARTH"));
        assertEquals("CONTROLS_YEAR", SanmingFeatures.relation("WOOD", "METAL"));
        assertEquals("GENERATES_YEAR", SanmingFeatures.relation("WOOD", "WATER"));

        Chart c = chart("戊寅 甲子 甲辰 甲戌");
        assertFalse(FX.extract(c).has("sanming.year.fuYinDay"));
        assertTrue(FX.withYear(c, FX.extract(c), yearOf("甲辰")).bool("sanming.year.fuYinDay"));
        assertTrue(FX.withYear(c, FX.extract(c), yearOf("庚戌")).bool("sanming.year.fanYinDay"));
        assertTrue(FX.withYear(c, FX.extract(c), yearOf("戊戌")).bool("sanming.year.fanYinDay"));
        assertFalse(FX.withYear(c, FX.extract(c), yearOf("丙戌")).bool("sanming.year.fanYinDay"));
    }

    @Test
    void missingHourNullsDependentFeatures() {
        ChartFeatures f = FX.extract(chart("戊寅 甲子 甲辰"));
        Set<String> kept = Set.of("sanming.same.monthDayStem", "sanming.nayin.relation.month", "sanming.nayin.relation.day");
        for (var e : f.values().entrySet()) {
            String p = e.getKey();
            if (!p.startsWith("sanming.")) continue;
            boolean keep = kept.contains(p) || p.matches("sanming\\.(pillar\\.(year|month|day)(Zhi)?|nayin\\.(year|month|day)(Element)?)");
            if (keep) assertNotNull(e.getValue(), p); else assertNull(e.getValue(), p);
        }
    }

    // ---------- 独立模块 ----------

    @Test
    void dayHourLayers() {
        Sanming s = SM.evaluate(chart("庚辰 壬午 丙申 丙申", Gender.FEMALE), List.of("day_hour"));
        assertEquals("sanming-1.0.0", s.ruleSetVersion());
        assertEquals(1, s.modules().size());
        Sanming.DayHour m = (Sanming.DayHour) s.modules().get(0);
        assertEquals("六十甲子日时断", m.title());
        assertEquals("MODE", m.form());
        assertTrue(m.available());
        assertEquals("丙申-丙申", m.key());
        assertEquals(List.of("combo_cond", "combo", "stem_hour"), m.layers().stream().map(Sanming.Layer::layer).toList());
        assertEquals(List.of("SMTH-DH-3309-02"), ids(m.layers().get(0).conclusions()));
        assertEquals(List.of("SMTH-DH-3309-01"), ids(m.layers().get(1).conclusions()));
        Report.Conclusion c = m.layers().get(2).conclusions().get(0);
        Rule r = BY_ID.get("SMTH-DH-G0309");
        assertEquals(r.id(), c.ruleId());
        assertEquals(r.then().textTemplate(), c.text());
        assertEquals(r.then().plainTextTemplate(), c.plainText());
        assertEquals("day_hour", c.module());
        assertEquals("day_hour.stem_hour", c.category());
        assertTrue(s.notices().isEmpty());

        Sanming none = SM.evaluate(chart("庚辰 壬午 丁未 癸卯"), List.of("day_hour"));
        assertEquals(List.of(SanmingEngine.NO_DAY_HOUR_RULE), none.notices());
    }

    @Test
    void nayinModule() {
        Sanming.Nayin m = (Sanming.Nayin) SM.evaluate(chart("戊寅 甲子 甲辰 甲戌"), List.of("nayin")).modules().get(0);
        assertEquals("DIMENSION", m.form());
        assertEquals(List.of(
                new Sanming.NayinPillar("year", "戊寅", "城头土", "EARTH", null),
                new Sanming.NayinPillar("month", "甲子", "海中金", "METAL", "GENERATED_BY_YEAR")), m.pillars().subList(0, 2));
        assertEquals(new Sanming.NayinPillar("day", "甲辰", "覆灯火", "FIRE", "GENERATES_YEAR"), m.pillars().get(2));
        assertEquals("hour", m.pillars().get(3).position());
        List<String> ids = ids(m.conclusions());
        assertEquals("SMTH-NY-IX-18", ids.get(0));
        assertEquals(List.of("SMTH-NY-JZ-15", "SMTH-NY-IMG-08"), ids.subList(ids.size() - 2, ids.size()));
    }

    @Test
    void specialPatterns() {
        Sanming.SpecialPatterns m = (Sanming.SpecialPatterns) SM.evaluate(chart("壬辰 甲辰 壬辰 壬寅"), List.of("special_patterns")).modules().get(0);
        assertTrue(ids(m.conclusions()).contains("SMTH-SP-NQLB"));
        Sanming many = SM.evaluate(chart("乙卯 己卯 甲戌 乙亥"), List.of("special_patterns"));
        assertEquals(3, ((Sanming.SpecialPatterns) many.modules().get(0)).conclusions().size());
        assertEquals(List.of(SanmingEngine.TOO_MANY_PATTERNS), many.notices());
    }

    @Test
    void missingHourEvaluation() {
        Sanming s = SM.evaluate(chart("戊寅 甲子 甲辰"), null);
        assertEquals(List.of("day_hour", "nayin", "special_patterns"), s.modules().stream().map(Sanming.Module::module).toList());
        Sanming.DayHour d = (Sanming.DayHour) s.modules().get(0);
        assertFalse(d.available());
        assertNull(d.key());
        assertTrue(d.layers().stream().allMatch(l -> l.conclusions().isEmpty()));
        assertTrue(s.notices().contains(SanmingEngine.NO_HOUR_DAY_HOUR));
        Sanming.Nayin n = (Sanming.Nayin) s.modules().get(1);
        assertEquals(3, n.pillars().size());
        assertTrue(ids(n.conclusions()).contains("SMTH-NY-IMG-08"));
        assertFalse(ids(n.conclusions()).contains("SMTH-NY-IX-18"));
        assertTrue(((Sanming.SpecialPatterns) s.modules().get(2)).conclusions().isEmpty());
    }

    @Test
    void moduleSelection() {
        assertEquals(3, SanmingEngine.normalizeModules(List.of()).size());
        assertEquals(List.of("nayin"), SanmingEngine.normalizeModules(List.of("nayin", "nayin")));
        assertThrows(ApiException.class, () -> SanmingEngine.normalizeModules(List.of("topics")));
    }

    // ---------- 专题增强 ----------

    static Rule base(String id, String level, String polarity, int score, String path) {
        ObjectNode w = OM.createObjectNode().put("path", path).put("op", "exists");
        return new Rule(id, id, List.of("YEAR"), "luck.year", "composite", "ANY", "ANY", false, w, List.of(), 50,
                new Rule.Then(id, "t", polarity, level, score, List.of(), "s", "p"),
                List.of(new Citation("渊海子平", "c", 1, 1, "q", null)), "reviewed", null);
    }

    SanmingEngine only(List<String> enh, Map<String, List<String>> syn) {
        return new SanmingEngine(new SanmingRuleSet("v", LocalDateTime.now(), RULES.modules(),
                enh.stream().map(BY_ID::get).toList(), SanmingFeatures.nayinTable(), syn), FX);
    }

    ChartFeatures luckFeatures() {
        Chart c = chart("甲子 甲戌 甲子 甲戌");
        ChartFeatures f = FX.withYear(c, FX.extract(c), yearOf("壬辰"), "丙寅");
        f.put("year.luckOutcome", "GOOD");          // Y04 +1
        f.put("year.dayOffendsYear", false);
        f.put("year.zhengTaiSui", true);            // Y03 -1
        f.put("pattern.name", "正官");
        f.put("luck.zhiMainTenGod", "正官");        // L01 +1
        f.put("b", true);
        return f;
    }

    @Test
    void mergeRules() {
        ChartFeatures f = luckFeatures();
        SanmingEngine e = only(List.of("SMTH-TP-SY-L01", "SMTH-TP-SY-Y03", "SMTH-TP-SY-Y04"),
                Map.of("SMTH-TP-SY-L01", List.of("A"), "SMTH-TP-SY-Y03", List.of("B")));
        Rule a = base("A", "FAIR", "POSITIVE", 1, "b"), b = base("B", "GOOD", "POSITIVE", 2, "b");
        SanmingEngine.Merge m = e.merge(Topic.YEAR, Gender.MALE, SCHOOL, f, List.of(a, b));
        assertEquals(List.of(new Sanming.Merged("SMTH-TP-SY-L01", "A")), m.merged());
        assertEquals(2, m.citations().get("A").size());
        assertEquals("《三命通会》", m.citations().get("A").get(1).book());
        assertEquals(1, a.citations().size(), "不改动规则库中的引文");
        assertEquals(List.of("SMTH-TP-SY-Y04", "SMTH-TP-SY-Y03"), ids(m.conclusions()));
        assertNull(m.conclusions().get(0).alternative());
        Report.Conclusion alt = m.conclusions().get(1);
        assertTrue(alt.alternative());
        assertEquals("B", alt.alternativeOf());
        assertEquals("另说", alt.tags().get(0));
        assertEquals(1, m.scoreDelta(), "另说与已合并规则不计分");
    }

    @Test
    void scoreIsCapped() {
        ChartFeatures f = luckFeatures();
        f.put("year.zhengTaiSui", false);
        f.put("groups.财.present", false);
        f.put("luck.ganTenGod", "正财");           // L08 +1
        SanmingEngine e = only(List.of("SMTH-TP-SY-L01", "SMTH-TP-SY-L08", "SMTH-TP-SY-Y04"), Map.of());
        SanmingEngine.Merge m = e.merge(Topic.YEAR, Gender.MALE, SCHOOL, f, List.of());
        assertEquals(3, m.conclusions().size());
        assertEquals(2, m.scoreDelta());
        assertEquals(-2, SanmingEngine.cap(-5));

        // 上限直接体现在报告等级：阈值 good=3 时 +3 被封顶为 +2 -> FAIR
        RuleLoader.RuleSet empty = new RuleLoader.RuleSet("2.1.0", List.of(), SET.templates(), SET.loadedAt());
        RuleEngine re = new RuleEngine(empty, FX, new ForesightProperties.Level(3, 1, -1), 1, null, e);
        Chart c = chart("戊寅 甲子 甲辰 甲戌");
        for (int y = 2000; y < 2060; y++) {
            Report r = re.report(c, Topic.YEAR, SCHOOL, y, null, true);
            assertTrue(Math.abs(r.sanming().scoreDelta()) <= 2);
            assertNotEquals("GOOD", r.summary().level());
            if (section(r) != null) {
                assertEquals("FAIR", r.summary().level());
                assertFalse(r.notices().contains(RuleEngine.NO_MATCH));
            }
            assertEquals(r.summary().level(), r.yearInfo().trend().get(1).level());
        }
    }

    @Test
    void synonymTableReferencesRealRules() {
        assertFalse(RULES.allSynonyms().isEmpty());
        RULES.allSynonyms().forEach((id, l) -> l.forEach(b -> {
            if (com.foresight.output.ContentRedline.of("bazi").registered().containsKey(b)) return; // 已按红线隐藏
            assertNotNull(BY_ID.get(b), b);
            assertFalse(Collections.disjoint(BY_ID.get(id).topics(), BY_ID.get(b).topics()), id + b);
        }));
        for (String id : SanmingEngine.ZHUANWANG_PATTERNS) assertEquals("special_patterns.element", BY_ID.get(id).category());
    }

    @Test
    void enhancedReports() {
        Chart c = chart("戊寅 甲子 甲辰 甲戌");
        Report off = ENGINE.report(c, Topic.OVERALL, SCHOOL, null);
        assertEquals(off, ENGINE.report(c, Topic.OVERALL, SCHOOL, null, null, false));
        assertNull(off.sanming());
        assertNull(section(off));

        Report on = ENGINE.report(c, Topic.OVERALL, SCHOOL, null, null, true);
        assertEquals("2.1.0", on.ruleSetVersion());
        assertEquals("sanming-1.0.0", on.sanming().ruleSetVersion());
        Report.Section s = section(on);
        assertEquals(s, on.sections().get(on.sections().size() - 1));
        assertTrue(ids(s.conclusions()).containsAll(List.of("SMTH-TP-DM-01", "SMTH-TP-MS-01")));
        assertTrue(s.conclusions().stream().allMatch(x -> x.ruleId().startsWith("SMTH-TP-") && x.module().equals("topics")));
        assertTrue(on.summary().text().contains(BY_ID.get("SMTH-TP-MS-01").then().title()));

        Report p = ENGINE.report(c, Topic.PERSONALITY, SCHOOL, null, null, true);
        assertTrue(p.sanming().merged().contains(new Sanming.Merged("SMTH-TP-DM-01", "DTS-TS07-001")));
        assertTrue(find(p, "DTS-TS07-001").citations().stream().anyMatch(x -> x.book().equals("《三命通会》")));
        assertNull(find(p, "SMTH-TP-DM-01"));

        int y = yearOf("甲辰");
        Report yr = ENGINE.report(c, Topic.YEAR, SCHOOL, y, null, true);
        assertTrue(yr.sanming().merged().contains(new Sanming.Merged("SMTH-TP-SY-Y06", "YHZP-DY-FUYIN-049")));
        assertEquals(yr.summary().level(), yr.yearInfo().trend().get(2).level());

        Report dec = ENGINE.report(c, Topic.DECADE, SCHOOL, null, 2, true);
        assertEquals(dec.summary().level(), dec.decadeInfo().trend().get(1).level());
        assertEquals(ENGINE.report(c, Topic.TIAO_HOU, SCHOOL, null), ENGINE.report(c, Topic.TIAO_HOU, SCHOOL, null, null, true));
    }

    @Test
    void zhuanwangAttachesOuterPatternName() {
        Chart c = chart("癸亥 乙卯 乙未 壬午");
        Report r = ENGINE.report(c, Topic.OVERALL, SCHOOL, null, null, true);
        Report.Conclusion z = find(r, "ZPZQ-47-ZHUANWANG-060");
        assertNotNull(z);
        assertEquals(List.of("曲直格"), z.attachedPatterns());
        assertNull(find(r, "SMTH-SP-QZ"));
        assertNull(find(ENGINE.report(c, Topic.OVERALL, SCHOOL, null), "ZPZQ-47-ZHUANWANG-060").attachedPatterns());
    }
}
