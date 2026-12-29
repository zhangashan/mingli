package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;

/** 细分场景：取值来自规则库，按所属专题登记。 */
final class Subscenes {
    record Resolved(List<String> values, String source) {}

    final Map<String, List<String>> byTopic = new LinkedHashMap<>();
    private final Map<String, List<String>> defaults = new HashMap<>(), keywords = new HashMap<>();
    private final Set<String> stable = new HashSet<>();

    void add(String topic, String v) {
        List<String> l = byTopic.computeIfAbsent(topic, k -> new ArrayList<>());
        if (!l.contains(v)) l.add(v);
    }

    List<String> of(String topic) { return List.copyOf(byTopic.getOrDefault(topic, List.of())); }

    boolean known(String v) { return byTopic.values().stream().anyMatch(l -> l.contains(v)); }

    void configure(JsonNode cfg) {
        cfg.path("subsceneKeywords").properties().forEach(e -> keywords.put(e.getKey(), list(e.getValue())));
        cfg.path("subsceneDefaults").properties().forEach(e -> {
            for (String v : list(e.getValue()))
                if (!of(e.getKey()).contains(v)) throw new IllegalArgumentException("默认细分场景未知 " + v);
            defaults.put(e.getKey(), list(e.getValue()));
        });
        stable.addAll(list(cfg.path("subsceneStable")));
        for (List<String> l : byTopic.values()) for (String v : l)
            if (!keywords.containsKey(v)) throw new IllegalArgumentException("细分场景缺少推断关键词 " + v);
    }

    private static List<String> list(JsonNode n) {
        List<String> l = new ArrayList<>();
        n.forEach(x -> l.add(x.asText()));
        return List.copyOf(l);
    }

    /**
     * 显式给出则照用；否则只在本专题登记的场景中推断：先看取用与问句，
     * 无线索且未填问句时取专题默认场景，填了问句而无从对应时仅保留专题本身即含的场景。
     */
    Resolved resolve(String given, String topic, String question, boolean asksOther) {
        if (given != null) return new Resolved(List.of(given), "REQUEST");
        List<String> own = of(topic);
        if (asksOther && own.contains("行人")) return new Resolved(List.of("行人"), "TOPIC");
        if (question != null) {
            // 长词优先，命中后抹去，避免「托人办事」之类被短词重复计入同一处
            List<String> hit = new ArrayList<>();
            String rest = question;
            List<String[]> pairs = new ArrayList<>();
            for (String v : own) for (String k : keywords.get(v)) pairs.add(new String[]{k, v});
            pairs.sort(Comparator.comparingInt((String[] p) -> -p[0].length()));
            for (String[] p : pairs) {
                if (!rest.contains(p[0])) continue;
                if (!hit.contains(p[1])) hit.add(p[1]);
                rest = rest.replace(p[0], " ");
            }
            if (!hit.isEmpty()) return new Resolved(List.copyOf(hit), "QUESTION");
        }
        List<String> def = defaults.getOrDefault(topic, List.of()).stream().filter(v -> question == null || stable.contains(v)).toList();
        return def.isEmpty() ? new Resolved(List.of(), "NONE") : new Resolved(def, "TOPIC");
    }
}
