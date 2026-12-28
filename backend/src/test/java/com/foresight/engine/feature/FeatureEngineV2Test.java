package com.foresight.engine.feature;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleEngine;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.foresight.engine.feature.BacktestTest.*;
import static org.junit.jupiter.api.Assertions.*;

class FeatureEngineV2Test {
    static final Pattern PH = Pattern.compile("\\{([^}]+)}");

    static List<String> templates(Rule.Then th) {
        List<String> l = new ArrayList<>(List.of(th.title(), th.textTemplate()));
        if (th.plainTextTemplate() != null) l.add(th.plainTextTemplate());
        return l;
    }

    static Map<String, String> index() throws Exception {
        Map<String, String> m = new LinkedHashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                FeatureEngineV2Test.class.getResourceAsStream("/feature-index-v2.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) { String[] p = line.split("\t"); m.put(p[0], p[1]); }
        }
        return m;
    }

    static Set<String> domain(String path, String type) {
        String t = type.replace(" / null", "");
        return switch (t) {
            case "bool", "int", "int 0–100", "number", "number 0–100", "list", "string", "干支" -> null;
            case "role" -> Set.of("USEFUL", "FAVORABLE", "UNFAVORABLE", "IDLE");
            case "五行" -> Set.copyOf(BaziTables.ELEMENTS);
            case "五行中文名" -> Set.copyOf(Bazi.ENAME.values());
            case "十干" -> Set.copyOf(BaziTables.GAN);
            case "十二支" -> Set.copyOf(BaziTables.ZHI);
            case "十神" -> Set.copyOf(BaziTables.TEN_GODS);
            case "十神组" -> Set.copyOf(Bazi.GROUPS);
            case "干 / 支" -> Set.copyOf(path.endsWith("gan") ? BaziTables.GAN : BaziTables.ZHI);
            default -> Set.of(t.split(" / "));
        };
    }

    static List<Chart> samples() throws Exception {
        List<Chart> l = new ArrayList<>();
        for (JsonNode c : all()) l.add(chart(c));
        Random rnd = new Random(7);
        for (int i = 0; i < 150; i++) {
            int y = rnd.nextInt(60);
            int mo = Math.floorMod((y % 10) * 2 + 2 + rnd.nextInt(12), 60);
            int d = rnd.nextInt(60);
            int h = Math.floorMod((d % 10) * 12 + rnd.nextInt(12), 60);
            l.add(chart(BaziTables.ganZhi(y), BaziTables.ganZhi(mo), BaziTables.ganZhi(d), i % 10 == 0 ? null : BaziTables.ganZhi(h),
                    i % 2 == 0 ? Gender.MALE : Gender.FEMALE));
        }
        return l;
    }

    static void conditions(JsonNode c, List<JsonNode> out) {
        if (c.has("all")) c.get("all").forEach(x -> conditions(x, out));
        else if (c.has("any")) c.get("any").forEach(x -> conditions(x, out));
        else if (c.has("not")) conditions(c.get("not"), out);
        else if (c.has("path")) out.add(c);
    }

    @Test
    void emitsEveryIndexedFeatureWithDeclaredType() throws Exception {
        Map<String, String> idx = index();
        Set<String> populated = new HashSet<>();
        for (Chart c : samples()) {
            ChartFeatures base = FX.extract(c);
            ChartFeatures f = FX.withYear(c, base, 2026, c.luck().decades().get(2).ganZhi());
            for (var e : idx.entrySet()) {
                String p = e.getKey(), type = e.getValue();
                assertTrue(f.has(p), "missing feature " + p);
                Object v = f.get(p);
                if (v == null) continue;
                populated.add(p);
                String msg = c.pillarsText() + " " + p + "=" + v;
                if (type.equals("bool")) assertInstanceOf(Boolean.class, v, msg);
                else if (type.startsWith("int")) assertInstanceOf(Integer.class, v, msg);
                else if (type.startsWith("number")) assertInstanceOf(Number.class, v, msg);
                else if (type.equals("list")) assertInstanceOf(List.class, v, msg);
                else {
                    assertInstanceOf(String.class, v, msg);
                    Set<String> dom = domain(p, type);
                    if (dom != null) assertTrue(dom.contains(v), msg);
                }
            }
        }
        for (String p : idx.keySet()) assertTrue(populated.contains(p), "never populated " + p);
    }

    @Test
    void everyRuleConditionPathIsMappedAndTyped() throws Exception {
        Map<String, String> idx = index();
        Chart c = chart("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE);
        ChartFeatures f = FX.withYear(c, FX.extract(c), 2026, "丁卯");
        int checked = 0;
        for (Rule r : SET.rules()) {
            List<JsonNode> cs = new ArrayList<>();
            conditions(r.when(), cs);
            assertFalse(cs.isEmpty(), r.id());
            for (JsonNode cond : cs) {
                String p = cond.get("path").asText();
                assertTrue(f.has(p), r.id() + " unmapped path " + p);
                assertTrue(idx.containsKey(p), r.id() + " path not in spec " + p);
                checked++;
                String op = cond.get("op").asText();
                if (op.equals("exists")) continue;
                String type = idx.get(p);
                JsonNode v = cond.get("value");
                List<JsonNode> vals = new ArrayList<>();
                if (v.isArray()) v.forEach(vals::add); else vals.add(v);
                for (JsonNode x : vals) {
                    String msg = r.id() + " " + p + " " + op + " " + x;
                    if (type.equals("bool")) assertTrue(x.isBoolean(), msg);
                    else if (type.startsWith("int") || type.startsWith("number")) assertTrue(x.isNumber(), msg);
                    else {
                        assertTrue(x.isTextual(), msg);
                        Set<String> dom = domain(p, type);
                        if (dom != null) assertTrue(dom.contains(x.asText()), msg);
                    }
                }
            }
            for (String text : templates(r.then())) {
                Matcher m = PH.matcher(text);
                while (m.find()) if (!m.group(1).equals("evidence")) assertTrue(f.has(m.group(1)), r.id() + " placeholder " + m.group(1));
            }
        }
        assertTrue(checked > 482);
    }

    @Test
    void allTopicsEvaluateAndPlaceholdersResolve() throws Exception {
        Map<Topic, Integer> hits = new EnumMap<>(Topic.class);
        Set<String> seen = new HashSet<>();
        for (Chart c : samples()) {
            ChartFeatures base = FX.extract(c);
            ChartFeatures year = FX.withYear(c, base, 2026, c.luck().decades().get(3).ganZhi());
            for (Topic t : Topic.values()) {
                ChartFeatures f = t == Topic.YEAR ? year : t == Topic.DECADE ? FX.withDecade(c, base, c.luck().decades().get(3)) : base;
                for (RuleEngine.Match m : ENGINE.match(t, c.gender(), ChildrenSchool.ZHENQUAN_GUANSHA, f)) {
                    hits.merge(t, 1, Integer::sum);
                    seen.add(m.rule().id());
                    for (String text : templates(m.rule().then())) {
                        Matcher ph = PH.matcher(text);
                        while (ph.find()) if (!ph.group(1).equals("evidence"))
                            assertNotNull(f.get(ph.group(1)), m.rule().id() + " empty placeholder " + ph.group(1));
                    }
                }
            }
        }
        for (Topic t : Topic.values()) if (t != Topic.TIAO_HOU) assertTrue(hits.getOrDefault(t, 0) > 0, "no hits for " + t);
        System.out.println("RULE COVERAGE " + seen.size() + "/" + SET.rules().size());
        assertTrue(seen.size() > 250, "coverage " + seen.size());
    }

    @Test
    void userSampleIsSealPattern() {
        Chart c = chart("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE);
        ChartFeatures f = FX.extract(c);
        assertEquals("印", f.str("pattern.name"));
        assertEquals("正印", f.str("pattern.god"));
        assertEquals("SHUN", f.str("pattern.mode"));
        assertEquals("印绶遇财", f.str("pattern.subtype"));
        assertEquals("COLD", f.str("climate"));
        assertEquals("WINTER", f.str("month.season"));
        assertEquals("印", f.str("month.rulingGroup"));
        // 寅藏丙、戌藏丁 only give trace fire, which does not count as seeing fire.
        assertTrue(f.bool("elements.FIRE.present"));
        assertFalse(f.bool("elements.FIRE.significant"));
        assertFalse(f.bool("groups.食伤.present"));
        assertTrue(f.bool("pillars.dayZhi.clashed"));
        assertTrue(f.bool("pillars.hourZhi.clashed"));
        assertEquals(1, f.get("rel.chongCount"));
        assertEquals("印", c.features().pattern());
        List<String> ids = ENGINE.match(Topic.OVERALL, Gender.MALE, ChildrenSchool.ZHENQUAN_GUANSHA, f).stream().map(m -> m.rule().id()).toList();
        assertTrue(ids.contains("ZPZQ-08-YONGSHEN-001"), ids.toString());
        assertTrue(ids.contains("ZPZQ-14-DONGMU-070"), ids.toString());
        Report report = ENGINE.report(c, Topic.OVERALL, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        assertTrue(report.sections().stream().flatMap(x -> x.conclusions().stream())
                .anyMatch(x -> x.ruleId().equals("ZPZQ-14-DONGMU-070")));
    }

    @Test
    void exposedFireIsSignificant() {
        ChartFeatures f = FX.extract(chart("庚寅", "戊子", "甲寅", "丙寅", Gender.MALE));
        assertTrue(f.bool("elements.FIRE.significant"));
        assertFalse(ENGINE.match(Topic.OVERALL, Gender.MALE, ChildrenSchool.ZHENQUAN_GUANSHA, f).stream()
                .anyMatch(m -> m.rule().id().equals("ZPZQ-14-DONGMU-070")));
    }

    @Test
    void xueXianggongIsOfficerPattern() {
        ChartFeatures f = FX.extract(chart("甲申", "壬申", "乙巳", "戊寅", Gender.MALE));
        assertEquals("正官", f.str("pattern.name"));
        assertEquals("正官", f.str("pattern.god"));
        assertEquals("官财印并用", f.str("pattern.subtype"));
        assertEquals("正官", f.str("usefulGod.tenGod"));
        assertEquals("格局", f.str("usefulGod.methodName"));
        assertFalse(f.bool("pattern.changed"));
    }

    @Test
    void childrenSchoolDrivesChildStar() {
        Chart c = chart("甲申", "壬申", "乙巳", "戊寅", Gender.MALE);
        ChartFeatures f = FX.extract(c);
        assertEquals("官煞", f.str("kin.child.group"));
        FX.applyChildrenSchool(c, f, ChildrenSchool.DITIAN_SHISHANG);
        assertEquals("DITIAN_SHISHANG", f.str("childrenSchool"));
        assertEquals("食伤", f.str("kin.child.group"));
    }

    @Test
    void relationsFollowV2() {
        // 隔位天干不论合
        ChartFeatures far = FX.extract(chart("甲子", "丙寅", "己卯", "戊辰", Gender.MALE));
        assertFalse(far.bool("rel.dayMasterCombined"));
        // 相邻五合双方合住
        ChartFeatures near = FX.extract(chart("庚寅", "乙酉", "甲子", "戊辰", Gender.MALE));
        assertTrue(near.bool("tenGods.七煞.combinedAway"));
        assertTrue(near.bool("tenGods.劫财.combinedAway"));
        // 相邻六合解冲
        ChartFeatures saved = FX.extract(chart("乙丑", "丙子", "庚午", "戊寅", Gender.MALE));
        assertTrue(saved.bool("rel.monthClashResolved"));
        assertFalse(saved.bool("pillars.monthZhi.clashed"));
    }

    @Test
    void missingHourIsSafe() {
        Chart c = chart("戊寅", "甲子", "甲辰", null, Gender.FEMALE);
        ChartFeatures f = FX.withYear(c, FX.extract(c), 2026);
        assertNull(f.get("pillars.hourZhi.role"));
        assertNull(f.get("kin.childStage"));
        assertFalse(f.bool("layout.lateHelp"));
        assertEquals("NEUTRAL", f.str("year.luckOutcome"));
        for (Topic t : Topic.values()) assertNotNull(ENGINE.report(c, t, ChildrenSchool.ZHENQUAN_GUANSHA, t == Topic.YEAR ? 2026 : null));
    }
}
