package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.dto.Liuyao.*;
import com.foresight.engine.liuyao.Condition.Tri3;
import com.foresight.engine.liuyao.LiuyaoRuleSet.Rule;
import com.foresight.engine.liuyao.LiuyaoRuleSet.Side;
import com.foresight.exception.RuleLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static com.foresight.engine.liuyao.LiuyaoEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

class LiuyaoBatch3Test {
    static final Path ROOT = Path.of("src/main/resources/rules/liuyao");
    static final Map<String, Integer> EVALUABLE = Map.of("coreB3", 125, "xiangB3", 64, "topicsB3", 150, "classicsB3D1", 138, "classicsB3D2", 201);

    static List<Rule> b3() { return SET.rules.stream().filter(r -> r.x() != null).toList(); }
    static Rule rule(String id) { return SET.rules.stream().filter(r -> r.id().equals("LY-B3" + id)).findFirst().orElseThrow(); }
    static List<Condition.Leaf> leaves(Rule r) { return r.when() instanceof Condition.Batch c ? c.leaves() : List.of(); }
    static boolean uses(Rule r, String f) { return leaves(r).stream().anyMatch(l -> l.field().equals(f)); }
    static List<List<Conclusion>> parts(Sections s) {
        return List.of(s.wangshuai(), s.dongbian(), s.topicReadings(), s.yingqi(), s.advanced(), s.xiangInsights(), s.alternatives());
    }

    static Analysis an(int[] v, int m, int day, String topic, int target, Analysis.Ask ask) {
        return new Analysis(new Board(SET, v, m, day % 10, day % 12), new Analysis.Ctx(topic, target, false, false, null, null, 3, false, ask));
    }

    static List<Analysis> sample(int n, Analysis.Ask ask) {
        Random rnd = new Random(11);
        List<Analysis> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int[] v = new int[6];
            for (int k = 0; k < 6; k++) v[k] = 6 + rnd.nextInt(4);
            out.add(an(v, rnd.nextInt(12), rnd.nextInt(60), i % 2 == 0 ? "wealth" : "lost_item", i % 5, ask));
        }
        return out;
    }

    @Test
    void counts() throws Exception {
        Version v = E.version();
        assertEquals(1879, v.citationCount());
        assertEquals(78, v.documentCount());
        int sum = 0;
        for (var e : EVALUABLE.entrySet()) {
            JsonNode d = OM.readTree(ROOT.resolve("rules/" + LiuyaoLoader.MODULES.get(e.getKey()).getKey()).toFile());
            int declared = 0, i = 0;
            List<Rule> loaded = SET.rules.stream().filter(r -> r.module().equals(e.getKey())).toList();
            for (JsonNode r : d.get("rules")) {
                if (com.foresight.output.ContentRedline.of("liuyao").registered().containsKey(r.get("id").asText())) { if (r.get("evaluable").asBoolean()) declared++; continue; }
                Rule x = loaded.get(i++);
                assertEquals(r.get("sourceQuote").asText(), x.quote());
                assertEquals(r.get("text").asText(), x.text());
                if (r.get("evaluable").asBoolean()) {
                    declared++;
                    if (x.when() == null) assertEquals(LiuyaoEngine.FILLER, x.order(), x.id());
                } else assertNull(x.when(), x.id());
            }
            assertEquals(e.getValue(), declared, e.getKey());
            ModuleStat st = v.moduleStats().get(e.getKey());
            assertEquals(st.total(), st.evaluable() + st.reference());
            sum += st.total();
        }
        assertEquals(1060, sum);
        assertEquals(11, E.reference().conflicts().size());
    }

    @Test
    void allNewFieldsComputed() throws Exception {
        JsonNode nf = OM.readTree(ROOT.resolve("rules/batch3/core_b3.json").toFile()).at("/meta/newFields");
        assertEquals(64, nf.size());
        Set<String> seen = new HashSet<>();
        for (Analysis a : sample(300, new Analysis.Ask(5, List.of(), "月", true, "近期"))) {
            Ext x = a.ext();
            seen.addAll(x.g.keySet());
            x.lines.values().forEach(f -> seen.addAll(f.keySet()));
            x.changed.values().forEach(f -> seen.addAll(f.keySet()));
        }
        for (JsonNode f : nf) assertTrue(seen.contains(f.asText()), f.asText());
    }

    @Test
    void anyMatch() {
        List<Rule> any = b3().stream().filter(r -> r.when() instanceof Condition.Batch c && c.any()).toList();
        assertEquals(4, any.size());
        var c = (Condition.Batch) rule("A-072").when();
        assertEquals(Tri3.TRUE, c.eval(Map.of("isDayHe", false, "isDayChong", false, "isMonthHe", false, "isYuepo", true)));
        assertEquals(Tri3.FALSE, c.eval(Map.of("isDayHe", false, "isDayChong", false, "isMonthHe", false, "isYuepo", false)));
    }

    @Test
    void changedSideOnly() {
        List<Rule> side = b3().stream().filter(r -> r.x().changed()).toList();
        assertEquals(6, side.size());
        for (Analysis a : sample(60, Analysis.Ask.NONE)) for (Rule r : side) {
            var c = (Condition.Batch) r.when();
            assertNull(c.match(a.ext(), false));
            for (Map<String, Object> f : a.ext().lines.values()) {
                for (String k : Condition.CHANGED_ONLY) assertFalse(f.containsKey(k));
                assertNotEquals(Tri3.TRUE, c.eval(f));
            }
            if (a.b.c != null) {
                var fake = rule("A-074").when().match(a);
                assertEquals(6 - a.b.moves.size(), fake == null ? 0 : fake.size());
            } else assertNull(c.match(a));
        }
        var neg = new Condition.Batch(true, false, false, Condition.Scan.WIDE, List.of(new Condition.Leaf("isTrueBian", "ne", true)), new String[]{"isTrueBian"}, false);
        assertEquals(Tri3.UNKNOWN, neg.eval(Map.of()));
    }

    @Test
    void askDependentFields() {
        List<Rule> dep = b3().stream().filter(r -> Stream.of("dominantValue", "isMajorMatter", "horizon", "sizhiBianhuai").anyMatch(f -> uses(r, f))).toList();
        assertTrue(dep.size() > 10);
        for (Analysis a : sample(150, Analysis.Ask.NONE)) for (Rule r : dep) assertNull(r.when().match(a), r.id());
        DivineResult r = go("method", "MANUAL", "hexagramKey", "乾为天", "dominantValue", "日", "isMajorMatter", true, "horizon", "一年以上");
        assertEquals("日", r.context().dominantValue());
        assertTrue(ids(r.sections().alternatives()).containsAll(List.of("LY-B3A-106", "LY-B3A-121")));
        assertEquals(List.of("一年以上", "远期"), Ext.horizons("一年以上"));
        bad("method", "TIME", "dominantValue", "X");
        bad("method", "TIME", "horizon", "很久");
        bad("method", "TIME", "subscene", "不存在");
    }

    @Test
    void stepAndTimingExtensions() {
        assertTrue(rule("A-085").timing().contains("冲来合之支"));
        assertTrue(rule("A-086").timing().contains("月内"));
        assertTrue(b3().stream().flatMap(r -> leaves(r).stream()).anyMatch(l -> "回头合".equals(l.value())));
        assertTrue(sample(200, Analysis.Ask.NONE).stream().anyMatch(a -> "泄神".equals(a.ext().g.get("shiRole")) && !a.g.containsKey("shiRole")));
        assertTrue(sample(100, Analysis.Ask.NONE).stream().flatMap(a -> a.ext().lines.values().stream()).anyMatch(f -> ((List<?>) f.get("relations")).contains("回头合")));
    }

    @Test
    void subscene() {
        assertEquals(List.of("天时占"), go("method", "TIME").context().subscenes());
        assertEquals("TOPIC", go("method", "TIME").context().subsceneSource());
        assertEquals(List.of("纠纷调解", "托人办事"), go("method", "TIME", "topic", "cooperation").context().subscenes());
        assertTrue(ids(go("method", "TIME").sections().xiangInsights()).contains("LY-B3B-111"));
        DivineResult q = go("method", "TIME", "question", "朋友的消息是真假");
        assertEquals("QUESTION", q.context().subsceneSource());
        assertEquals(List.of("辨别消息", "等候消息"), q.context().subscenes());
        DivineResult none = go("method", "TIME", "question", "此事如何");
        assertEquals("NONE", none.context().subsceneSource());
        assertFalse(ids(none.sections().xiangInsights()).contains("LY-B3B-111"));
        DivineResult own = go("method", "TIME", "topic", "cooperation", "question", "此事如何", "subscene", "纠纷调解");
        assertEquals("REQUEST", own.context().subsceneSource());
        assertEquals(List.of("行人"), go("method", "TIME", "topic", "travel", "yongshenOverride", "兄弟").context().subscenes());
        assertTrue(E.topics().get(0).subscenes().contains("天时占"));
    }

    @Test
    void triggerMapping() {
        TriggerMapping t = E.version().triggerMapping();
        assertEquals(122, t.rules());
        assertEquals(122, t.mapped());
        assertEquals(0, t.degraded());
        assertEquals(182, t.exactOccurrences());
        assertEquals(66, t.recombinedOccurrences());
        assertEquals(122, b3().stream().filter(r -> r.when() instanceof Condition.Mapped).count());
    }

    private static Path mirror(Path dir) throws Exception {
        Path src = ROOT.toAbsolutePath();
        Files.copy(src.resolve("engine-map.json"), dir.resolve("engine-map.json"));
        Files.createSymbolicLink(dir.resolve("sources"), src.resolve("sources"));
        try (var ds = Files.list(src.resolve("rules"))) {
            for (Path d : ds.toList()) {
                Path to = Files.createDirectories(dir.resolve("rules").resolve(d.getFileName()));
                try (var fs = Files.list(d)) { for (Path f : fs.toList()) Files.createSymbolicLink(to.resolve(f.getFileName()), f); }
            }
        }
        return dir;
    }

    @Test
    void unmappableDegrades(@TempDir Path dir) throws Exception {
        mirror(dir);
        ObjectNode map = (ObjectNode) OM.readTree(dir.resolve("engine-map.json").toFile());
        ((ObjectNode) map.get("triggers")).put("LY-B3D2-019", "noSuchFlag");
        OM.writeValue(dir.resolve("engine-map.json").toFile(), map);
        LiuyaoRuleSet s = new LiuyaoLoader(dir.toUri().toString()).load();
        assertEquals(1, s.mapping.degraded());
        assertEquals("noSuchFlag", s.mapping.degradedReasons().get("LY-B3D2-019"));
        assertTrue(ids(s.reference.methodNotes()).contains("LY-B3D2-019"));
    }

    @Test
    void wrongPageRejected(@TempDir Path dir) throws Exception {
        mirror(dir);
        Path p = dir.resolve("rules/batch3/classics_d1.json");
        ObjectNode n = (ObjectNode) OM.readTree(p.toFile());
        Files.delete(p);
        ObjectNode r = (ObjectNode) n.at("/rules/0");
        r.put("page", n.at("/rules/50/page").asInt());
        OM.writeValue(p.toFile(), n);
        var e = assertThrows(RuleLoadException.class, () -> new LiuyaoLoader(dir.toUri().toString()).load());
        assertTrue(e.getMessage().contains("找不到"), e.getMessage());
    }

    @Test
    void pageFormats() {
        PagedSource p = new PagedSource("一行\n第二 行\n【第3页】\n甲 乙\n丙【第4页】丁戊");
        assertTrue(p.contains(PagedSource.loc(OM.valueToTree(3)), "甲乙丙", false));
        assertTrue(p.contains(PagedSource.loc(OM.valueToTree("3-4")), "丁戊……甲乙", false));
        assertTrue(p.contains(PagedSource.loc(OM.valueToTree("L1-2")), "一行第二行", false));
        assertFalse(p.contains(PagedSource.loc(OM.valueToTree(4)), "甲乙", false));
        assertTrue(p.contains(PagedSource.loc(OM.valueToTree(3)), "甲□丙", true));
        assertFalse(p.contains(PagedSource.loc(OM.valueToTree(3)), "甲□丙", false));
        assertNull(PagedSource.loc(OM.valueToTree("9-3")));
        assertNull(PagedSource.loc(OM.valueToTree("x")));
        assertTrue(b3().stream().anyMatch(r -> r.x().pageType().equals("LINE")));
        assertTrue(b3().stream().anyMatch(r -> r.x().pageType().equals("PDF") && r.x().page().contains("-")));
    }

    @Test
    void provenance() {
        Conclusion c = mainRules(go("method", "TIME").sections()).stream().filter(x -> x.ruleId().equals("LY-B3B-111")).findFirst().orElseThrow();
        assertFalse(c.ocr());
        assertNull(c.ocrNotice());
        assertNull(c.quote());
        assertEquals("据扫描本识别，个别字或有讹误", rule("B-111").x().ocrNotice());
        assertEquals("图解周易预测学：六爻占断真的很容易", rule("B-111").x().book());
        assertEquals("不知名著作", c.book());
        assertEquals("《不知名著作》", c.source());
        assertEquals("PDF", c.pageType());
        assertEquals("MAIN", c.boardSide());
        Conclusion d = rule("D2-019").view(List.of());
        assertEquals("卜筮全书", d.book());
        assertEquals("PDF", d.pageType());
        assertNotNull(d.chapter());
        assertTrue(d.ocr());
        assertEquals("据扫描本识别，个别字或有讹误", d.ocrNotice());
        assertEquals(rule("D2-019").quote(), d.quote());
    }

    @Test
    void schoolsStaySeparate() {
        long lv = 0;
        for (Rule r : b3()) {
            if (r.x().relation().equals("alternative") || !r.x().conflicts().isEmpty()) assertEquals(Side.OTHER, r.side(), r.id());
            if ("吕文艺".equals(r.x().lineage())) {
                lv++;
                assertEquals(Side.OTHER, r.side(), r.id());
                for (var l : leaves(r)) assertFalse(Ext.STRENGTH_FIELDS.contains(l.field()), r.id());
            }
        }
        assertEquals(55, lv);
        for (Analysis a : sample(30, new Analysis.Ask(2, List.of(), "日", true, "远期"))) {
            Sections s = E.sections(a, a);
            for (Conclusion c : mainRules(s)) {
                assertNotEquals("alternative", c.relation());
                assertNotEquals("吕文艺", SET.rules.stream().filter(r -> r.id().equals(c.ruleId())).findFirst().map(r -> r.x() == null ? "" : r.x().lineage()).orElse(""));
                assertNull(c.conflicts());
            }
            parts(s).forEach(l -> assertTrue(l.size() <= 24));
        }
    }

    @Test
    void rankingOrder() {
        Map<String, Rule> by = new HashMap<>();
        SET.rules.forEach(r -> by.put(r.id(), r));
        Comparator<Rule> cmp = LiuyaoEngine.ranking(Side.STANDARD);
        assertTrue(cmp.compare(rule("D2-019"), rule("A-100")) < 0);
        int checked = 0;
        for (Analysis a : sample(30, Analysis.Ask.NONE)) {
            List<Conclusion> w = E.sections(a, a).wangshuai();
            for (int i = 1; i < w.size(); i++) { assertTrue(cmp.compare(by.get(w.get(i - 1).ruleId()), by.get(w.get(i).ruleId())) <= 0); checked++; }
        }
        assertTrue(checked > 0);
    }

    @Test
    void broadCoverage() {
        Random rnd = new Random(5);
        Set<String> qs = new TreeSet<>(List.of("何时")), hit = new HashSet<>();
        for (Rule r : b3()) if (r.when() instanceof Condition.Mapped m) m.clauses().forEach(c -> { if (c.get(0).startsWith("q:")) qs.add(c.get(0).substring(2)); });
        List<String> topics = List.copyOf(SET.topics.keySet());
        String[] dom = {"年", "月", "日", "时"}, hz = {"一日内", "一日至一月", "一月至一年", "一年以上"};
        List<Rule> rs = b3().stream().filter(r -> r.when() != null).toList();
        for (int i = 0; i < 2400; i++) {
            String t = topics.get(i % 12);
            int[] v = new int[6];
            for (int k = 0; k < 6; k++) v[k] = 6 + rnd.nextInt(4);
            int di = rnd.nextInt(60);
            boolean ov = rnd.nextBoolean();
            var ask = new Analysis.Ask(rnd.nextInt(12), ov ? SET.subscenes.of(t) : List.of(), dom[rnd.nextInt(4)], true, hz[rnd.nextInt(4)]);
            Analysis a = new Analysis(new Board(SET, v, rnd.nextInt(12), di % 10, di % 12), new Analysis.Ctx(t, ov ? rnd.nextInt(7) - 2
                    : LiuyaoEngine.defaultTarget(t, SET.topics.get(t).defaultYongshenText(), "M"), ov, i % 5 == 0, null, String.join(" ", qs), rnd.nextInt(12), false, ask));
            for (Rule r : rs) if ((r.topic() == null || r.topic().equals(t)) && r.when().match(a) != null) hit.add(r.id());
        }
        assertTrue(hit.size() > rs.size() * 0.9, hit.size() + "/" + rs.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"COIN", "AUTO", "TIME", "NUMBER", "MANUAL"})
    void matrix(String method) {
        for (TopicInfo t : E.topics()) for (School s : School.values()) {
            Map<String, Object> q = switch (method) {
                case "COIN" -> m("coins", cv(9, 7, 6, 8, 9, 7));
                case "NUMBER" -> m("num1", 12, "num2", 7);
                case "MANUAL" -> m("hexagramKey", "天地否", "movingLines", List.of(2, 4));
                default -> m();
            };
            q.putAll(m("method", method, "topic", t.code(), "school", s.name()));
            for (String sub : t.subscenes().isEmpty() ? List.of("") : List.of("", t.subscenes().get(0))) {
                if (!sub.isEmpty()) q.putAll(m("subscene", sub, "dominantValue", "月", "isMajorMatter", false, "horizon", "数日"));
                DivineResult r = E.divine(OM.convertValue(q, DivineRequest.class), NOW);
                assertEquals(s, r.school());
                parts(r.sections()).forEach(l -> assertTrue(l.size() <= 24));
                assertFalse(r.sections().xiangInsights().isEmpty());
            }
        }
    }
}
