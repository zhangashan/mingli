package com.foresight.engine.xiaoliuren;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.XiaoLiuRen.*;
import com.foresight.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class XiaoLiuRenEngineTest {
    static final XlrRules RULES = new XlrRules();
    static final XiaoLiuRenEngine E = new XiaoLiuRenEngine(RULES);
    static final ObjectMapper OM = new ObjectMapper();

    static DivineResult run(Map<String, Object> m) { return E.divine(OM.convertValue(m, DivineRequest.class)); }

    static int b(String z) { return XlrRules.BRANCHES.indexOf(z) + 1; }

    static Map<String, Object> lunar(int month, int day, String hour) {
        return Map.of("calendarType", "LUNAR", "lunarMonth", month, "lunarDay", day, "hourBranch", b(hour));
    }

    static Map<String, Object> req(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    static DivineResult time(int day, String hour, String topic, String gender) {
        return run(req("mode", "TIME", "topic", topic, "gender", gender, "moment", lunar(1, day, hour)));
    }

    static Cell cell(DivineResult r, String palace) { return r.cells().get(XlrRules.PALACES.indexOf(palace)); }

    static String row(Cell c) { return c.god() + " " + c.star() + " " + c.branch() + " " + c.relative(); }

    @Test
    void countingWrapsAround() {
        assertEquals(0, XlrChart.count(0, 1));
        assertEquals(5, XlrChart.count(0, 6));
        assertEquals(0, XlrChart.count(0, 7));
        assertEquals(5, XlrChart.count(0, 30));
        assertEquals(3, XlrChart.countBack(4, 8));
        assertEquals(4, XlrChart.countBack(4, 7));
    }

    @ParameterizedTest
    @CsvSource({
            "5,辰,小吉,速喜", "6,戌,空亡,赤口", "28,巳,赤口,速喜", "18,卯,空亡,速喜", "11,申,小吉,大安",
            "20,午,留连,留连", "8,申,留连,赤口", "1,子,大安,大安", "30,亥,空亡,小吉", "7,子,大安,大安"})
    void timeCastingMatchesBook(int day, String hour, String d, String h) {
        DivineResult r = time(day, hour, "GENERAL", "MALE");
        assertEquals(d, r.steps().get(0).palace());
        assertEquals(h, r.steps().get(1).palace());
    }

    @Test
    void fullChartMatchesBookExample() {
        DivineResult r = time(28, "巳", "GENERAL", "MALE");
        assertEquals("青龙 水星 卯 父母", row(cell(r, "留连")));
        assertEquals("朱雀 天空 巳 自身", row(cell(r, "速喜")));
        assertEquals("腾蛇 木星 未 兄弟", row(cell(r, "赤口")));
        assertEquals("勾陈 金星 丑 子孙", row(cell(r, "大安")));
        assertEquals("玄武 土星 亥 官鬼", row(cell(r, "空亡")));
        assertEquals("白虎 火星 酉 妻财", row(cell(r, "小吉")));
        assertEquals("克", cell(r, "小吉").starRelation());
    }

    @Test
    void everyHourHasEachRelativeAndGodOnce() {
        for (String z : XlrRules.BRANCHES) {
            for (int d = 1; d <= 6; d++) {
                DivineResult r = time(d, z, "GENERAL", "MALE");
                assertEquals(6, r.cells().stream().map(Cell::relative).distinct().count());
                assertEquals(6, r.cells().stream().map(Cell::god).distinct().count());
                assertEquals("木星", r.cells().get(r.dayPalace()).star());
                assertEquals("天空", r.cells().get((r.dayPalace() + 5) % 6).star());
                assertEquals(z, r.cells().get(r.hourPalace()).branch());
            }
        }
    }

    @Test
    void solarDateConvertsToLunar() {
        DivineResult r = run(req("mode", "TIME", "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00")));
        assertEquals(6, r.moment().lunarMonth());
        assertEquals(9, r.moment().lunarDay());
        assertEquals("戌时", r.moment().hourName());
        assertEquals("速喜", r.steps().get(0).palace());
        assertEquals("大安", r.steps().get(1).palace());
    }

    @Test
    void currentTimeIsUsedWhenOmitted() {
        DivineResult r = run(req("mode", "TIME"));
        assertEquals(2, r.steps().size());
        assertNotNull(r.moment().solarDate());
    }

    @Test
    void numberCharAndDraw() {
        DivineResult n = run(req("mode", "NUMBER", "number", "98", "moment", lunar(1, 1, "辰")));
        assertEquals("留连", n.steps().get(0).palace());
        assertEquals("空亡", n.steps().get(1).palace());
        assertEquals("玄武 土星 子 妻财", row(cell(n, "赤口")));
        DivineResult six = run(req("mode", "NUMBER", "number", "12", "moment", lunar(1, 1, "子")));
        assertEquals("空亡", six.steps().get(0).palace());
        DivineResult c = run(req("mode", "CHAR", "character", "吉", "moment", lunar(1, 1, "巳")));
        assertEquals("空亡", c.steps().get(0).palace());
        assertEquals("小吉", c.steps().get(1).palace());
        DivineResult c2 = run(req("mode", "CHAR", "character", "道", "strokes", 16, "moment", lunar(1, 1, "酉")));
        assertEquals("赤口", c2.steps().get(0).palace());
        assertEquals("大安", c2.steps().get(1).palace());
        DivineResult d = run(req("mode", "DRAW", "drawBranch", b("丑"), "moment", lunar(1, 15, "子")));
        assertEquals("速喜", d.steps().get(0).palace());
        assertEquals("赤口", d.steps().get(1).palace());
    }

    @Test
    void taijiShift() {
        DivineResult r = run(req("mode", "TIME", "taiji", "官鬼", "moment", lunar(8, 6, "巳")));
        assertEquals("父母", cell(r, "大安").relative());
        assertEquals("自身", cell(r, "留连").relative());
    }

    @Test
    void directionsFollowBook() {
        DivineResult r = time(8, "申", "LUCKY_DIRECTION", "MALE");
        assertEquals("北", cell(r, "赤口").direction());
        assertEquals("东", cell(r, "小吉").direction());
        assertEquals("东", cell(r, "空亡").direction());
        assertEquals("南", cell(r, "大安").direction());
        assertEquals("西", cell(r, "留连").direction());
        assertEquals("西", cell(r, "速喜").direction());
        DivineResult f = time(16, "辰", "LUCKY_DIRECTION", "MALE");
        assertEquals("东北", cell(f, "速喜").fineDirection());
        assertEquals("东南", cell(f, "赤口").fineDirection());
        assertEquals("西南", cell(f, "空亡").fineDirection());
        assertEquals("西北", cell(f, "大安").fineDirection());
        assertEquals("宜往西北方", f.summary().verdict());
    }

    static String fact(DivineResult r, String label) {
        return r.summary().facts().stream().filter(x -> x.label().equals(label)).findFirst().orElseThrow().value();
    }

    @Test
    void topicSpecifics() {
        assertEquals("女", run(req("mode", "TIME", "topic", "GENDER", "gender", "FEMALE", "subject", "父母", "moment", lunar(5, 20, "午"))).summary().verdict());
        assertEquals("第6日", run(req("mode", "TIME", "topic", "TIMING", "subject", "官鬼", "moment", lunar(8, 8, "申"))).summary().verdict());
        assertEquals("阴天", time(4, "申", "WEATHER", "MALE").summary().verdict());
        assertEquals("官鬼", time(7, "午", "MARRIAGE", "FEMALE").summary().yongShen());
        assertEquals("妻财", time(7, "午", "MARRIAGE", "MALE").summary().yongShen());
        assertEquals("小吉", time(7, "午", "TRAVEL", "MALE").summary().yongShenPalace());
        assertTrue(fact(time(2, "未", "MISSING", "MALE"), "走失方向").startsWith("西"));
        assertEquals("7分财", fact(time(18, "卯", "WEALTH", "MALE"), "财量参考"));
    }

    @Test
    void allTopicsProduceCitedConclusions() {
        Meta meta = E.meta();
        assertEquals(31, meta.topics().size());
        for (TopicInfo t : meta.topics()) {
            if (t.special() != null) continue;
            for (int d = 1; d <= 6; d++) for (String z : List.of("子", "卯", "午", "酉")) for (String g : List.of("MALE", "FEMALE")) {
                DivineResult r = time(d, z, t.id(), g);
                assertNotNull(r.summary().text(), t.id());
                assertFalse(r.summary().plainText().isBlank(), t.id());
                for (Section s : r.sections()) for (Conclusion c : s.conclusions()) {
                    assertFalse(c.plainText().isBlank(), t.id());
                    assertFalse(c.citations().isEmpty(), t.id());
                    assertTrue(c.citations().get(0).source().startsWith("《小六壬马前课·"));
                }
            }
        }
    }

    @Test
    void fateCharts() {
        DivineResult m = run(req("mode", "FATE", "gender", "MALE", "birth", lunar(11, 8, "戌")));
        assertEquals(List.of("小吉", "空亡", "赤口"), m.steps().stream().map(Step::palace).toList());
        Cell l = cell(m, "留连");
        assertEquals(List.of("兄弟", "贵人", "母亲"), List.of(l.starRole(), l.branchRole(), l.palaceRole()));
        Cell x = cell(m, "小吉");
        assertNull(x.starRole());
        assertEquals("妻妾", x.branchRole());
        assertEquals("正财", x.palaceRole());
        assertNull(cell(m, "空亡").palaceRole());
        assertEquals("小人", cell(m, "空亡").branchRole());

        DivineResult f = run(req("mode", "FATE", "gender", "FEMALE", "birth", lunar(8, 22, "卯")));
        assertEquals("夫君", cell(f, "小吉").branchRole());
        assertEquals("小人", cell(f, "大安").branchRole());
        assertEquals("朋友", cell(f, "赤口").branchRole());

        DivineResult k = run(req("mode", "FATE", "gender", "MALE", "birth", lunar(9, 3, "寅")));
        assertEquals("朋友", cell(k, "留连").branchRole());
        assertEquals("妻妾", cell(k, "小吉").branchRole());

        DivineResult dec = run(req("mode", "FATE", "gender", "MALE", "fateScope", "DECADE", "age", 20, "birth", lunar(11, 8, "戌")));
        assertEquals("空亡", dec.cells().get(dec.selfPalace()).palace());
        assertEquals("木星", cell(dec, "赤口").star());
        assertEquals("父亲", cell(dec, "留连").starRole());

        DivineResult yr = run(req("mode", "FATE", "gender", "MALE", "fateScope", "YEAR", "age", 22,
                "birth", Map.of("calendarType", "LUNAR", "lunarYear", 1983, "lunarMonth", 11, "lunarDay", 8, "hourBranch", b("戌"))));
        Cell y = cell(yr, "留连");
        assertEquals("酉", y.branch());
        assertEquals(List.of("父亲", "自身", "正职"), List.of(y.starRole(), y.branchRole(), y.palaceRole()));

        DivineResult mo = run(req("mode", "FATE", "gender", "MALE", "fateScope", "MONTH", "age", 22, "yearBranch", b("酉"), "flowMonth", 4, "birth", lunar(11, 8, "戌")));
        Cell mc = cell(mo, "空亡");
        assertEquals("巳", mc.branch());
        assertEquals("偏职", mc.starRole());
        assertEquals("疾病", cell(mo, "赤口").branchRole());

        DivineResult ch = run(req("mode", "FATE", "gender", "MALE", "fateScope", "CHILD", "age", 5, "yearBranch", b("卯"), "birth", lunar(11, 8, "戌")));
        assertEquals("卯", cell(ch, "留连").branch());
    }

    @Test
    void specialTopics() {
        DivineResult p = run(req("mode", "TIME", "topic", "PREGNANCY", "birth", lunar(8, 22, "子"), "age", 20, "pregnancyMonth", 5));
        assertEquals(List.of("留连", "小吉", "空亡", "赤口"), p.steps().stream().map(Step::palace).toList());
        assertEquals("速喜", p.summary().yongShenPalace());
        assertEquals("男", p.summary().verdict());
        DivineResult n = run(req("mode", "TIME", "topic", "NAME", "name", "李小龙"));
        assertEquals(List.of("大安", "速喜", "大安"), n.steps().stream().map(Step::palace).toList());
        DivineResult c = run(req("mode", "TIME", "topic", "CODE", "code", "15114117548"));
        assertEquals("留连", c.steps().get(0).palace());
        DivineResult a = run(req("mode", "TIME", "topic", "AUSPICIOUS", "moment", lunar(1, 4, "子")));
        assertEquals("赤口", a.steps().get(1).palace());
        assertEquals("相冲", fact(a, "月日相冲"));
    }

    @Test
    void quickMethod() {
        DivineResult m = run(req("mode", "QUICK", "gender", "MALE", "birth", lunar(9, 3, "子"), "moment", lunar(9, 2, "午"), "topic", "婚姻"));
        assertEquals(List.of("速喜", "小吉", "大安", "留连", "留连"), m.steps().stream().map(Step::palace).toList());
        DivineResult f = run(req("mode", "QUICK", "gender", "FEMALE", "birth", lunar(8, 8, "子"), "moment", lunar(6, 8, "巳")));
        assertEquals(List.of("赤口", "速喜", "赤口", "速喜", "赤口"), f.steps().stream().map(Step::palace).toList());
        assertTrue(f.reverse());
    }

    @Test
    void validation() {
        assertThrows(ApiException.class, () -> run(req()));
        assertThrows(ApiException.class, () -> run(req("mode", "NUMBER", "number", "0")));
        assertThrows(ApiException.class, () -> run(req("mode", "NUMBER", "number", "abc")));
        assertThrows(ApiException.class, () -> run(req("mode", "DRAW")));
        assertThrows(ApiException.class, () -> run(req("mode", "TIME", "topic", "NOPE")));
        assertThrows(ApiException.class, () -> run(req("mode", "TIME", "topic", "MARRIAGE")));
        assertThrows(ApiException.class, () -> run(req("mode", "FATE", "gender", "MALE")));
        assertThrows(ApiException.class, () -> run(req("mode", "TIME", "moment", Map.of("calendarType", "LUNAR", "lunarMonth", 13, "lunarDay", 1))));
        assertThrows(ApiException.class, () -> run(req("mode", "TIME", "moment", Map.of("calendarType", "SOLAR", "solarDate", "2026-02-30"))));
    }
}
