package com.foresight.engine.meihua;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.dto.Meihua;
import com.foresight.dto.Meihua.*;
import com.foresight.engine.meihua.MeihuaCaster.Board;
import com.foresight.engine.meihua.MeihuaRuleSet.*;
import com.foresight.engine.xiaoliuren.XlrRules;
import com.foresight.exception.ApiException;
import com.foresight.exception.RuleLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class MeihuaEngineTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final MeihuaRuleSet SET = new MeihuaLoader(MeihuaLoader.DEFAULT_LOCATION).load();
    static final MeihuaEngine E = new MeihuaEngine(SET, new XlrRules());
    static final LocalDateTime NOW = LocalDateTime.of(2024, 3, 15, 16, 0); // 甲辰年二月初六申时

    static Map<String, Object> req(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
    static DivineResult go(Map<String, Object> m) { return E.divine(OM.convertValue(m, DivineRequest.class), NOW); }
    static DivineResult go(Object... kv) { return go(req(kv)); }
    static DivineResult manual(int u, int l, int mv, Object... kv) {
        Map<String, Object> m = req(kv);
        m.putAll(req("method", "MANUAL", "upperTrigram", u, "lowerTrigram", l, "movingLine", mv));
        return go(m);
    }
    static List<String> ids(List<Conclusion> l) { return l.stream().map(Conclusion::ruleId).toList(); }
    static void bad(Object... kv) { assertThrows(ApiException.class, () -> go(kv)); }
    static void shape(DivineResult r, int u, int l, int mv) {
        assertEquals(u + "-" + l, r.chart().benGua().key());
        assertEquals(mv, r.chart().movingLine());
    }

    // ---------------------------------------------------------------- loading

    @Test
    void loadsAllResources() {
        Version v = E.version();
        assertEquals("meihua-1.1.0", v.ruleSetVersion());
        assertEquals(8, v.trigramCount());
        assertEquals(64, v.hexagramCount());
        assertEquals(401, v.ruleCount());
        assertEquals(857, v.citationCount());
        assertEquals(new ModuleCounts(84, 260, 57), v.modules());
        assertEquals(19, E.topics().size());
        assertEquals(Meihua.Topic.GENERAL, E.topics().get(0).code());
        assertEquals(List.of(Meihua.Topic.TIAN_SHI), E.topics().stream().filter(TopicInfo::ignoreTiYong).map(TopicInfo::code).toList());
        for (MeihuaRule r : SET.practice) {
            assertEquals(1, r.view().citations().size());
            assertFalse(r.view().citations().get(0).quote().isBlank(), r.id());
            assertFalse(r.view().citations().get(0).chapter().isBlank(), r.id());
        }
    }

    private String tamper(Path dir, String file, java.util.function.Consumer<ObjectNode> edit) throws Exception {
        Path src = Path.of("src/main/resources/rules/meihua");
        try (Stream<Path> w = Files.walk(src)) {
            for (Path p : w.filter(Files::isRegularFile).toList()) {
                Path t = dir.resolve(src.relativize(p));
                Files.createDirectories(t.getParent());
                Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Path f = dir.resolve("rules/" + file);
        ObjectNode n = (ObjectNode) OM.readTree(f.toFile());
        edit.accept(n);
        OM.writeValue(f.toFile(), n);
        return assertThrows(RuleLoadException.class, () -> new MeihuaLoader(dir.toUri().toString()).load()).getMessage();
    }

    @Test
    void loaderRejectsBrokenLibrary(@TempDir Path dir) throws Exception {
        assertTrue(tamper(dir, "dict/trigrams_8.json", n -> ((ArrayNode) n.get("trigrams")).remove(0)).contains("八卦"));
        assertTrue(tamper(dir, "dict/hexagrams_64.json", n -> ((ObjectNode) n.get("hexagrams")).remove("1-1")).contains("64"));
        assertTrue(tamper(dir, "core/ti_yong_rules.json", n -> ((ArrayNode) n.get("rules")).remove(3)).contains("84"));
        assertTrue(tamper(dir, "core/topics_18.json", n -> ((ArrayNode) n.get("rules")).remove(3)).contains("260"));
        assertTrue(tamper(dir, "practice/yingqi_and_waiying.json", n -> ((ArrayNode) n.get("rules")).remove(3)).contains("57"));
        assertTrue(tamper(dir, "core/ti_yong_rules.json", n -> ((ObjectNode) n.at("/rules/0")).putArray("citations")).contains("引文"));
        assertTrue(tamper(dir, "core/ti_yong_rules.json", n -> ((ObjectNode) n.at("/rules/0")).remove("plainText")).contains("plainText"));
        assertTrue(tamper(dir, "core/ti_yong_rules.json", n -> ((ObjectNode) n.at("/rules/0/citations/0")).put("quote", "查无此句")).contains("不符"));
        assertTrue(tamper(dir, "core/topics_18.json", n -> ((ObjectNode) n.at("/rules/0/when/all/0")).put("path", "nope.x")).contains("nope.x"));
        Files.writeString(dir.resolve("rules/core/casting_methods.json"), "{");
        assertThrows(RuleLoadException.class, () -> new MeihuaLoader(dir.toUri().toString()).load());
    }

    // ---------------------------------------------------------------- classical cases

    static Stream<JsonNode> examples() { return SET.examples.stream(); }

    @SuppressWarnings("unchecked")
    @ParameterizedTest(name = "{index}")
    @MethodSource("examples")
    void classicalCase(JsonNode ex) {
        String id = ex.get("id").asText();
        JsonNode in = ex.get("inputs"), x = ex.get("expected");
        String method = ex.get("methodId").asText();
        var c = E.caster.cast(method, OM.convertValue(in, Map.class));
        Board b = c.board();
        assertEquals(x.get("upperSum").asLong(), c.upperSum(), id);
        assertEquals(x.get("lowerSum").asLong(), c.lowerSum(), id);
        assertEquals(x.get("movingSum").asLong(), c.movingSum(), id);
        assertAll(id,
                () -> assertEquals(x.get("upper").asText(), b.upper().code()),
                () -> assertEquals(x.get("lower").asText(), b.lower().code()),
                () -> assertEquals(x.get("movingLine").asInt(), b.movingLine()),
                () -> assertEquals(x.get("ben").asText(), SET.hexagram(b.upper(), b.lower()).fullName()),
                () -> assertEquals(x.get("huUpper").asText(), b.huUpper().code()),
                () -> assertEquals(x.get("huLower").asText(), b.huLower().code()),
                () -> assertEquals(x.get("bian").asText(), SET.hexagram(b.bianUpper(), b.bianLower()).fullName()),
                () -> assertEquals(x.get("ti").asText(), b.ti().code()),
                () -> assertEquals(x.get("yong").asText(), b.yong().code()),
                () -> assertEquals(x.get("bianTrigram").asText(), b.bianGua().code()),
                () -> assertEquals(x.get("relation").asText(), SET.relation(b.ti(), b.yong())));

        // 再经对外入口回放：能直接表达的用原起卦法，其余用手动排卦核对卦面。
        int hour = in.path("hourNum").asInt();
        Map<String, Object> r = switch (method) {
            case "cm_time_ymdh" -> req("method", "TIME", "lunarYear", in.get("yearNum").asInt(), "lunarMonth", in.get("monthNum").asInt(),
                    "lunarDay", in.get("dayNum").asInt(), "lunarHour", hour);
            case "cm_sound_two_groups" -> req("method", "NUMBER", "num1", in.get("n1").asInt(), "num2", in.get("n2").asInt(), "lunarHour", hour);
            case "cm_char_tones" -> req("method", "TEXT", "text", "今日动静如何");
            case "cm_char_strokes" -> req("method", "TEXT", "text", "西林", "strokes", List.of(7, 8));
            case "cm_houtian_duanfa", "cm_animal" -> req("method", "DIRECTION",
                    "objectTrigram", SET.byCode.get(in.get("objectTrigram").asText()).number(),
                    "direction", in.get("direction").asText(), "lunarHour", hour);
            default -> req("method", "MANUAL", "upperTrigram", b.upper().number(), "lowerTrigram", b.lower().number(), "movingLine", b.movingLine());
        };
        Chart ch = go(r).chart();
        assertEquals(x.get("ben").asText(), ch.benGua().fullName(), id);
        assertEquals(x.get("huUpper").asText(), ch.huGua().upperTrigram().code(), id);
        assertEquals(x.get("huLower").asText(), ch.huGua().lowerTrigram().code(), id);
        assertEquals(x.get("bian").asText(), ch.bianGua().fullName(), id);
        assertEquals(x.get("movingLine").asInt(), ch.movingLine(), id);
        assertEquals(x.get("ti").asText(), ch.tiTrigram().code(), id);
        assertEquals(x.get("yong").asText(), ch.yongTrigram().code(), id);
        assertEquals(x.get("relation").asText(), ch.tiYongRelation().code(), id);
    }

    @Test
    void allFourteenCasesPresent() { assertEquals(14, SET.examples.size()); }

    // ---------------------------------------------------------------- derivation

    @Test
    void derivesEveryBoard() {
        for (int u = 1; u <= 8; u++) for (int l = 1; l <= 8; l++) for (int m = 1; m <= 6; m++) {
            Board b = E.caster.board(u, l, m);
            String ben = SET.gua(l).binary() + SET.gua(u).binary();
            String bian = b.bianLower().binary() + b.bianUpper().binary();
            for (int i = 0; i < 6; i++) assertEquals(i == m - 1, ben.charAt(i) != bian.charAt(i));
            boolean ex = u == l && (u == 1 || u == 8);
            assertEquals(ex, b.huFromBian());
            String base = ex ? bian : ben;
            assertEquals(base.substring(1, 4), b.huLower().binary());
            assertEquals(base.substring(2, 5), b.huUpper().binary());
            assertEquals(m <= 3 ? "LOWER" : "UPPER", b.yongPosition());
            assertEquals(m <= 3 ? "UPPER" : "LOWER", b.tiPosition());
            assertEquals(m <= 3 ? b.huUpper() : b.huLower(), b.huTi());
        }
    }

    // ---------------------------------------------------------------- time

    @Test
    void timeDefaultsToGivenNow() {
        DivineResult r = go("method", "TIME");
        assertEquals("2024-03-15T16:00:00+08:00", r.castTime());
        LunarInfo l = r.lunarInfo();
        assertEquals(List.of(5, 2, 6, 9), List.of(l.yearNum(), l.monthNum(), l.dayNum(), l.hourNum()));
        assertEquals("甲辰", l.yearGanZhi());
        assertEquals("卯", r.chart().monthSeason().branch());
        shape(r, 5, 6, 4); // 13 -> 5, 22 -> 6, 4
        assertEquals(r, go("method", "TIME", "datetime", "2024-03-15T16:00"));
        assertEquals(r, go("method", "TIME", "datetime", "2024-03-15 08:00:00Z"));
        assertEquals(SET.version(), E.divine(OM.convertValue(req("method", "TIME"), DivineRequest.class)).ruleSetVersion());
    }

    @Test
    void lunarInputAndConventions() {
        shape(go("method", "TIME", "lunarYear", 2024, "lunarMonth", 2, "lunarDay", 6, "lunarHour", "申"), 5, 6, 4);
        shape(go("method", "TIME", "lunarYear", 2024, "lunarMonth", 2, "lunarDay", 6, "hourBranch", 9), 5, 6, 4);
        LunarInfo late = go("method", "TIME", "datetime", "2024-03-15T23:30").lunarInfo();
        assertEquals(7, late.dayNum());
        assertEquals(1, late.hourNum());
        LunarInfo leap = go("method", "TIME", "lunarYear", 2023, "lunarMonth", 2, "lunarDay", 1, "lunarHour", 1, "lunarLeapMonth", true).lunarInfo();
        assertTrue(leap.leap());
        assertEquals(2, leap.monthNum());
        bad("method", "TIME", "datetime", "yesterday");
        bad("method", "TIME", "datetime", "1800-01-01T00:00");
        bad("method", "TIME", "lunarYear", 2024, "lunarMonth", 2);
        bad("method", "TIME", "lunarYear", 2024, "lunarMonth", 2, "lunarDay", 1, "lunarHour", 1, "lunarLeapMonth", true);
        bad("method", "TIME", "datetime", "2024-03-15T16:00", "lunarYear", 2024);
    }

    // ---------------------------------------------------------------- other methods

    @Test
    void numbers() {
        shape(go("method", "NUMBER", "num1", 3), 3, 1, 6);
        shape(go("method", "NUMBER", "num1", 16, "num2", 7), 8, 7, 2);
        shape(go("method", "NUMBER", "num1", 9, "num2", 10, "num3", 12), 1, 2, 6);
        bad("method", "NUMBER");
        bad("method", "NUMBER", "num1", 0);
        bad("method", "NUMBER", "num1", 1, "num3", 2);
    }

    @Test
    void text() {
        shape(go("method", "TEXT", "text", "林"), 4, 4, 2);
        shape(go("method", "TEXT", "text", "林", "leftStrokes", 3, "rightStrokes", 5), 3, 5, 2);
        shape(go("method", "TEXT", "text", "西林"), 6, 8, 2);
        shape(go("method", "TEXT", "text", "西林寺"), 6, 6, 2); // 6, 14, 20
        assertEquals("cm_char_tones", go("method", "TEXT", "text", "今日动静如何？").casting().methodId());
        assertEquals("地风升", go("method", "TEXT", "text", "今日動靜如何").chart().benGua().fullName());
        shape(go("method", "TEXT", "text", "一二三四五六七八九十百"), 5, 6, 5);
        bad("method", "TEXT", "text", "abc");
        bad("method", "TEXT", "text", "一");
        bad("method", "TEXT", "text", "，。");
        bad("method", "TEXT", "text", "梅".repeat(21));
        bad("method", "TEXT", "text", "梅花", "strokes", List.of(1));
    }

    @Test
    void directionAndManual() {
        Map<String, Integer> dirs = Map.of("NW", 1, "W", 2, "S", 3, "E", 4, "SE", 5, "N", 6, "NE", 7, "SW", 8);
        dirs.forEach((d, n) -> shape(go("method", "DIRECTION", "objectTrigram", 1, "direction", d), 1, n, (1 + n + 9 - 1) % 6 + 1));
        shape(go("method", "DIRECTION", "objectTrigram", "QIAN", "direction", "东南", "lunarHour", 4), 1, 5, 4);
        Chart c = manual(2, 3, 1).chart();
        assertTrue(manual(1, 1, 1).chart().huFromBian());
        assertEquals("用克体", c.tiYongRelation().label());
        assertEquals("CAUTION", c.tiYongRelation().level());
        bad("method", "DIRECTION", "objectTrigram", 1, "direction", "UP");
        bad("method", "MANUAL", "upperTrigram", 9, "lowerTrigram", 1, "movingLine", 1);
        bad("method", "MANUAL", "upperTrigram", 1, "lowerTrigram", 1);
    }

    // ---------------------------------------------------------------- rules

    @Test
    void tiYongRules() {
        DivineResult r = manual(2, 3, 1, "monthBranch", "午");
        List<String> t = ids(r.sections().tiYong());
        assertEquals("ty_relation_yong_ke_ti", t.get(0));
        assertTrue(t.containsAll(List.of("ty_evo_stages", "ty_season_summer_shuai", "ty_str_weak_controlled", "MH-TY-001")), t.toString());
        MonthSeason s = r.chart().monthSeason();
        assertEquals(List.of("午", "FIRE", "SI", "死", "SHUAI"), List.of(s.branch(), s.element(), s.tiState(), s.tiStateName(), s.tiStrength()));
        assertEquals("XIANG", manual(2, 3, 1, "monthBranch", 5).chart().monthSeason().tiState());
        assertEquals("DUI", r.trigramInsights().ti().code());
        assertEquals("LI", r.trigramInsights().yong().code());
        assertTrue(r.sections().topicReadings().isEmpty());
    }

    @Test
    void conditions() throws Exception {
        Set<String> p = Set.of("a", "b");
        Map<String, Object> f = Map.of("a", 2, "l", List.of("X"));
        assertTrue(MeihuaCondition.parse(OM.readTree("{\"all\":[{\"path\":\"a\",\"op\":\"gte\",\"value\":2},{\"not\":{\"path\":\"a\",\"op\":\"in\",\"value\":[3]}}]}"), p).test(f));
        assertFalse(MeihuaCondition.parse(OM.readTree("{\"path\":\"b\",\"op\":\"ne\",\"value\":1}"), p).test(f));
        assertFalse(MeihuaCondition.parse(OM.readTree("{\"path\":\"b\",\"op\":\"notIn\",\"value\":[1]}"), p).test(f));
        assertTrue(MeihuaCondition.parse(OM.readTree("{\"path\":\"a\",\"op\":\"exists\"}"), p).test(f));
        assertTrue(MeihuaCondition.parse(OM.readTree("{\"path\":\"l\",\"op\":\"contains\",\"value\":\"X\"}"), Set.of("l")).test(f));
    }

    @Test
    void everyChartOnlyRuleIsReachable() {
        // 扫描 384 卦 × 五个令月：不依赖可选上下文的规则都应至少命中一次。
        Set<String> hit = new HashSet<>();
        List<MeihuaRule> all = new ArrayList<>(SET.tiYong);
        all.addAll(SET.topics);
        for (int u = 1; u <= 8; u++) for (int l = 1; l <= 8; l++) for (int m = 1; m <= 6; m++)
            for (String z : List.of("寅", "辰", "午", "申", "子")) {
                Map<String, Object> f = MeihuaFeatures.of(SET, E.caster.board(u, l, m), z);
                assertTrue(MeihuaFeatures.PATHS.containsAll(f.keySet()));
                for (MeihuaRule r : all) if (!hit.contains(r.id()) && r.when().test(f)) hit.add(r.id());
            }
        for (MeihuaRule r : all) {
            Set<String> ps = new HashSet<>();
            r.when().collectPaths(ps);
            if (ps.stream().noneMatch(x -> x.startsWith("context."))) assertTrue(hit.contains(r.id()), r.id());
        }
    }

    @Test
    void topicRules() {
        for (Meihua.Topic t : Meihua.Topic.values()) {
            if (t == Meihua.Topic.GENERAL || t == Meihua.Topic.TIAN_SHI) continue;
            DivineResult r = manual(2, 3, 1, "topic", t.name());
            assertEquals(t.title, r.topicTitle());
            assertEquals("YONG_KE_TI", r.chart().tiYongRelation().code());
            assertEquals(1, r.sections().topicReadings().stream().filter(c -> c.category().equals("ti_yong_relation")).count(), t.name());
            Set<String> own = new HashSet<>(SET.byTopic.get(t).stream().map(MeihuaRule::id).toList());
            assertTrue(own.containsAll(ids(r.sections().topicReadings())));
            assertFalse(r.sections().tiYong().isEmpty());
        }
        assertEquals(Meihua.Topic.QIU_CAI, manual(1, 2, 3, "topic", "WEALTH").topic());
    }

    @Test
    void weatherIgnoresTiYong() {
        DivineResult r = go("method", "NUMBER", "num1", 3, "num2", 3, "num3", 2, "topic", "TIAN_SHI",
                "monthBranch", "寅", "waiyingColor", "RED", "waiyingDirection", "S");
        assertTrue(r.chart().ignoreTiYong());
        assertTrue(r.sections().tiYong().isEmpty());
        assertTrue(ids(r.sections().topicReadings()).contains("tp_weather_li_clear"));
        assertTrue(r.sections().topicReadings().stream().allMatch(c -> c.category().equals("weather_pattern")));
        List<String> rest = new ArrayList<>(ids(r.sections().yingqi()));
        rest.addAll(ids(r.sections().waiying()));
        assertFalse(rest.contains("MH-YQ-001"));
        assertFalse(rest.contains("MH-WY-012"));
        for (MeihuaRule rule : SET.byTopic.get(Meihua.Topic.TIAN_SHI)) {
            Set<String> ps = new HashSet<>();
            rule.when().collectPaths(ps);
            assertTrue(ps.stream().allMatch(MeihuaFeatures::neutral), rule.id());
        }
    }

    @Test
    void yingqiRules() {
        List<String> walk = ids(go("method", "TIME", "waiyingState", "行").sections().yingqi());
        assertTrue(walk.containsAll(List.of("MH-YQ-001", "MH-YQ-003", "MH-YQ-018")));
        assertFalse(walk.contains("MH-YQ-004"));
        List<String> sit = ids(go("method", "DIRECTION", "objectTrigram", 1, "direction", "S", "waiyingState", "SITTING").sections().yingqi());
        assertTrue(sit.containsAll(List.of("MH-YQ-002", "MH-YQ-004", "MH-YQ-015")));
        DivineResult stand = manual(1, 4, 2, "waiyingState", "立", "topic", "XING_REN");
        assertTrue(ids(stand.sections().yingqi()).containsAll(List.of("MH-YQ-005", "MH-YQ-016")));
        assertTrue(ids(stand.sections().tiYong()).contains("ty_pace_stand"));
        assertTrue(ids(manual(1, 4, 2, "topic", "WU_SHE").sections().yingqi()).contains("MH-YQ-013"));
    }

    @Test
    void waiyingRules() {
        List<String> none = ids(manual(1, 4, 2).sections().waiying());
        assertFalse(none.contains("MH-WY-008"));
        // 体乾金
        DivineResult r = manual(1, 4, 2, "waiyingColor", "红色", "waiyingDirection", "E", "waiyingState", "坐");
        assertTrue(ids(r.sections().waiying()).containsAll(List.of("MH-WY-001", "MH-WY-008", "MH-WY-012", "MH-WY-016", "MH-WY-021")));
        assertTrue(ids(r.sections().tiYong()).contains("ty_outer_control_form"));
        assertTrue(ids(manual(1, 4, 2, "waiyingColor", "YELLOW").sections().tiYong()).contains("ty_outer_support"));
        assertTrue(ids(manual(1, 4, 2, "waiyingDirection", "S").sections().tiYong()).contains("ty_dir_press"));
        DivineResult toward = manual(1, 4, 2, "waiyingDirection", "APPROACHING", "waiyingColor", "YELLOW");
        assertTrue(ids(toward.sections().waiying()).contains("MH-WY-018"));
        assertTrue(ids(toward.sections().tiYong()).contains("ty_facing_toward"));
        bad("method", "TIME", "waiyingColor", "PINK");
        bad("method", "TIME", "waiyingState", "FLY");
    }
}
