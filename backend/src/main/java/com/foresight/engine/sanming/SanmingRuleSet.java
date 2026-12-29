package com.foresight.engine.sanming;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.engine.feature.ChartFeatures;
import com.foresight.engine.feature.SanmingFeatures;
import com.foresight.engine.rule.Rule;

import java.time.LocalDateTime;
import java.util.*;

/** 已加载的《三命通会》规则库与内存索引（engine-spec §4）。 */
public final class SanmingRuleSet {
    public static final String DAY_HOUR = "day_hour", NAYIN = "nayin", SPECIAL = "special_patterns", TOPICS = "topics";
    public static final List<String> INDEPENDENT_MODULES = List.of(DAY_HOUR, NAYIN, SPECIAL);

    public record ModuleMeta(String module, String title, String integration, String form, int ruleCount) {}

    private final String version;
    private final LocalDateTime loadedAt;
    private final List<ModuleMeta> modules;
    private final List<Rule> rules;
    private final Map<String, List<String>> synonyms;
    private final Map<String, List<Rule>> dayHour = new HashMap<>(), stemHour = new HashMap<>(), nayinByYear = new HashMap<>();
    private final List<Rule> dayHourRest = new ArrayList<>(), nayinRest = new ArrayList<>(), special = new ArrayList<>();
    private final Map<String, List<Rule>> topics = new HashMap<>();
    private final Map<String, Integer> order = new HashMap<>();

    public SanmingRuleSet(String version, LocalDateTime loadedAt, List<ModuleMeta> modules, List<Rule> rules,
                          Map<String, SanmingFeatures.Nayin> nayin, Map<String, List<String>> synonyms) {
        this.version = version;
        this.loadedAt = loadedAt;
        this.modules = List.copyOf(modules);
        this.rules = rules.stream().sorted(Comparator.comparing(Rule::priority).reversed()).toList();
        this.synonyms = Map.copyOf(synonyms);
        for (int i = 0; i < this.rules.size(); i++) order.put(this.rules.get(i).id(), i);
        for (Rule r : this.rules) {
            switch (r.module()) {
                case DAY_HOUR -> {
                    List<String> k = keys(r.when(), "sanming.dayHour");
                    if (k != null) index(dayHour, k, r);
                    else if ((k = keys(r.when(), "sanming.stemHour")) != null) index(stemHour, k, r);
                    else dayHourRest.add(r);
                }
                case NAYIN -> {
                    List<String> k = keys(r.when(), "sanming.pillar.year");
                    if (k == null) {
                        // 取象规则按年柱纳音名限定，同样展开到年柱索引
                        List<String> names = keys(r.when(), "sanming.nayin.year");
                        if (names != null) k = nayin.entrySet().stream().filter(e -> names.contains(e.getValue().name())).map(Map.Entry::getKey).toList();
                    }
                    if (k != null) index(nayinByYear, k, r); else nayinRest.add(r);
                }
                case SPECIAL -> special.add(r);
                default -> { if (Rule.ENHANCE.equals(r.integration())) for (String t : r.topics()) topics.computeIfAbsent(t, x -> new ArrayList<>()).add(r); }
            }
        }
    }

    /** 顶层或顶层 all 中必然成立的等值键；无法建索引时返回 null。 */
    private static List<String> keys(JsonNode c, String path) {
        if (c.has("all")) {
            for (JsonNode x : c.get("all")) { List<String> k = keys(x, path); if (k != null) return k; }
            return null;
        }
        if (!path.equals(c.path("path").asText())) return null;
        String op = c.path("op").asText();
        if (op.equals("eq")) return List.of(c.get("value").asText());
        if (op.equals("in")) {
            Set<String> s = new LinkedHashSet<>();
            c.get("value").forEach(x -> s.add(x.asText()));
            return List.copyOf(s);
        }
        return null;
    }

    private static void index(Map<String, List<Rule>> idx, List<String> keys, Rule r) {
        for (String k : keys) idx.computeIfAbsent(k, x -> new ArrayList<>()).add(r);
    }

    private List<Rule> merge(List<Rule> rest, List<Rule> a, List<Rule> b) {
        List<Rule> out = new ArrayList<>(a);
        out.addAll(b);
        out.addAll(rest);
        out.sort(Comparator.comparing(r -> order.get(r.id())));
        return out;
    }

    private static List<Rule> get(Map<String, List<Rule>> idx, String key) {
        return key == null ? List.of() : idx.getOrDefault(key, List.of());
    }

    /** 该模块下需要求值的候选规则，按 priority 降序。 */
    public List<Rule> candidates(String module, ChartFeatures f) {
        return switch (module) {
            case DAY_HOUR -> merge(dayHourRest, get(dayHour, f.str("sanming.dayHour")), get(stemHour, f.str("sanming.stemHour")));
            case NAYIN -> merge(nayinRest, get(nayinByYear, f.str("sanming.pillar.year")), List.of());
            case SPECIAL -> special;
            default -> List.of();
        };
    }

    public List<Rule> enhancements(String topic) { return topics.getOrDefault(topic, List.of()); }
    public List<String> synonyms(String ruleId) { return synonyms.getOrDefault(ruleId, List.of()); }
    public Map<String, List<String>> allSynonyms() { return synonyms; }
    public Map<String, List<Rule>> dayHourIndex() { return Collections.unmodifiableMap(dayHour); }
    public Map<String, List<Rule>> stemHourIndex() { return Collections.unmodifiableMap(stemHour); }
    public Map<String, List<Rule>> nayinIndex() { return Collections.unmodifiableMap(nayinByYear); }

    public String version() { return version; }
    public LocalDateTime loadedAt() { return loadedAt; }
    public List<Rule> rules() { return rules; }
    public List<ModuleMeta> modules() { return modules; }
    public ModuleMeta module(String m) { return modules.stream().filter(x -> x.module().equals(m)).findFirst().orElseThrow(); }
    public int citationCount() { return rules.stream().mapToInt(r -> r.citations().size()).sum(); }
}
