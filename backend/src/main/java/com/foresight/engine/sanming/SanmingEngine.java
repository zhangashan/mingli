package com.foresight.engine.sanming;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.feature.ChartFeatures;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.engine.feature.SanmingFeatures;
import com.foresight.engine.rule.ConditionEvaluator;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.SupplementRules;
import com.foresight.exception.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

import static com.foresight.engine.sanming.SanmingRuleSet.*;

/** 《三命通会》推算引擎：独立模块（§6.1、§7.1）与专题增强合并（§6.2、§7.2）。 */
@Component
public class SanmingEngine {
    public static final String SECTION = "sanming_topics";
    public static final String SECTION_TITLE = "《三命通会》补充";
    public static final String ALTERNATIVE_TAG = "另说";
    public static final int SCORE_CAP = 2;
    public static final int MAX_PATTERNS = 3;
    public static final String NO_HOUR_DAY_HOUR = "缺少出生时辰，日时断需提供出生时辰后才能推算";
    public static final String NO_HOUR_NAYIN = "缺少出生时辰，部分纳音配合规则未计算";
    public static final String NO_HOUR_SPECIAL = "缺少出生时辰，特殊外格需提供出生时辰后才能推算";
    public static final String NO_DAY_HOUR_RULE = "《三命通会》底本未收录该日时组合的可用断语";
    public static final String TOO_MANY_PATTERNS = "命中多个外格，仅展示前" + MAX_PATTERNS + "个";

    /** §7.1：条件分论排在最前。 */
    static final Map<String, String> LAYERS = new LinkedHashMap<>();
    static { LAYERS.put("combo_cond", "条件分论"); LAYERS.put("combo", "分论"); LAYERS.put("stem_hour", "总论"); }

    /** 与 pattern.outer=专旺 重合的五行专旺外格。 */
    public static final Set<String> ZHUANWANG_PATTERNS = Set.of("SMTH-SP-QZ", "SMTH-SP-YS", "SMTH-SP-CG", "SMTH-SP-RX", "SMTH-SP-JS");

    /** 单个专题的增强合并结果。 */
    public record Merge(Map<String, List<Citation>> citations, Map<String, List<String>> patterns,
                        List<Report.Conclusion> conclusions, List<String> titles, int scoreDelta, List<Sanming.Merged> merged) {}

    private final SanmingRuleSet set;
    private final FeatureExtractor extractor;
    private SupplementRules supplement = SupplementRules.NONE;

    @Autowired
    public SanmingEngine(@Value("${foresight.sanming.location:" + SanmingLoader.DEFAULT_LOCATION + "}") String location,
                         FeatureExtractor extractor) {
        this(new SanmingLoader(location).load(), extractor);
    }

    /** 仅在 Spring 容器中启用补录内容。 */
    @Autowired
    void enableSupplement() {
        supplement = SupplementRules.load("sanming");
    }

    public SanmingEngine(SanmingRuleSet set, FeatureExtractor extractor) {
        this.set = set;
        this.extractor = extractor;
    }

    public SanmingRuleSet ruleSet() { return set; }

    /** 专题增强的补录结论，不计入评分。 */
    public List<Report.Conclusion> supplement(Topic topic, Gender gender, ChartFeatures f) {
        return supplement.match("topics.supplement", topic, gender, f);
    }

    // ---------------- 独立模块 ----------------

    public static List<String> normalizeModules(List<String> modules) {
        if (modules == null || modules.isEmpty()) return INDEPENDENT_MODULES;
        for (String m : modules)
            if (m == null || !INDEPENDENT_MODULES.contains(m))
                throw ApiException.invalid("modules", "不支持的模块，可选 day_hour、nayin、special_patterns");
        return List.copyOf(new LinkedHashSet<>(modules));
    }

    public Sanming evaluate(Chart chart, List<String> modules) {
        return evaluate(normalizeModules(modules), chart.gender(), extractor.extract(chart));
    }

    private Sanming evaluate(List<String> modules, Gender gender, ChartFeatures f) {
        boolean hasHour = f.get("sanming.dayHour") != null;
        List<Sanming.Module> out = new ArrayList<>();
        List<String> notices = new ArrayList<>();
        for (String m : modules) {
            ModuleMeta meta = set.module(m);
            List<Rule> hits = hits(set.candidates(m, f), gender, null, f);
            switch (m) {
                case DAY_HOUR -> {
                    List<Sanming.Layer> layers = new ArrayList<>();
                    LAYERS.forEach((layer, title) -> layers.add(new Sanming.Layer(layer, title,
                            SupplementRules.plus(hits.stream().filter(r -> r.category().equals("day_hour." + layer)).map(r -> conclusion(r, null)).toList(),
                                    hasHour ? supplement.match("day_hour." + layer, null, gender, f) : List.of()))));
                    if (!hasHour) notices.add(NO_HOUR_DAY_HOUR);
                    else if (hits.isEmpty() && layers.stream().allMatch(l -> l.conclusions().isEmpty())) notices.add(NO_DAY_HOUR_RULE);
                    out.add(new Sanming.DayHour(m, meta.title(), meta.form(), hasHour, f.str("sanming.dayHour"), layers));
                }
                case NAYIN -> {
                    List<Sanming.NayinPillar> ps = new ArrayList<>();
                    for (String p : SanmingFeatures.POSITIONS) {
                        String gz = f.str("sanming.pillar." + p);
                        if (gz != null) ps.add(new Sanming.NayinPillar(p, gz, f.str("sanming.nayin." + p),
                                f.str("sanming.nayin." + p + "Element"), f.str("sanming.nayin.relation." + p)));
                    }
                    if (!hasHour) notices.add(NO_HOUR_NAYIN);
                    out.add(new Sanming.Nayin(m, meta.title(), meta.form(), ps, hits.stream().map(r -> conclusion(r, null)).toList()));
                }
                default -> {
                    if (!hasHour) notices.add(NO_HOUR_SPECIAL);
                    if (hits.size() > MAX_PATTERNS) notices.add(TOO_MANY_PATTERNS);
                    out.add(new Sanming.SpecialPatterns(m, meta.title(), meta.form(),
                            SupplementRules.plus(hits.stream().limit(MAX_PATTERNS).map(r -> conclusion(r, null)).toList(),
                                    supplement.match("special_patterns.supplement", null, gender, f))));
                }
            }
        }
        return new Sanming(set.version(), out, notices);
    }

    public List<Rule> hits(List<Rule> candidates, Gender gender, ChildrenSchool school, ChartFeatures f) {
        boolean hasHour = Boolean.TRUE.equals(f.get("hasHourPillar"));
        List<Rule> hits = new ArrayList<>();
        for (Rule r : candidates) {
            if (!r.gender().equals("ANY") && !r.gender().equals(gender.name())) continue;
            if (school != null && !r.school().equals("ANY") && !r.school().equals(school.name())) continue;
            if (r.needsHour() && !hasHour) continue;
            if (ConditionEvaluator.eval(r.when(), f, new ArrayList<>())) hits.add(r);
        }
        Set<String> removed = new HashSet<>();
        for (Rule r : hits) removed.addAll(r.overrideIds());
        return removed.isEmpty() ? hits : hits.stream().filter(r -> !removed.contains(r.id())).toList();
    }

    public boolean needsHour(Topic topic, Gender gender) {
        return set.enhancements(topic.name()).stream()
                .anyMatch(r -> r.needsHour() && (r.gender().equals("ANY") || r.gender().equals(gender.name())));
    }

    /** 《三命通会》断语为逐字原文，不做占位符替换。 */
    private static Report.Conclusion conclusion(Rule r, String alternativeOf) {
        Rule.Then th = r.then();
        List<String> tags = th.tags() == null ? List.of() : th.tags();
        if (alternativeOf != null) {
            List<String> t = new ArrayList<>();
            t.add(ALTERNATIVE_TAG);
            t.addAll(tags);
            tags = t;
        }
        return new Report.Conclusion(r.id(), th.title(), th.textTemplate(), th.polarity(), th.level(), tags, r.school(),
                r.citations(), th.plainTextTemplate(), r.category(), null, r.module(),
                alternativeOf == null ? null : Boolean.TRUE, alternativeOf, null);
    }

    // ---------------- 专题增强 ----------------

    public Merge merge(Topic topic, Gender gender, ChildrenSchool school, ChartFeatures f, List<Rule> base) {
        Map<String, Rule> byId = new LinkedHashMap<>();
        for (Rule b : base) byId.put(b.id(), b);
        Map<String, List<Citation>> cites = new HashMap<>();
        Map<String, List<String>> patterns = new HashMap<>();
        List<Report.Conclusion> main = new ArrayList<>(), alt = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<Sanming.Merged> merged = new ArrayList<>();
        int sum = 0;

        for (Rule r : hits(set.enhancements(topic.name()), gender, school, f)) {
            List<Rule> same = new ArrayList<>();
            for (String id : set.synonyms(r.id())) if (byId.containsKey(id)) same.add(byId.get(id));
            for (Rule b : base)
                if (!same.contains(b) && (b.when().equals(r.when()) || b.then().title().equals(r.then().title()))) same.add(b);

            int d = direction(r.then());
            Rule agree = same.stream().filter(b -> r.then().level().equals(b.then().level())).findFirst()
                    .orElseGet(() -> same.stream().filter(b -> direction(b.then()) == d).findFirst().orElse(null));
            if (agree != null) {
                append(cites, agree, r.citations());
                merged.add(new Sanming.Merged(r.id(), agree.id()));
                continue;
            }
            Rule opposed = same.stream().filter(b -> d * direction(b.then()) < 0).findFirst().orElse(null);
            if (opposed != null) {
                alt.add(conclusion(r, opposed.id()));
                continue;
            }
            main.add(conclusion(r, null));
            titles.add(r.then().title());
            int s = r.then().score();
            sum += r.ruleType().equals("heuristic") ? Math.max(-1, Math.min(1, s)) : s;
        }

        if ("专旺".equals(f.get("pattern.outer"))) {
            Rule b = base.stream().filter(x -> isZhuanwang(x.when())).findFirst().orElse(null);
            if (b != null) {
                for (Rule r : hits(set.candidates(SPECIAL, f), gender, null, f)) {
                    if (!ZHUANWANG_PATTERNS.contains(r.id())) continue;
                    patterns.computeIfAbsent(b.id(), k -> new ArrayList<>()).add(r.then().title());
                    append(cites, b, r.citations());
                }
            }
        }
        main.addAll(alt);
        return new Merge(cites, patterns, main, titles, cap(sum), merged);
    }

    public static int cap(int s) { return Math.max(-SCORE_CAP, Math.min(SCORE_CAP, s)); }

    public Report.Conclusion decorate(Report.Conclusion c, Merge m) {
        List<Citation> cs = m.citations().get(c.ruleId());
        List<String> ps = m.patterns().get(c.ruleId());
        if (cs == null && ps == null) return c;
        return c.withCitationsAndPatterns(cs == null ? c.citations() : cs, ps);
    }

    private static void append(Map<String, List<Citation>> cites, Rule b, List<Citation> more) {
        List<Citation> l = cites.computeIfAbsent(b.id(), k -> new ArrayList<>(b.citations()));
        for (Citation c : more) if (!l.contains(c)) l.add(c);
    }

    private static boolean isZhuanwang(JsonNode c) {
        if (c.has("all")) { for (JsonNode x : c.get("all")) if (isZhuanwang(x)) return true; return false; }
        return "pattern.outer".equals(c.path("path").asText()) && "eq".equals(c.path("op").asText())
                && "专旺".equals(c.path("value").asText());
    }

    /**
     * 归一化吉凶方向。多数 phase2 规则没有 level，或 level 为 MIXED 而 polarity 偏警示，故按方向比较：
     * GOOD/FAIR → +1，CAUTION → -1，其余看 polarity。
     */
    static int direction(Rule.Then th) {
        if ("GOOD".equals(th.level()) || "FAIR".equals(th.level())) return 1;
        if ("CAUTION".equals(th.level())) return -1;
        return switch (th.polarity()) {
            case "POSITIVE" -> 1;
            case "NEGATIVE", "CAUTION" -> -1;
            default -> 0;
        };
    }
}
