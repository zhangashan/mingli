package com.foresight.engine.feature;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.config.BaziProperties;
import com.foresight.config.ForesightProperties;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleEngine;
import com.foresight.engine.rule.RuleLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.InputStream;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class BacktestTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final BaziTables TABLES = new BaziTables();
    static final RuleLoader.RuleSet SET = new RuleLoader("classpath:rules/", true, true).load();
    static final FeatureExtractor FX = new FeatureExtractor(TABLES, BaziProperties.defaults(), SET.rules());
    static final ChartEngine CHARTS = new ChartEngine(TABLES, BaziProperties.defaults(), FX);
    static final RuleEngine ENGINE = new RuleEngine(SET, FX, new ForesightProperties.Level(3, 1, -1), 2);
    static final Map<String, Rule> RULES = new HashMap<>();
    static { SET.rules().forEach(r -> RULES.put(r.id(), r)); }

    static List<JsonNode> all() throws Exception {
        try (InputStream in = BacktestTest.class.getResourceAsStream("/backtest-cases.json")) {
            List<JsonNode> l = new ArrayList<>();
            OM.readTree(in).get("cases").forEach(l::add);
            return l;
        }
    }

    static Stream<JsonNode> cases() throws Exception { return all().stream(); }

    static Chart chart(String y, String mo, String d, String h, Gender g) {
        return CHARTS.calculate(new BirthInput(CalendarType.PILLARS, g, null, null, null, null, false, null, h == null,
                new BirthInput.PillarInput(y, mo, d, h), null), null);
    }

    static Chart chart(JsonNode c) {
        JsonNode p = c.get("pillars");
        return chart(p.get("year").asText(), p.get("month").asText(), p.get("day").asText(), p.get("hour").asText(),
                Gender.valueOf(c.get("gender").asText()));
    }

    static ChildrenSchool school(JsonNode c) {
        return ChildrenSchool.valueOf(c.path("childrenSchool").asText("ZHENQUAN_GUANSHA"));
    }

    static ChartFeatures features(JsonNode c, Chart chart) {
        ChartFeatures f = FX.extract(chart);
        FX.applyChildrenSchool(chart, f, school(c));
        if (c.has("luck")) f = FX.withYear(chart, f, 2000, c.get("luck").get("ganZhi").asText());
        return f;
    }

    static List<String> check(JsonNode c) {
        Chart chart = chart(c);
        ChartFeatures f = features(c, chart);
        List<String> misses = new ArrayList<>();
        for (JsonNode e : c.at("/expected/features")) {
            String path = e.get("path").asText();
            Object want = OM.convertValue(e.get("value"), Object.class);
            Object got = f.get(path);
            if (!Objects.equals(want, got)) misses.add(path + " expected " + want + " but was " + got);
        }
        for (JsonNode r : c.at("/expected/rules")) {
            Rule rule = RULES.get(r.asText());
            if (rule == null) { misses.add("unknown rule " + r.asText()); continue; }
            Topic topic = Topic.valueOf(rule.topics().get(0));
            ChartFeatures rf = topic == Topic.YEAR && !f.has("luck.ganZhi") ? FX.withYear(chart, f, 2000) : f;
            boolean hit = ENGINE.match(topic, chart.gender(), school(c), rf).stream().anyMatch(m -> m.rule().id().equals(rule.id()));
            if (!hit) misses.add("rule " + rule.id() + " not matched");
        }
        return misses;
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("cases")
    void classicalCase(JsonNode c) {
        List<String> misses = check(c);
        String id = c.get("id").asText();
        assertTrue(misses.isEmpty(), id + " " + c.get("title").asText() + ": " + misses);
    }

    @Test
    void passRate() throws Exception {
        List<JsonNode> cs = all();
        assertEquals(49, cs.size());
        int passed = 0;
        StringBuilder sb = new StringBuilder();
        for (JsonNode c : cs) {
            List<String> misses = check(c);
            if (misses.isEmpty()) passed++;
            else sb.append(c.get("id").asText()).append(' ').append(c.get("title").asText()).append(": ").append(misses).append('\n');
        }
        System.out.printf("BACKTEST %d/%d (%.1f%%)%n", passed, cs.size(), passed * 100.0 / cs.size());
        System.out.print(sb);
        assertEquals(cs.size(), passed, sb.toString());
    }
}
