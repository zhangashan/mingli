package com.foresight.engine.meihua;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.dto.Cezi.*;
import com.foresight.dto.Citation;
import com.foresight.engine.xiaoliuren.XlrRules;
import com.foresight.exception.ApiException;
import com.foresight.exception.RuleLoadException;
import com.foresight.output.OutputRewriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class CeziEngineTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final MeihuaRuleSet MH = new MeihuaLoader(MeihuaLoader.DEFAULT_LOCATION).load();
    static final CeziRuleSet SET = CeziRuleSet.load(MeihuaLoader.DEFAULT_LOCATION);
    static final CeziEngine E = new CeziEngine(SET, MH, new XlrRules());
    static final LocalDateTime NOW = LocalDateTime.of(2024, 3, 15, 16, 0); // 卯月

    static Result go(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return E.divine(OM.convertValue(m, Request.class), NOW);
    }
    static Glyph glyph(String c) { return go("text", c).glyphs().get(0); }
    static List<String> ids(List<Entry> l) { return l.stream().map(e -> e.ruleId().substring(7)).toList(); }
    static List<String> trigrams(Glyph g) { return g.trigrams().stream().map(TrigramInfo::name).toList(); }
    static void bad(Object... kv) { assertThrows(ApiException.class, () -> go(kv)); }

    @Test
    void loadsAllRules() {
        Counts c = E.meta().counts();
        assertEquals(241, c.core()); assertEquals(179, c.coreEvaluable());
        assertEquals(308, c.dict());
        assertEquals(101, c.practice()); assertEquals(59, c.practiceEvaluable());
        assertEquals(650, SET.all.size());
        assertEquals(650, c.active() + c.withheld());
        assertEquals(650 - c.withheld(), SET.core.size() + SET.dict.size() + SET.practice.size());
        assertEquals("meihua-1.1.0", E.meta().ruleSetVersion());
        assertEquals("MEIHUA", E.meta().module());
        assertEquals(10, E.meta().topics().size());
        E.meta().topics().forEach(t -> assertTrue(t.ruleCount() > 0, t.code()));
    }

    @Test
    void activeRulesPassRedLinesAndKeepQuotes() {
        Stream.of(SET.core, SET.dict, SET.practice).flatMap(List::stream).forEach(r -> {
            assertNotEquals("测字星神", r.category());
            Entry e = r.view(null, null);
            Entry out = OutputRewriter.INSTANCE.typed(e);
            assertEquals(e, out, r.id());
            for (Citation c : out.citations()) {
                assertEquals("《梅花易数》（邵雍）", c.book());
                assertTrue(Set.of("卷四", "卷五").contains(c.volume()));
                if (r.category().equals("疾病")) { assertNull(c.quote(), r.id()); assertNotNull(c.note()); continue; }
                assertFalse(c.quote().isBlank());
                assertFalse(CeziRuleSet.RED_LINE.matcher(c.quote()).find(), r.id());
            }
        });
        for (String id : List.of("C-192", "C-199", "P-006", "P-014", "P-037", "P-040")) assertTrue(SET.withheld.containsKey("MH-REN-" + id));
    }

    private String tamper(Path dir, String file, Consumer<ObjectNode> edit) throws Exception {
        Path src = Path.of("src/main/resources/rules/meihua");
        for (String f : List.of(CeziRuleSet.CORE, CeziRuleSet.DICT, CeziRuleSet.PRACTICE, CeziRuleSet.CONFIG, CeziRuleSet.GLYPHS)) {
            Files.createDirectories(dir.resolve(f).getParent());
            Files.copy(src.resolve(f), dir.resolve(f), StandardCopyOption.REPLACE_EXISTING);
        }
        Path f = dir.resolve(file);
        ObjectNode n = (ObjectNode) OM.readTree(f.toFile());
        edit.accept(n);
        OM.writeValue(f.toFile(), n);
        return assertThrows(RuleLoadException.class, () -> CeziRuleSet.load(dir.toUri().toString())).getMessage();
    }

    @Test
    void loadsWithCrlf(@TempDir Path dir) throws Exception {
        Path src = Path.of("src/main/resources/rules/meihua");
        for (String f : List.of(CeziRuleSet.CORE, CeziRuleSet.DICT, CeziRuleSet.PRACTICE, CeziRuleSet.CONFIG, CeziRuleSet.GLYPHS)) {
            Files.createDirectories(dir.resolve(f).getParent());
            Files.writeString(dir.resolve(f), Files.readString(src.resolve(f)).replace("\r\n", "\n").replace("\n", "\r\n"));
        }
        CeziRuleSet s = CeziRuleSet.load(dir.toUri().toString());
        assertEquals(SET.all.keySet(), s.all.keySet());
        assertEquals(SET.withheld, s.withheld);
    }

    @Test
    void loaderValidates(@TempDir Path dir) throws Exception {
        String P = CeziRuleSet.PRACTICE, C = CeziRuleSet.CORE, D = CeziRuleSet.DICT;
        assertTrue(tamper(dir, P, n -> ((ObjectNode) n.at("/rules/1")).put("id", "MH-REN-P-001")).contains("重复"));
        assertTrue(tamper(dir, P, n -> ((ObjectNode) n.at("/rules/0")).put("page", 40)).contains("页码"));
        assertTrue(tamper(dir, C, n -> ((ObjectNode) n.at("/rules/0/citations/0")).put("page", 99)).contains("页码"));
        assertTrue(tamper(dir, D, n -> ((ObjectNode) n.at("/entries/0")).put("page", 80)).contains("页码"));
        assertTrue(tamper(dir, P, n -> ((ObjectNode) n.at("/rules/0")).put("source", "某书")).contains("出处"));
        for (String w : List.of("必死", "神煞", "克夫", "赌博", "六壬", "符咒"))
            assertTrue(tamper(dir, P, n -> ((ObjectNode) n.at("/rules/0")).put("quote", "此字" + w)).contains("红线"), w);
        assertTrue(tamper(dir, C, n -> ((ObjectNode) n.at("/rules/2/when/all/0")).put("path", "nope")).contains("nope"));
        assertTrue(tamper(dir, CeziRuleSet.CONFIG, n -> ((ObjectNode) n.at("/practiceMatch")).putObject("MH-REN-P-014").putArray("any").add("NEAT")).contains("不对外"));
    }

    @Test
    void dictionaryLookups() {
        assertEquals("WOOD", SET.ganzhiElement.get("甲"));
        assertEquals("EARTH", SET.ganzhiElement.get("辰"));
        assertEquals("亥", SET.changsheng.get("WOOD"));
        assertEquals("FIRE", SET.wangxiang.get("SPRING").data().at("/states/XIANG").asText());
        assertEquals("ZHUQUE", SET.spiritStart.get("丙").str("startSpirit"));
        assertEquals("FIRE", SET.byShape.get("TAPERED_TOP").str("element"));
        assertEquals("甲子旬", SET.days.get("癸酉").str("xun"));
        assertEquals("甲子", SET.najia.get("乾").data().at("/lines/0/ganzhi").asText());
        assertEquals("健", SET.nature.get("乾").str("nature"));
        assertEquals("MH-REN-D-030", SET.byGlyph.get("清").get(0).id());
        assertEquals("EARTH", SET.columns[0].str("element"));
        assertEquals("FIRE", SET.columns[3].str("element"));
    }

    @Test
    void glyphAnalysis() {
        Glyph g = glyph("清");
        assertEquals(11, g.strokes());
        assertEquals("水", g.radical());
        assertEquals("左右结构", g.structureName());
        assertEquals(List.of("氵", "青"), g.parts());
        assertEquals("WATER", g.element().element());
        assertEquals("休", g.element().stateName());
        assertEquals("坎", trigrams(g).get(0));
        assertEquals("离", g.numberTrigram().name());
        assertEquals(List.of("D-030"), ids(g.glyphReadings()));
        assertEquals(List.of("C-226", "P-050"), ids(go("text", "清").generalReadings()));

        Glyph d = glyph("东");
        assertEquals("東", d.classical());
        assertEquals(List.of("D-014"), ids(d.glyphReadings()));
        assertEquals("上下结构", glyph("安").structureName());
        assertEquals("ENCLOSED", glyph("国").structure());
        assertTrue(ids(go("text", "国").generalReadings()).containsAll(List.of("C-168", "P-071")));
        assertEquals("兑", trigrams(glyph("口")).get(0));
        assertTrue(trigrams(glyph("岩")).contains("艮"));
        assertTrue(trigrams(glyph("基")).contains("坤"));
        assertEquals("XUANWU", glyph("公").sixSpirits().get(0).code());
        assertEquals("ZHUQUE", glyph("文").sixSpirits().get(0).code());
        assertTrue(ids(glyph("陈").radicalImages()).contains("D-071"));
        assertTrue(ids(glyph("郑").radicalImages()).contains("D-064"));
        assertTrue(ids(go("text", "言", "datetime", "2024-03-15T12:00").generalReadings()).contains("C-235"));
    }

    @Test
    void chosenFeatures() {
        Result r = go("text", "立", "style", "NEAT", "shape", "SQUARE", "omens", List.of("MAGPIE", "RAIN"), "direction", "LEFT", "ownElement", "WATER");
        assertEquals("METAL", r.glyphs().get(0).element().element());
        assertTrue(ids(r.generalReadings()).containsAll(List.of("C-113", "C-013")));
        assertTrue(ids(r.waiying()).containsAll(List.of("C-005", "C-022", "C-142")));
        assertEquals(6, r.context().choices().size());
        assertNotEquals(CeziEngine.fingerprint(r), CeziEngine.fingerprint(go("text", "立")));
        assertEquals(CeziEngine.fingerprint(go("text", "立")), CeziEngine.fingerprint(go("text", "立", "topic", "WEALTH", "datetime", go("text", "立").castTime())));
    }

    @ParameterizedTest
    @CsvSource({
            "GENERAL, 喜, , , P-030",
            "GENERAL, 山, , , C-079",
            "GENERAL, 意, , , P-047",
            "PLANNING, 诚, , JOINED, P-016",
            "PLANNING, 谋, , SPACED, P-015",
            "WEALTH, 银, , , C-140",
            "WEALTH, 登, , , P-046",
            "WEALTH, 城, , , P-099",
            "WEALTH, 财, VIGOROUS, , P-033",
            "CAREER, 吉, , , P-048",
            "CAREER, 斐, , , P-048",
            "CAREER, 学, CURSIVE, , C-234",
            "CAREER, 名, NEAT, , P-035",
            "MARRIAGE, 合, , JOINED, P-001",
            "MARRIAGE, 缘, , SPACED, P-002",
            "MARRIAGE, 爱, BROKEN, , P-004",
            "HOUSEHOLD, 家, , JOINED, P-073",
            "HOUSEHOLD, 宅, CURSIVE, , P-073",
            "TRAVELER, 来, , , P-020",
            "TRAVELER, 信, , , P-020",
            "TRAVELER, 川, , , P-019",
            "LOST_ITEM, 失, , , P-022",
            "LOST_ITEM, 迭, , , P-022",
            "DISPUTE, 口, , , P-045",
            "DISPUTE, 林, , , P-061",
            "HEALTH, 炎, , , P-011",
            "HEALTH, 江, , , P-010",
            "HEALTH, 林, , , P-044",
            "HEALTH, 金, , , P-009",
            "HEALTH, 地, , , P-012"
    })
    void topicReadings(String topic, String ch, String style, String spacing, String expected) {
        Result r = go("text", ch, "topic", topic, "style", style, "spacing", spacing);
        List<Entry> l = topic.equals("GENERAL") ? r.generalReadings() : r.topicReadings();
        assertTrue(ids(l).contains(expected), () -> topic + " " + ch + " -> " + ids(l));
        assertFalse(r.methodNotes().isEmpty());
        assertFalse(r.references().isEmpty());
    }

    @Test
    void healthStaysOnWellbeing() {
        Result r = go("text", "星林炎", "topic", "HEALTH", "omens", List.of("MAGPIE"));
        assertTrue(r.notice().contains("就医"));
        assertTrue(r.generalReadings().isEmpty() && r.waiying().isEmpty());
        assertTrue(r.glyphs().stream().allMatch(g -> g.glyphReadings().isEmpty() && g.sixSpirits().isEmpty()));
        assertFalse(r.topicReadings().isEmpty());
        r.topicReadings().forEach(e -> assertTrue(e.plainText().contains("调"), e.plainText()));
    }

    @Test
    void multipleCharacters() {
        Result r = go("text", "清，林清", "style", "STEADY");
        assertEquals(2, r.glyphs().size());
        assertTrue(r.generalReadings().stream().anyMatch(e -> "林".equals(e.glyph())));
        assertEquals(1, ids(r.generalReadings()).stream().filter("C-107"::equals).count());
    }

    @Test
    void rejectsInvalidInput() {
        bad(); bad("text", "，"); bad("text", "a"); bad("text", "春夏秋冬");
        bad("text", "春", "topic", "X"); bad("text", "春", "style", "X"); bad("text", "春", "ownElement", "X");
        bad("text", "春", "omens", List.of("CLEAR", "RAIN"));
        bad("text", "春", "omens", List.of("MAGPIE", "FISH", "PEAR", "SEAL"));
        bad("text", "春", "datetime", "tomorrow");
    }

    @Test
    void everyCharacterCanBeRead() {
        for (int c = 0x4E00; c <= 0x9FFF; c++) {
            Result r = E.divine(new Request(String.valueOf((char) c), "GENERAL", null, null, null, null, null, null, null), NOW);
            Glyph g = r.glyphs().get(0);
            assertTrue(g.strokes() > 0 && !g.radical().isEmpty(), g.glyph());
        }
    }
}
