package com.foresight.engine.feature;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.engine.rule.ConditionEvaluator;
import com.foresight.engine.rule.Rule;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** 成败状态 (§10.1), evaluated with the same conditions as the overall rules. */
final class PatternStatus {
    private static final Set<String> CATEGORIES = Set.of("pattern.success", "pattern.failure", "pattern.rescue",
            "pattern.flaw", "climate.exception", "pattern.exception");

    record Result(String status, Rule breakerRule) {}

    private final List<Rule> rules;

    PatternStatus(List<Rule> all) {
        rules = all.stream().filter(r -> CATEGORIES.contains(r.category())).toList();
    }

    Result evaluate(ChartFeatures f, String outer) {
        if (outer != null) return new Result(outer.startsWith("假") ? "SUCCESS_WITH_FLAW" : "SUCCESS", null);
        List<Rule> hits = new ArrayList<>();
        for (Rule r : rules) if (ConditionEvaluator.eval(r.when(), f, new ArrayList<>())) hits.add(r);
        Set<String> removed = new HashSet<>();
        for (Rule r : hits) removed.addAll(r.overrideIds());
        List<Rule> live = hits.stream().filter(r -> !removed.contains(r.id())).toList();
        Rule failure = find(live, "pattern.failure");
        Rule rescue = find(live, "pattern.rescue");
        if (rescue != null) return new Result("FAILURE_WITH_RESCUE", null);
        if (failure != null) return new Result("FAILURE", failure);
        Rule flaw = find(live, "pattern.flaw");
        if (flaw != null) return new Result("SUCCESS_WITH_FLAW", flaw);
        if (find(live, "pattern.success") != null) return new Result("SUCCESS", null);
        return new Result("UNDETERMINED", null);
    }

    private static Rule find(List<Rule> l, String cat) {
        for (Rule r : l) if (r.category().equals(cat)) return r;
        return null;
    }

    /** The ten god that triggers a failure or flaw condition. */
    static String breaker(ChartModel m, Rule r) {
        List<String> found = new ArrayList<>();
        collect(r.when(), m.f, found);
        for (String s : found) {
            String god = GROUPS.contains(s) ? m.pick(s) : s;
            if (!god.equals(m.patternGod)) return god;
        }
        if (m.f.bool("pattern.godDamaged")) {
            for (var p : m.rel.branchPairs) {
                if (p.resolved() || !(p.type().equals("CHONG") || p.type().equals("XING"))) continue;
                if (p.a() == 1) return m.zhiGod[p.b()];
                if (p.b() == 1) return m.zhiGod[p.a()];
            }
        }
        if (m.f.bool("pattern.godCombinedAway")) {
            for (var p : m.rel.stemCombines) {
                if (m.patternGod.equals(m.ganGod[p.a()]) && m.ganGod[p.b()] != null) return m.ganGod[p.b()];
                if (m.patternGod.equals(m.ganGod[p.b()]) && m.ganGod[p.a()] != null) return m.ganGod[p.a()];
            }
        }
        return m.pick(controlledBy(group(m.patternGod)));
    }

    private static void collect(JsonNode c, ChartFeatures f, List<String> out) {
        if (c.has("all")) { c.get("all").forEach(x -> collect(x, f, out)); return; }
        if (c.has("any")) { c.get("any").forEach(x -> { if (ConditionEvaluator.eval(x, f, new ArrayList<>())) collect(x, f, out); }); return; }
        if (!c.has("path")) return;
        String[] p = c.get("path").asText().split("\\.");
        if (p.length != 3 || !(p[0].equals("tenGods") || p[0].equals("groups"))) return;
        JsonNode v = c.get("value");
        if (v != null && v.isBoolean() && !v.asBoolean()) return;
        out.add(p[1]);
    }
}
