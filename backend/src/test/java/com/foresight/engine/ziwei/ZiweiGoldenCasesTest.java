package com.foresight.engine.ziwei;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import com.foresight.dto.Ziwei.*;
import com.nlf.calendar.Lunar;
import com.nlf.calendar.LunarMonth;
import com.nlf.calendar.Solar;
import com.nlf.calendar.util.LunarUtil;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.function.Executable;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;

import static com.foresight.engine.ziwei.ZiweiTables.*;
import static org.junit.jupiter.api.Assertions.*;

/** 以 docs/ziwei/verification/golden-cases.json 的副本校验排盘引擎。 */
class ZiweiGoldenCasesTest {
    private static final ObjectMapper OM = new ObjectMapper();
    private static final int TARGET_YEAR = 2026;
    /** 仅供参考脚本记录、不由排盘接口输出的字段。 */
    private static final Set<String> REFERENCE_ONLY = Set.of("ziweiDerivation", "calendarCrossCheck", "notes");
    /** 固定宫位的杂曜；位置同时参与 starBranches 精确比较。 */
    private static final Map<String, String> FIXED_MISC = Map.of("天伤", "交友宫", "天使", "疾厄宫");

    private final ZiweiChartEngine engine = new ZiweiChartEngine();

    private static JsonNode fixture() throws Exception {
        try (InputStream in = ZiweiGoldenCasesTest.class.getResourceAsStream("/ziwei/golden-cases.json")) {
            assertNotNull(in, "缺少 /ziwei/golden-cases.json");
            return OM.readTree(in);
        }
    }

    @Test
    void fixtureContainsAllCasesAndVariants() throws Exception {
        JsonNode root = fixture();
        JsonNode cases = root.path("cases");
        assertTrue(cases.isArray());
        int caseCount = cases.size();
        int variants = 0;
        Set<String> ids = new HashSet<>();
        for (JsonNode c : cases) {
            String id = c.path("id").asText();
            assertFalse(id.isBlank(), "用例缺少 id");
            assertTrue(ids.add(id), "重复用例: " + id);
            assertTrue(c.path("input").isObject(), id + " 缺少 input");
            assertTrue(c.path("expected").path("starBranches").has("天伤"), id + " 缺少天伤");
            assertTrue(c.path("expected").path("starBranches").has("天使"), id + " 缺少天使");
            variants += c.path("variants").size();
        }
        // 允许后续增量添加用例，但不得删除现有覆盖范围。
        assertTrue(caseCount >= 36, "标准用例少于 36 个: " + caseCount);
        assertTrue(variants >= 23, "切换口径用例少于 23 组: " + variants);
        assertEquals(root.path("coverage").path("count").asInt(), caseCount, "coverage.count 与用例数不一致");
        for (JsonNode c : cases) {
            if (c.hasNonNull("equivalentSolarCase")) {
                assertTrue(ids.contains(c.get("equivalentSolarCase").asText()), c.path("id").asText() + " 对应的公历用例不存在");
            }
        }
    }

    @TestFactory
    Stream<DynamicTest> goldenCases() throws Exception {
        JsonNode cases = fixture().path("cases");
        List<DynamicTest> tests = new ArrayList<>();
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode c : cases) byId.put(c.path("id").asText(), c);
        for (JsonNode c : cases) {
            String id = c.path("id").asText();
            tests.add(DynamicTest.dynamicTest(id + " default " + c.path("title").asText(), () -> {
                Birth birth = OM.treeToValue(c.get("input"), Birth.class);
                ChartResult chart = engine.calculate(birth, options(c, null));
                verify(chart, c.get("expected"), id + " default");

                // 不传口径时，引擎默认值也应与标准用例一致（仅固定目标流年）。
                ChartResult defaults = engine.calculate(birth,
                        new Options(null, null, null, null, null, TARGET_YEAR, null));
                assertEquals(chart, defaults, id + " 引擎默认口径");
                verifyEquivalentSolar(chart, c, byId.get(c.path("equivalentSolarCase").asText()), null, id + " default");
            }));
            for (JsonNode v : c.path("variants")) {
                String label = id + " " + v.get("options");
                tests.add(DynamicTest.dynamicTest(label, () -> {
                    ChartResult chart = engine.calculate(OM.treeToValue(c.get("input"), Birth.class), options(c, v));
                    verify(chart, v.get("expected"), label);
                    verifyEquivalentSolar(chart, c, byId.get(c.path("equivalentSolarCase").asText()), v, label);
                }));
            }
        }
        return tests.stream();
    }

    private void verifyEquivalentSolar(ChartResult chart, JsonNode c, JsonNode solarCase, JsonNode v, String label) throws Exception {
        if (!c.hasNonNull("equivalentSolarCase")) return;
        assertNotNull(solarCase, label + " 对应的公历用例不存在");
        Birth solar = OM.treeToValue(solarCase.get("input"), Birth.class);
        assertEquals(engine.calculate(solar, options(c, v)), chart, label + " 与 " + solarCase.path("id").asText() + " 不一致");
    }

    private static Options options(JsonNode c, JsonNode variant) throws Exception {
        ObjectNode merged = ((ObjectNode) c.get("options")).deepCopy();
        if (variant != null) merged.setAll((ObjectNode) variant.get("options"));
        if (!merged.hasNonNull("targetYear")) merged.put("targetYear", c.path("expected").path("targetYear").asInt(TARGET_YEAR));
        return OM.treeToValue(merged, Options.class);
    }

    private void verify(ChartResult chart, JsonNode expected, String label) throws Exception {
        JsonNode actualChart = normalize(OM.valueToTree(chart));

        Map<String, String> stars = new LinkedHashMap<>();
        List<String> jieKong = new ArrayList<>();
        Map<String, String> brightness = new LinkedHashMap<>();
        Map<String, Integer> addedCounts = new HashMap<>();
        List<Map<String, Object>> palaces = new ArrayList<>();
        int minorStart = -1, minorSecond = -1;

        for (PalaceInfo p : chart.palaces()) {
            List<StarInfo> all = new ArrayList<>();
            all.addAll(p.mainStars());
            all.addAll(p.auxStars());
            all.addAll(p.shaStars());
            all.addAll(p.miscStars());
            for (StarInfo s : all) {
                if (FIXED_MISC.containsKey(s.name())) {
                    addedCounts.merge(s.name(), 1, Integer::sum);
                    assertEquals(FIXED_MISC.get(s.name()), p.name(), label + " " + s.name());
                    assertEquals("MISC", s.category(), label + " " + s.name());
                }
                if ("截空".equals(s.name())) {
                    jieKong.add(p.branch());
                } else {
                    assertNull(stars.put(s.name(), p.branch()), label + " 重复星曜 " + s.name());
                }
            }
            for (StarInfo s : p.mainStars()) brightness.put(s.name(), s.brightness());
            if (p.minorLimitAges().contains(1)) minorStart = p.index();
            if (p.minorLimitAges().contains(2)) minorSecond = p.index();

            ObjectNode palace = (ObjectNode) actualChart.path("palaces").get(p.index()).deepCopy();
            ObjectNode projected = OM.createObjectNode();
            JsonNode expectedPalace = expected.path("palaces").path(p.index());
            if (!expectedPalace.isMissingNode()) {
                Iterator<String> it = expectedPalace.fieldNames();
                while (it.hasNext()) {
                    String f = it.next();
                    assertTrue(palace.has(f), label + " 未知宫位字段 " + f);
                    if ("mainStars".equals(f)) {
                        List<Map<String, String>> main = new ArrayList<>();
                        for (StarInfo s : p.mainStars()) {
                            Map<String, String> m = new LinkedHashMap<>();
                            m.put("name", s.name());
                            m.put("brightness", s.brightness());
                            main.add(m);
                        }
                        projected.set(f, OM.valueToTree(main));
                    } else {
                        projected.set(f, palace.get(f));
                    }
                }
            }
            palaces.add(OM.convertValue(projected, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
        }
        for (String added : FIXED_MISC.keySet()) {
            assertEquals(1, addedCounts.getOrDefault(added, 0), label + " " + added);
        }

        Map<String, Object> starBranches = new LinkedHashMap<>(stars);
        // golden-cases 的截空顺序不定时按原表顺序比较；这里保留引擎输出顺序。
        starBranches.put("截空", jieKong);

        PalaceInfo ming = chart.palaces().get(branchIndex(chart.mingPalaceBranch()));
        Map<String, Object> derived = new HashMap<>();
        derived.put("shenPalaceName", chart.shenPalaceName());
        derived.put("mingShenSamePalace", chart.mingPalaceBranch().equals(chart.shenPalaceBranch()));
        derived.put("mingPalaceNaYin", LunarUtil.NAYIN.get(ming.ganZhi()));
        derived.put("ziweiBranch", stars.get("紫微"));
        derived.put("tianfuBranch", stars.get("天府"));
        derived.put("yinStemOfYinPalace", chart.palaces().get(branchIndex("寅")).stem());
        derived.put("starBranches", starBranches);
        derived.put("mainStarBrightness", brightness);
        derived.put("palaces", palaces);
        derived.put("majorLimitDirection", direction(
                branchIndex(chart.majorLimits().get(0).palaceBranch()),
                branchIndex(chart.majorLimits().get(1).palaceBranch())));
        derived.put("majorLimitStartAge", chart.majorLimits().get(0).startAge());
        derived.put("minorLimitStartBranch", BRANCHES.get(minorStart));
        derived.put("minorLimitDirection", direction(minorStart, minorSecond));
        derived.put("targetYearTaiSuiBranch", BRANCHES.get(mod12(chart.targetYear() - 4)));

        List<Executable> checks = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> fields = expected.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> f = fields.next();
            String key = f.getKey();
            if (REFERENCE_ONLY.contains(key)) continue;
            JsonNode actual;
            if (derived.containsKey(key)) {
                actual = normalize(OM.valueToTree(derived.get(key)));
            } else if (actualChart.has(key)) {
                actual = actualChart.get(key);
            } else {
                fail(label + " 未处理的期望字段: " + key);
                continue;
            }
            JsonNode want = f.getValue();
            if ("appliedOptions".equals(key)) {
                Iterator<Map.Entry<String, JsonNode>> opts = want.fields();
                while (opts.hasNext()) {
                    Map.Entry<String, JsonNode> o = opts.next();
                    checks.add(() -> assertEquals(o.getValue(), actual.get(o.getKey()), label + " appliedOptions." + o.getKey()));
                }
            } else {
                checks.add(() -> assertEquals(want, actual, label + " -> " + key));
            }
        }
        assertAll(label, checks);
    }

    private static String direction(int from, int to) {
        int delta = mod12(to - from);
        assertTrue(delta == 1 || delta == 11, "限运方向无效");
        return delta == 1 ? "顺行" : "逆行";
    }

    private static JsonNode normalize(JsonNode node) throws Exception {
        return OM.readTree(OM.writeValueAsString(node));
    }

    private static Options ziOptions(ZiweiConfig.ZiHourDayChange change, ZiweiConfig.LeapMonthRule leap) {
        return new Options(null, null, null, change, leap, TARGET_YEAR, null);
    }

    private static Birth lunarBirth(LocalDate date, int hour, int minute, Gender gender) {
        Lunar l = Solar.fromYmd(date.getYear(), date.getMonthValue(), date.getDayOfMonth()).getLunar();
        return new Birth(CalendarType.LUNAR, l.getYear(), Math.abs(l.getMonth()), l.getDay(),
                hour, minute, null, l.getMonth() < 0, gender);
    }

    private static Birth solarBirth(LocalDate date, int hour, int minute, Gender gender) {
        return new Birth(CalendarType.SOLAR, date.getYear(), date.getMonthValue(), date.getDayOfMonth(),
                hour, minute, null, false, gender);
    }

    @Test
    void lunarLateZiHourMatchesSolarAndGoldenCases() throws Exception {
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode c : fixture().path("cases")) byId.put(c.path("id").asText(), c);

        // GC07 普通换日、GC19 跨农历月、GC20 跨农历年：现有标准用例均为公历输入。
        for (String id : List.of("GC07", "GC19", "GC20")) {
            JsonNode c = byId.get(id);
            assertNotNull(c, id);
            Birth solar = OM.treeToValue(c.get("input"), Birth.class);
            LocalDate date = LocalDate.of(solar.year(), solar.month(), solar.day());
            Birth lunar = lunarBirth(date, solar.hour(), solar.resolvedMinute(), solar.gender());

            Options switched = ziOptions(ZiweiConfig.ZiHourDayChange.ZI_START_23, null);
            ChartResult actual = engine.calculate(lunar, switched);
            assertEquals(engine.calculate(solar, switched), actual, id);
            JsonNode variant = c.path("variants").get(0);
            assertEquals("ZI_START_23", variant.path("options").path("ziHourDayChange").asText());
            verify(actual, variant.get("expected"), id + " lunar ZI_START_23");
            assertEquals(date.toString(), actual.solarDate());

            Options defaults = ziOptions(ZiweiConfig.ZiHourDayChange.MIDNIGHT_0, null);
            ChartResult unchanged = engine.calculate(lunar, defaults);
            assertEquals(engine.calculate(solar, defaults), unchanged, id);
            assertEquals(lunar.day().intValue(), unchanged.lunarDay());

            // 仅传 hourBranch=子 时按早子时 0 点处理，不换日。
            Birth branchOnly = new Birth(CalendarType.LUNAR, lunar.year(), lunar.month(), lunar.day(),
                    null, null, "子", lunar.leapMonth(), lunar.gender());
            ChartResult early = engine.calculate(branchOnly, switched);
            assertEquals(lunar.day().intValue(), early.lunarDay());
            assertEquals(engine.calculate(lunarBirth(date, 0, 0, lunar.gender()), switched), early);
        }

        ChartResult c7 = engine.calculate(
                new Birth(CalendarType.LUNAR, 1995, 5, 18, 23, 30, null, false, Gender.MALE),
                ziOptions(ZiweiConfig.ZiHourDayChange.ZI_START_23, null));
        assertEquals("一九九五年五月十九", c7.lunarDate());

        ChartResult lateDefault = engine.calculate(
                new Birth(CalendarType.LUNAR, 1995, 5, 18, 23, 30, null, false, Gender.MALE),
                ziOptions(ZiweiConfig.ZiHourDayChange.MIDNIGHT_0, null));
        assertEquals("丁丑", lateDefault.dayGanZhi());
        assertEquals("壬子", lateDefault.hourGanZhi());
    }

    @Test
    void lunarLateZiHourHandlesLeapMonthTransitions() {
        int lastLeapDay = LunarMonth.fromYm(2023, -2).getDayCount();
        int lastNormalDay = LunarMonth.fromYm(2023, 2).getDayCount();
        int lastSplit = LunarMonth.fromYm(2033, -11).getDayCount();

        // 二月末 -> 闰二月初一；闰二月十五 -> 十六；闰二月末 -> 三月初一；闰十一月末 -> 十二月。
        List<int[]> inputs = List.of(
                new int[]{2023, 2, lastNormalDay, 0, 2, 1, 1},
                new int[]{2023, 2, 15, 1, 2, 16, 1},
                new int[]{2023, 2, lastLeapDay, 1, 3, 1, 0},
                new int[]{2033, 11, lastSplit, 1, 12, 1, 0}
        );
        Options switched = ziOptions(ZiweiConfig.ZiHourDayChange.ZI_START_23, ZiweiConfig.LeapMonthRule.SPLIT_15);
        for (int[] x : inputs) {
            Birth lunar = new Birth(CalendarType.LUNAR, x[0], x[1], x[2], 23, 59, null, x[3] == 1, Gender.FEMALE);
            Solar s = Lunar.fromYmd(x[0], x[3] == 1 ? -x[1] : x[1], x[2]).getSolar();
            LocalDate date = LocalDate.of(s.getYear(), s.getMonth(), s.getDay());
            ChartResult actual = engine.calculate(lunar, switched);
            assertEquals(engine.calculate(solarBirth(date, 23, 59, Gender.FEMALE), switched), actual);
            assertEquals(x[4], actual.lunarMonth());
            assertEquals(x[5], actual.lunarDay());
            assertEquals(x[6] == 1, actual.leapMonth());
        }

        ChartResult split = engine.calculate(
                new Birth(CalendarType.LUNAR, 2023, 2, 15, 23, 0, null, true, Gender.FEMALE), switched);
        assertEquals(3, split.effectiveLunarMonth());

        ChartResult newYear = engine.calculate(
                new Birth(CalendarType.LUNAR, 1999, 12, 29, 23, 0, null, false, Gender.MALE), switched);
        assertEquals(2000, newYear.lunarYear());
        assertEquals(1, newYear.lunarMonth());
        assertEquals(1, newYear.lunarDay());
        assertEquals("庚辰", newYear.yearGanZhi());
    }

    @Test
    void contractExampleGc01MatchesEngine() throws Exception {
        JsonNode c = fixture().path("cases").get(0);
        assertEquals("GC01", c.path("id").asText());
        ChartResult chart = engine.calculate(OM.treeToValue(c.get("input"), Birth.class), options(c, null));
        assertEquals("土五局", chart.fiveElementBureau());
        assertEquals("福德宫", chart.shenPalaceName());

        // 输出构建目录，仅用于核对 docs/ziwei/api-contract.md 的响应示例。
        Path out = Path.of("target", "ziwei-gc01.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, OM.writerWithDefaultPrettyPrinter().writeValueAsString(chart), StandardCharsets.UTF_8);
    }
}
