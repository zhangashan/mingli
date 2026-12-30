package com.foresight.engine.ziwei;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Ziwei.*;
import com.foresight.engine.ziwei.ZiweiRuleSet.ZiweiRule;
import org.springframework.stereotype.Component;

import java.util.*;

/** 紫微斗数规则匹配与解读汇编引擎。 */
@Component
public class ZiweiRuleEngine {
    public static final String DISCLAIMER = "紫微斗数排盘与断语整理自古籍及传统命理文献，仅供传统文化研究与自我参照，不构成医疗、法律或投资建议。";

    private static final List<TopicInfo> TOPICS = List.of(
            new TopicInfo("OVERALL", "综合命格"),
            new TopicInfo("PERSONALITY", "性格特质"),
            new TopicInfo("CAREER", "事业官禄"),
            new TopicInfo("WEALTH", "财运田宅"),
            new TopicInfo("MARRIAGE", "婚姻感情"),
            new TopicInfo("SIBLINGS", "兄弟手足"),
            new TopicInfo("CHILDREN", "子女缘分"),
            new TopicInfo("HEALTH", "疾厄健康"),
            new TopicInfo("PARENTS", "父母长辈"),
            new TopicInfo("YEAR", "限运流年")
    );

    private static final Map<String, String> SECTION_TITLES = sectionTitles();

    private final ZiweiChartEngine chartEngine;
    private final ZiweiRuleSet ruleSet;

    public ZiweiRuleEngine(ZiweiChartEngine chartEngine, ZiweiRuleSet ruleSet) {
        this.chartEngine = chartEngine;
        this.ruleSet = ruleSet;
    }

    public Meta meta() {
        return new Meta(
                "ziwei",
                ruleSet.version(),
                ruleSet.rules().size(),
                ZiweiTables.PALACE_ORDER,
                ZiweiTables.MAIN_STARS,
                ZiweiTables.AUX_STARS,
                ZiweiTables.SHA_STARS,
                TOPICS,
                Options.defaults(),
                ZiweiConfig.optionDescriptions()
        );
    }

    public ChartResult chart(ChartRequest req) {
        return chartEngine.calculate(req.birth(), req.options());
    }

    public ReadingResult reading(ReadingRequest req) {
        ChartResult chart = chartEngine.calculate(req.birth(), req.options());
        Map<String, Object> features = ZiweiFeatureExtractor.extract(chart);

        Set<String> wantTopics = new HashSet<>();
        if (req.topics() != null) {
            for (String t : req.topics()) {
                if (t != null && !t.isBlank()) wantTopics.add(t.trim().toUpperCase(Locale.ROOT));
            }
        }

        List<ZiweiRule> matched = new ArrayList<>();
        for (ZiweiRule r : ruleSet.rules()) {
            if (!"ANY".equalsIgnoreCase(r.gender()) && !r.gender().equalsIgnoreCase(chart.gender().name())) {
                continue;
            }
            if (!wantTopics.isEmpty() && Collections.disjoint(r.topics(), wantTopics)) {
                continue;
            }
            if (eval(r.when(), features)) {
                matched.add(r);
            }
        }

        matched.sort(Comparator.comparingInt(ZiweiRule::priority).reversed().thenComparing(ZiweiRule::id));

        List<Conclusion> conclusions = new ArrayList<>(matched.size());
        Map<String, List<Conclusion>> bySection = new LinkedHashMap<>();
        for (ZiweiRule r : matched) {
            Conclusion c = new Conclusion(
                    r.id(), r.title(), r.text(), r.polarity(), r.score(),
                    r.section(), r.category(), r.topics(), r.tags(),
                    r.citations(), r.contentCategories()
            );
            conclusions.add(c);
            bySection.computeIfAbsent(r.section(), k -> new ArrayList<>()).add(c);
        }

        List<Section> sections = new ArrayList<>();
        // 先按预定义顺序输出，再输出其余分组
        for (String key : SECTION_TITLES.keySet()) {
            List<Conclusion> list = bySection.remove(key);
            if (list != null && !list.isEmpty()) {
                sections.add(new Section(key, SECTION_TITLES.get(key), List.copyOf(list)));
            }
        }
        for (var e : bySection.entrySet()) {
            sections.add(new Section(e.getKey(), SECTION_TITLES.getOrDefault(e.getKey(), e.getKey()), List.copyOf(e.getValue())));
        }

        String summary = "命宫在" + chart.mingPalaceBranch() + "（" + chart.fiveElementBureau() + "），共命中 "
                + conclusions.size() + " 条规则断语。";

        return new ReadingResult(
                chart,
                summary,
                conclusions.size(),
                List.copyOf(sections),
                List.copyOf(conclusions),
                chart.appliedOptions(),
                DISCLAIMER
        );
    }

    static boolean eval(JsonNode node, Map<String, Object> features) {
        if (node == null || node.isNull() || node.isMissingNode()) return false;
        if (node.has("all")) {
            JsonNode arr = node.get("all");
            if (!arr.isArray() || arr.isEmpty()) return false;
            for (JsonNode child : arr) if (!eval(child, features)) return false;
            return true;
        }
        if (node.has("any")) {
            JsonNode arr = node.get("any");
            if (!arr.isArray() || arr.isEmpty()) return false;
            for (JsonNode child : arr) if (eval(child, features)) return true;
            return false;
        }
        if (node.has("not")) {
            return !eval(node.get("not"), features);
        }
        String path = node.path("path").asText("");
        String op = node.path("op").asText("");
        JsonNode expected = node.get("value");
        Object actual = features.get(path);
        return evalLeaf(actual, op, expected);
    }

    private static boolean evalLeaf(Object actual, String op, JsonNode expected) {
        if (actual == null) return false;
        return switch (op) {
            case "eq" -> equalsVal(actual, expected);
            case "ne" -> !equalsVal(actual, expected);
            case "in" -> {
                if (expected == null || !expected.isArray()) yield false;
                for (JsonNode item : expected) if (equalsVal(actual, item)) yield true;
                yield false;
            }
            case "contains" -> {
                if (actual instanceof Collection<?> col) {
                    for (Object x : col) if (equalsVal(x, expected)) yield true;
                    yield false;
                }
                yield actual.toString().contains(expected == null ? "" : expected.asText());
            }
            case "gte" -> actual instanceof Number n && expected != null && n.doubleValue() >= expected.asDouble();
            case "lte" -> actual instanceof Number n && expected != null && n.doubleValue() <= expected.asDouble();
            default -> false;
        };
    }

    private static boolean equalsVal(Object actual, JsonNode expected) {
        if (expected == null || expected.isNull()) return actual == null;
        if (actual instanceof Boolean b && expected.isBoolean()) return b.booleanValue() == expected.asBoolean();
        if (actual instanceof Number n && expected.isNumber()) return Double.compare(n.doubleValue(), expected.asDouble()) == 0;
        return String.valueOf(actual).equals(expected.asText());
    }

    private static Map<String, String> sectionTitles() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("pattern", "格局总论");
        m.put("star", "命宫主星要诀");
        m.put("sihua", "四化象意");
        m.put("ming", "命宫");
        m.put("siblings", "兄弟宫");
        m.put("marriage", "夫妻宫");
        m.put("children", "子女宫");
        m.put("wealth", "财帛宫");
        m.put("health", "疾厄宫");
        m.put("migration", "迁移宫");
        m.put("friends", "交友宫");
        m.put("career", "官禄宫");
        m.put("property", "田宅宫");
        m.put("fortune", "福德宫");
        m.put("parents", "父母宫");
        m.put("female", "女命专题");
        m.put("child", "小儿关煞");
        m.put("limit", "大限流年");
        return Collections.unmodifiableMap(m);
    }
}
