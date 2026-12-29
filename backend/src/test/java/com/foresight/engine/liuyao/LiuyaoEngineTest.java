package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.dto.Liuyao.*;
import com.foresight.engine.liuyao.Board.*;
import com.foresight.engine.liuyao.LiuyaoRuleSet.Rule;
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

import static com.foresight.engine.liuyao.Gz.*;
import static org.junit.jupiter.api.Assertions.*;

class LiuyaoEngineTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final LiuyaoRuleSet SET = new LiuyaoLoader(LiuyaoLoader.DEFAULT_LOCATION).load();
    static final LiuyaoEngine E = new LiuyaoEngine(SET);
    static final LocalDateTime NOW = LocalDateTime.of(2000, 1, 7, 12, 0); // 己卯年 丁丑月 甲子日 庚午时

    static Map<String, Object> m(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
    static DivineResult go(Object... kv) { return E.divine(OM.convertValue(m(kv), DivineRequest.class), NOW); }
    static DivineResult coins(int[] c, Object... kv) {
        Map<String, Object> r = m(kv);
        r.put("method", "COIN"); r.put("coins", c);
        return E.divine(OM.convertValue(r, DivineRequest.class), NOW);
    }
    static void bad(Object... kv) { assertThrows(ApiException.class, () -> go(kv)); }
    static int[] cv(int... v) { return v; }
    static List<String> ids(List<Conclusion> l) { return l.stream().map(Conclusion::ruleId).toList(); }
    static List<Conclusion> mainRules(Sections s) {
        return Stream.of(s.wangshuai(), s.dongbian(), s.topicReadings(), s.yingqi(), s.advanced(), s.xiangInsights()).flatMap(List::stream).toList();
    }

    // ---------------------------------------------------------------- spec samples

    static Map<String, Object> gua(Gua g) {
        if (g == null) return null;
        return m("id", g.id(), "name", g.fullName(), "binary", g.info().binary(), "upperTrigram", g.up().name(), "lowerTrigram", g.lo().name(),
                "palace", g.palace().name(), "palaceElement", wx(g.elem()), "palaceRole", g.roleName(), "shiPosition", g.shi(), "yingPosition", g.ying(),
                "isYouhun", g.youhun(), "isGuihun", g.guihun(), "isLiuChong", g.liuchong(), "isLiuHe", g.liuhe());
    }

    static JsonNode spec(Board b) {
        List<Object> yao = new ArrayList<>(), cy = new ArrayList<>(), ch = new ArrayList<>(), fu = new ArrayList<>();
        for (Line x : b.l)
            yao.add(m("position", x.pos, "value", x.value, "yinYang", x.yy, "isMoving", x.moving, "spirit", LIUSHEN.get(x.spirit),
                    "stem", gan(x.stem), "branch", zhi(x.b), "element", wx(x.e), "relative", x.qinName(), "shiying", x.shi ? "世" : x.ying ? "应" : null,
                    "monthState", STATES.get(x.mDelta), "isLinMonth", x.linM, "isLinDay", x.linD, "dayRelation", DELTA.get(x.dDelta),
                    "isDayHe", x.heD, "isDayChong", x.chongD, "dayStage", stage(x.e, b.d), "isXunkong", x.kong, "isYuepo", x.po,
                    "isAndong", x.andong, "isRipo", x.ripo));
        for (int p : b.moves) {
            Line x = b.at(p), t = x.to;
            cy.add(m("position", p, "stem", gan(t.stem), "branch", zhi(t.b), "element", wx(t.e), "relative", t.qinName(), "isXunkong", t.kong, "isYuepo", t.po));
            ch.add(m("position", p, "from", zhi(x.b), "to", zhi(t.b), "relations", x.rel));
        }
        for (Line f : b.fu)
            fu.add(m("position", f.pos, "stem", gan(f.stem), "branch", zhi(f.b), "element", wx(f.e), "relative", f.qinName(),
                    "feishen", m("branch", zhi(f.fei.b), "element", wx(f.fei.e), "relative", f.fei.qinName()), "relation", Board.FEIFU.get(delta(f.fei.e, f.e))));
        return OM.valueToTree(m("primary", gua(b.g), "changed", gua(b.c), "movingPositions", b.moves, "yao", yao, "changedYao", cy, "fushen", fu,
                "xunkong", List.of(zhi(b.k1), zhi(b.k2)), "xunkongPositions", b.where(x -> x.kong), "yuepoPositions", b.where(x -> x.po),
                "andongPositions", b.where(x -> x.andong), "ripoPositions", b.where(x -> x.ripo),
                "guashen", m("branch", zhi(b.guaShen), "positions", b.guaShenPos, "status", b.guaShenStatus()),
                "changes", ch, "movingActions", b.actions, "tombs", b.tombs, "sanhe", b.sanhe.stream().map(Group::view).toList(),
                "fanyinFuyin", b.yin, "chongheTransition", b.transition));
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> samples() {
        return SET.testCases.stream().map(t -> org.junit.jupiter.params.provider.Arguments.of(t.get("id").asText() + " " + t.get("title").asText(), t));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("samples")
    void zhuangguaSample(String name, JsonNode t) {
        int[] v = OM.convertValue(t.at("/input/yaoValues"), int[].class);
        Board b = E.board(v, t.at("/input/dateGanZhi/month").asText(), t.at("/input/dateGanZhi/day").asText());
        JsonNode got = spec(b), exp = t.get("expected");
        exp.fieldNames().forEachRemaining(k -> assertEquals(exp.get(k), got.get(k), name + " " + k));
        assertEquals(exp, got);
        for (String topic : SET.topics.keySet()) for (var s : School.values()) coins(v, "topic", topic, "school", s.name());
    }

    @Test
    void fushenTableForAllHexagrams() throws Exception {
        JsonNode tbl = OM.readTree(Path.of("src/main/resources/rules/liuyao/rules/core/zhuanggua_spec.json").toFile()).at("/fushenFeishen/byHexagram");
        for (Gua g : SET.ordered) {
            DivineResult r = go("method", "MANUAL", "hexagramKey", g.id());
            List<Object> got = new ArrayList<>();
            for (Yao y : r.benGua().yaos()) if (y.fushen() != null) got.add(List.of(y.position(), y.fushen().liuqin(), y.fushen().branch(), y.fushen().relation()));
            assertEquals(tbl.get(g.id()), OM.valueToTree(got), g.id());
        }
    }

    // ---------------------------------------------------------------- loading

    @Test
    void loadedCounts() {
        Version v = E.version();
        assertEquals("liuyao-1.1.0", v.ruleSetVersion());
        assertEquals(12, SET.testCases.size());
        assertEquals(64, v.hexagramCount());
        assertEquals(1745, v.ruleCount());
        assertEquals(List.of(174, 120, 36, 57, 141, 68, 85, 135, 137, 182, 254, 356), List.copyOf(v.modules().values()));
        assertEquals(1745, v.ruleQuoteCount());
        assertTrue(v.citationCount() > 1745);
        assertEquals(151, v.xiang().get("industries"));
        assertEquals(30, E.reference().liushenLiuqin().size());
        assertEquals(v.descriptiveRuleCount(), E.reference().methodNotes().size());
    }

    @Test
    void normalizesFormats() {
        assertEquals("第二批/六爻多重取象..txt", LiuyaoLoader.normalizeFile("六爻多重取象..txt"));
        assertEquals("《六爻详真》", LiuyaoLoader.title("第二批/《六爻详真》 ..txt"));
        assertEquals("《六爻正道2009张德》", LiuyaoLoader.title("第二批/六爻正道2009【2009书面文字版，133页】张德..txt"));
        assertEquals("《正宗六爻高层断解实例》", LiuyaoLoader.title("第一批/《正宗六爻高层断解实例》  .txt"));
        for (Rule r : SET.rules) {
            assertTrue(Set.of("GOOD", "FAIR", "MIXED", "CAUTION").contains(r.level()));
            assertTrue(r.source().startsWith("《") && r.source().endsWith("》"));
            if (r.module().equals("xiangSupplement")) {
                assertNotNull(r.descriptive());
                assertTrue(r.sourceFile().startsWith("第二批/"));
            }
        }
    }

    @Test
    void loaderRejectsBadQuote(@TempDir Path dir) throws Exception {
        Path src = Path.of("src/main/resources/rules/liuyao").toAbsolutePath();
        Files.copy(src.resolve("engine-map.json"), dir.resolve("engine-map.json"));
        Files.createSymbolicLink(dir.resolve("sources"), src.resolve("sources"));
        for (String d : List.of("core", "topics", "xiang", "batch2", "batch3")) {
            Files.createDirectories(dir.resolve("rules/" + d));
            try (var fs = Files.list(src.resolve("rules/" + d))) { for (Path f : fs.toList()) Files.createSymbolicLink(dir.resolve("rules/" + d).resolve(f.getFileName()), f); }
        }
        for (String f : List.of("batch3/core_b3.json", "batch2/xiang_supplement.json", "core/wangshuai_and_dongbian.json")) {
            Path p = dir.resolve("rules/" + f);
            ObjectNode n = (ObjectNode) OM.readTree(p.toFile());
            Files.delete(p);
            ((ObjectNode) n.at("/rules/3")).put("sourceQuote", "此句在原文中绝不存在之伪引");
            OM.writeValue(p.toFile(), n);
            var e = assertThrows(RuleLoadException.class, () -> new LiuyaoLoader(dir.toUri().toString()).load());
            assertTrue(e.getMessage().contains("找不到") && e.getMessage().contains(n.at("/rules/3/id").asText()), e.getMessage());
        }
    }

    // ---------------------------------------------------------------- casting

    @Test
    void calendar() {
        Ganzhi g = go("method", "TIME").ganzhi();
        assertEquals(List.of("己卯", "丁丑", "甲子", "庚午"), List.of(g.year(), g.month(), g.day(), g.hour()));
        assertEquals("丑", g.yueJian());
        assertEquals("甲子", g.riChen());
        assertEquals(List.of("戌", "亥"), g.xunKong());
        assertEquals(g, go("method", "TIME", "datetime", "2000-01-07T04:00:00Z").ganzhi());
        assertEquals("乙丑", go("method", "TIME", "datetime", "2000-01-07 23:30").ganzhi().day());
        // 2024 年立春 2月4日 16:27
        assertEquals("丑", go("method", "TIME", "datetime", "2024-02-04T16:00").ganzhi().yueJian());
        assertEquals("寅", go("method", "TIME", "datetime", "2024-02-04T17:00").ganzhi().yueJian());
    }

    @Test
    void fiveMethods() {
        DivineResult c = coins(cv(6, 7, 8, 9, 7, 8));
        assertEquals("010110", c.benGua().binary());
        assertEquals("110010", c.bianGua().binary());
        Set<Integer> seen = new TreeSet<>();
        for (int i = 0; i < 40; i++) {
            DivineResult a = go("method", "AUTO");
            assertEquals(6, a.coins().size());
            seen.addAll(a.coins());
            assertEquals(a.coins().stream().anyMatch(x -> x == 6 || x == 9), a.bianGua() != null);
        }
        assertEquals(Set.of(6, 7, 8, 9), seen);
        // 2024-03-15 16:00 甲辰年二月初六申时：5+2+6=13 → 巽5；+9=22 → 坎6、动爻4
        DivineResult t = go("method", "TIME", "datetime", "2024-03-15T16:00");
        assertEquals("5-6", t.benGua().key());
        assertEquals(List.of(4), t.patterns().movingLines());
        DivineResult n = go("method", "NUMBER", "num1", 9, "num2", 8, "num3", 12);
        assertEquals("1-8", n.benGua().key());
        assertEquals(List.of(6), n.patterns().movingLines());
        n = go("method", "NUMBER", "num1", 2, "num2", 3);
        assertEquals("2-3", n.benGua().key());
        assertEquals(List.of(6), n.patterns().movingLines());
        n = go("method", "NUMBER", "num1", 4);
        assertEquals("4-7", n.benGua().key());
        assertEquals(List.of(5), n.patterns().movingLines());
        for (String k : List.of("1-8", "天地否", "否", "否卦", "000111")) {
            DivineResult r = go("method", "MANUAL", "hexagramKey", k, "movingLines", List.of(1, 5, 6));
            assertEquals("震为雷", r.bianGua().fullName());
            assertEquals(cv(6, 8, 8, 7, 9, 9).length, r.coins().size());
            assertEquals(List.of(6, 8, 8, 7, 9, 9), r.coins());
            assertEquals("六合变六冲", r.patterns().chongheTransition());
        }
        assertNull(go("method", "MANUAL", "hexagramKey", "H01").bianGua());
    }

    @Test
    void invalid() {
        bad("method", "COIN");
        bad("method", "COIN", "coins", cv(7, 7, 7));
        bad("method", "COIN", "coins", cv(7, 7, 7, 7, 7, 5));
        bad("method", "NUMBER");
        bad("method", "NUMBER", "num1", 1, "num3", 2);
        bad("method", "MANUAL");
        bad("method", "MANUAL", "hexagramKey", "9-9");
        bad("method", "MANUAL", "hexagramKey", "H01", "movingLines", List.of(7));
        bad("method", "MANUAL", "hexagramKey", "H01", "movingLines", List.of(2, 2));
        bad("method", "TIME", "topic", "nope");
        bad("method", "TIME", "yongshenOverride", "朋友");
        bad("method", "TIME", "datetime", "bad");
        bad("method", "TIME", "question", "问".repeat(101));
    }

    // ---------------------------------------------------------------- flags

    @Test
    void kongPoAndAnDong() {
        // 丑月甲子日，乾为天：戌空，午受子冲且休 → 日破
        DivineResult r = go("method", "MANUAL", "hexagramKey", "乾为天");
        List<Yao> y = r.benGua().yaos();
        assertEquals("青龙", y.get(0).liushen());
        assertEquals("甲", y.get(0).najiaStem());
        assertEquals("帝旺", y.get(0).changsheng());
        assertTrue(y.get(5).isKong() && y.get(5).isShi());
        assertTrue(y.get(3).isRiPo() && !y.get(3).isAnDong());
        Board b = E.board(cv(7, 7, 7, 7, 7, 7), "午", "甲子");
        assertTrue(b.at(1).po);
        assertTrue(b.at(4).andong && !b.at(4).ripo);
        b = E.board(cv(7, 7, 7, 9, 7, 7), "卯", "甲子");
        assertFalse(b.at(4).andong || b.at(4).ripo);
        assertEquals(List.of("子", "丑"), List.of(zhi(E.board(cv(7, 7, 7, 7, 7, 7), "卯", "癸亥").k1), zhi(E.board(cv(7, 7, 7, 7, 7, 7), "卯", "癸亥").k2)));
        DivineResult u = go("method", "MANUAL", "hexagramKey", "火地晋");
        assertTrue(u.benGua().youhun() && !u.benGua().guihun());
        assertTrue(go("method", "MANUAL", "hexagramKey", "火天大有").benGua().guihun());
        assertEquals("双现", go("method", "MANUAL", "hexagramKey", "泽地萃").guaShen().status());
    }

    @Test
    void movingChanges() {
        DivineResult r = coins(cv(7, 7, 6, 7, 7, 9)); // 天泽履
        Yao y = r.benGua().yaos().get(2);
        assertTrue(y.isMoving());
        assertEquals("阴", y.yinYang());
        assertEquals("阳", y.changeTo().yinYang());
        assertEquals("辰", y.changeTo().branch());
        assertTrue(y.changeTo().relations().contains("化进神"));
        assertTrue(r.benGua().yaos().get(5).changeTo().relations().contains("化退神"));
        assertNull(r.benGua().yaos().get(0).changeTo());
        r = coins(cv(6, 8, 6, 8, 7, 7)); // 观 → 家人，变爻六亲仍依乾宫
        assertEquals("巽", r.bianGua().palace());
        assertEquals("妻财", r.bianGua().yaos().get(0).liuqin());
        assertTrue(r.bianGua().yaos().get(0).changedFrom() && !r.bianGua().yaos().get(0).isMoving());
        assertTrue(ids(r.sections().dongbian()).contains("LY_CORE_DB_014"));
    }

    @Test
    void fushenAsYongshen() {
        DivineResult r = go("method", "MANUAL", "hexagramKey", "天风姤", "topic", "WEALTH");
        Fushen f = r.benGua().yaos().get(1).fushen();
        assertEquals("妻财", f.liuqin());
        assertEquals("飞生伏", f.relation());
        assertTrue(r.yongshen().isFushen());
        assertEquals(2, r.yongshen().position());
        assertEquals("寅", r.yongshen().branch());
        assertTrue(ids(r.sections().topicReadings()).contains("LY-TOPIC-WEALTH-005"));
        assertTrue(ids(r.sections().yingqi()).contains("LY-YINGQI-021"));
    }

    // ---------------------------------------------------------------- yongshen & schools

    @Test
    void defaultYongshenPerTopic() {
        String[] exp = {"general 世爻", "wealth 妻财", "career 官鬼", "marriage 应爻", "housing 父母", "travel 世爻", "lost_item 妻财",
                "study 父母", "cooperation 应爻", "health 世爻", "auspicious_date 世爻", "annual 世爻"};
        assertEquals(12, E.topics().size());
        for (int i = 0; i < 12; i++) {
            String[] a = exp[i].split(" ");
            TopicInfo t = E.topics().get(i);
            assertEquals(a[0].toUpperCase(), t.code());
            assertEquals(a[1], t.defaultYongshen());
            DivineResult r = coins(cv(7, 9, 7, 7, 7, 7), "topic", t.code());
            Yongshen y = r.yongshen();
            assertEquals(a[1], y.target());
            if (a[1].equals("世爻")) assertEquals(r.benGua().shiYao(), y.position());
            else if (a[1].equals("应爻")) assertEquals(r.benGua().yingYao(), y.position());
            else assertEquals(a[1], r.benGua().yaos().get(y.position() - 1).liuqin());
            if (LIUQIN.contains(t.yuanshen())) {
                assertEquals(t.yuanshen(), y.yuanshen().liuqin());
                assertEquals(t.jishen(), y.jishen().liuqin());
                assertEquals(t.choushen(), y.choushen().liuqin());
            }
            assertEquals(t.title(), r.topicTitle());
        }
        assertEquals("妻财", go("method", "TIME", "topic", "marriage", "gender", "MALE").yongshen().liuqin());
        assertEquals("官鬼", go("method", "TIME", "topic", "marriage", "gender", "FEMALE").yongshen().liuqin());
        Yongshen o = go("method", "TIME", "topic", "WEALTH", "yongshenOverride", "ZISUN").yongshen();
        assertTrue(o.overridden());
        assertEquals("子孙", o.liuqin());
        assertEquals("兄弟", o.yuanshen().liuqin());
        assertEquals("父母", o.jishen().liuqin());
        assertEquals("官鬼", o.choushen().liuqin());
    }

    @Test
    void schoolAlternatives() {
        // 天风姤上爻戌土（父母）动，另一父母居初爻持世
        int[] c = cv(8, 7, 7, 7, 7, 9);
        DivineResult s = coins(c, "topic", "STUDY"), z = coins(c, "topic", "STUDY", "school", "ZHU_CHENBIN");
        assertEquals(School.STANDARD, s.school());
        assertEquals(6, s.yongshen().position());
        assertEquals(1, z.yongshen().position());
        assertTrue(ids(s.sections().alternatives()).contains("LY-B2A-001"));
        assertTrue(ids(s.sections().advanced()).contains("LY-ADV-002"));
        assertTrue(ids(z.sections().advanced()).contains("LY-B2A-001"));
        assertTrue(ids(z.sections().alternatives()).contains("LY-ADV-002"));
        assertTrue(mainRules(s.sections()).stream().noneMatch(x -> x.school().equals("ZHU_CHENBIN") || x.school().equals("OTHER")));
        assertTrue(mainRules(z.sections()).stream().noneMatch(x -> x.school().equals("STANDARD") || x.school().equals("OTHER")));
        assertEquals("advanced", s.sections().alternatives().stream().filter(x -> x.ruleId().equals("LY-B2A-001")).findFirst().get().section());
    }

    @Test
    void ruleCoverageSweep() {
        Random rnd = new Random(7);
        Set<String> hit = new HashSet<>();
        List<String> topics = List.copyOf(SET.topics.keySet());
        for (int i = 0; i < 400; i++) {
            int[] v = new int[6];
            boolean quiet = (i / 12) % 4 == 1;
            for (int k = 0; k < 6; k++) v[k] = quiet ? 7 + rnd.nextInt(2) : 6 + rnd.nextInt(4);
            int di = rnd.nextInt(60);
            Board b = new Board(SET, v, rnd.nextInt(12), di % 10, di % 12);
            String t = topics.get(i % 12);
            boolean ov = (i / 12) % 3 == 0;
            int target = ov ? rnd.nextInt(5) : LiuyaoEngine.defaultTarget(t, SET.topics.get(t).defaultYongshenText(), "M");
            for (boolean z : new boolean[]{false, true}) {
                Analysis a = new Analysis(b, new Analysis.Ctx(t, target, ov, z, null, "跳槽求职", rnd.nextInt(12), false));
                for (Rule r : SET.rules) if (r.when() != null && (r.topic() == null || r.topic().equals(t)) && r.when().match(a) != null) hit.add(r.id());
            }
        }
        assertTrue(hit.size() > 300, "hit " + hit.size());
    }
}
