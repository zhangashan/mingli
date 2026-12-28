package com.foresight.engine.qiongtong;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.exception.ErrorCode;
import com.foresight.exception.RuleLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class TiaoHouLoaderTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final QtRuleSet SET = TiaoHouEngine.standalone().ruleSet();

    @Test
    void loadsFullLibrary() {
        assertEquals("1.0.0", SET.version());
        assertEquals(120, SET.cells().size());
        assertEquals(808, SET.rules().size());
        assertEquals(1166, SET.citationCount());
        assertEquals(808, SET.rules().stream().map(QtRuleSet.Rule::id).distinct().count());
        int i = 0;
        for (String g : QtTables.GAN) for (String m : QtTables.MONTHS) {
            QtRuleSet.Cell c = SET.cells().get(i++);
            assertEquals(g, c.dayStem());
            assertEquals(m, c.monthBranch());
            assertFalse(c.primaryStems().isEmpty());
            assertFalse(c.citations().isEmpty());
            assertTrue(c.natalRules().size() + c.luckRules().size() >= 3);
            c.citations().forEach(x -> assertEquals(QtLoader.BOOK, x.book()));
        }
        for (QtRuleSet.Rule r : SET.rules()) {
            assertFalse(r.citations().isEmpty(), r.id());
            assertFalse(r.textTemplate().isBlank(), r.id());
            assertFalse(r.plainTextTemplate().isBlank(), r.id());
        }
        assertEquals(32, SET.rules().stream().filter(r -> r.category() == QtCategory.luck_guidance).count());
    }

    static Path copy(Path dir) throws Exception {
        Path src = Paths.get(TiaoHouLoaderTest.class.getResource("/rules/qiongtong").toURI());
        try (Stream<Path> s = Files.walk(src)) {
            for (Path p : s.toList()) {
                Path t = dir.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t); else Files.copy(p, t);
            }
        }
        return dir;
    }

    static void edit(Path dir, String file, Consumer<JsonNode> f) throws Exception {
        Path p = dir.resolve(file);
        JsonNode n = OM.readTree(p.toFile());
        f.accept(n);
        OM.writeValue(p.toFile(), n);
    }

    static String fails(Path dir) {
        RuleLoadException e = assertThrows(RuleLoadException.class, () -> new QtLoader(dir.toUri().toString()).load());
        assertEquals(ErrorCode.RULE_LOAD, e.error());
        return e.getMessage();
    }

    static ObjectNode first(JsonNode n) { return (ObjectNode) n.get(0); }

    @Test
    void copiedLibraryLoads(@TempDir Path dir) throws Exception {
        assertEquals(808, new QtLoader(copy(dir).toUri().toString()).load().rules().size());
    }

    @Test
    void missingRuleCitationsFailFast(@TempDir Path dir) throws Exception {
        edit(copy(dir), "rules/01-jia.json", n -> first(n).remove("citations"));
        String m = fails(dir);
        assertTrue(m.contains("QT-JIA-01-01") && m.contains("citations"), m);
    }

    @Test
    void missingMatrixCitationsFailFast(@TempDir Path dir) throws Exception {
        edit(copy(dir), "tiao-hou-matrix.json", n -> ((ObjectNode) n.get("entries").get(0)).putArray("citations"));
        assertTrue(fails(dir).contains("citations"));
    }

    @Test
    void alteredQuoteFailsFast(@TempDir Path dir) throws Exception {
        edit(copy(dir), "rules/02-yi.json", n -> ((ObjectNode) n.get(0).get("citations").get(0)).put("quote", "并不存在的原文"));
        assertTrue(fails(dir).contains("逐字"));
    }

    @Test
    void unknownConditionFailsFast(@TempDir Path dir) throws Exception {
        edit(copy(dir), "rules/03-bing.json", n -> ((ObjectNode) n.get(0).get("when")).putArray("shenSha").add("x"));
        assertTrue(fails(dir).contains("未知条件字段"));
    }

    @Test
    void missingCellFailsFast(@TempDir Path dir) throws Exception {
        edit(copy(dir), "tiao-hou-matrix.json", n -> ((ArrayNode) n.get("entries")).remove(0));
        assertTrue(fails(dir).contains("总表缺少"));
    }

    @Test
    void countMismatchAndBadLevelFailFast(@TempDir Path dir) throws Exception {
        edit(copy(dir), "rules/04-ding.json", n -> first(n).put("level", "大吉"));
        assertTrue(fails(dir).contains("level"));
        edit(dir, "rules/04-ding.json", n -> ((ArrayNode) n).remove(0));
        assertTrue(fails(dir).contains("计数"));
    }

    @Test
    void malformedJsonFailsFast(@TempDir Path dir) throws Exception {
        Files.writeString(copy(dir).resolve("rules/05-wu.json"), "[{");
        assertTrue(fails(dir).contains("05-wu.json"));
    }
}
