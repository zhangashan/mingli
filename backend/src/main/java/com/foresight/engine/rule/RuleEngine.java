package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.config.ForesightProperties;
import com.foresight.domain.*;
import com.foresight.dto.Chart;
import com.foresight.dto.Report;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.feature.ChartFeatures;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.exception.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class RuleEngine {
    public static final String NO_MATCH = "本专项暂无匹配的文档规则";
    public static final String NO_HOUR = "时辰不详，时柱相关结论未计算";
    public static final String FEMALE_CHILDREN = "女命子女以食伤为子星";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^}]+)}");

    public record Match(Rule rule, List<String> evidence) {}

    private final RuleLoader.RuleSet set;
    private final FeatureExtractor extractor;
    private final ForesightProperties.Level levels;
    private final int trendSpan;
    private final TiaoHouEngine tiaoHou;

    @Autowired
    public RuleEngine(RuleRepository repo, FeatureExtractor extractor, ForesightProperties props, TiaoHouEngine tiaoHou) {
        this(repo.get(), extractor, props.rules().level(), props.rules().trendSpan(), tiaoHou);
    }

    public RuleEngine(RuleLoader.RuleSet set, FeatureExtractor extractor, ForesightProperties.Level levels, int trendSpan) {
        this(set, extractor, levels, trendSpan, null);
    }

    public RuleEngine(RuleLoader.RuleSet set, FeatureExtractor extractor, ForesightProperties.Level levels, int trendSpan,
                      TiaoHouEngine tiaoHou) {
        this.set = set;
        this.extractor = extractor;
        this.levels = levels;
        this.trendSpan = trendSpan;
        this.tiaoHou = tiaoHou;
    }

    public boolean applies(Rule r, Topic topic, Gender gender, ChildrenSchool school) {
        return r.topics().contains(topic.name())
                && (r.gender().equals("ANY") || r.gender().equals(gender.name()))
                && (r.school().equals("ANY") || r.school().equals(school.name()));
    }

    public List<Match> match(Topic topic, Gender gender, ChildrenSchool school, ChartFeatures f) {
        boolean hasHour = Boolean.TRUE.equals(f.get("hasHourPillar"));
        List<Match> hits = new ArrayList<>();
        for (Rule r : set.rules()) {
            if (!applies(r, topic, gender, school)) continue;
            if (r.needsHour() && !hasHour) continue;
            List<String> ev = new ArrayList<>();
            if (ConditionEvaluator.eval(r.when(), f, ev)) hits.add(new Match(r, ev));
        }
        Set<String> removed = new HashSet<>();
        for (Match m : hits) removed.addAll(m.rule().overrideIds());
        return hits.stream().filter(m -> !removed.contains(m.rule().id())).toList();
    }

    public String level(List<Match> hits) {
        int sum = 0;
        for (Match m : hits) {
            int s = m.rule().then().score();
            if (m.rule().ruleType().equals("heuristic")) s = Math.max(-1, Math.min(1, s));
            sum += s;
        }
        if (sum >= levels.good()) return "GOOD";
        if (sum >= levels.fair()) return "FAIR";
        if (sum <= levels.caution()) return "CAUTION";
        return "MIXED";
    }

    public Report report(Chart chart, Topic topic, ChildrenSchool school, Integer targetYear) {
        return report(chart, topic, school, targetYear, null);
    }

    public Report report(Chart chart, Topic topic, ChildrenSchool school, Integer targetYear, Integer decadeIndex) {
        if (topic == Topic.TIAO_HOU) return (tiaoHou != null ? tiaoHou : TiaoHouEngine.standalone()).report(chart, school, targetYear);
        ChartFeatures base = extractor.extract(chart);
        extractor.applyChildrenSchool(chart, base, school);
        if (topic == Topic.DECADE) {
            Chart.Decade dec = selectDecade(chart, decadeIndex);
            ChartFeatures f = dec == null ? base : extractor.withDecade(chart, base, dec);
            return render(chart, topic, school, targetYear, f, base, dec);
        }
        ChartFeatures f = topic == Topic.YEAR ? extractor.withYear(chart, base, targetYear) : base;
        return render(chart, topic, school, targetYear, f, base);
    }

    static List<Chart.Decade> decades(Chart chart) {
        return chart.luck() == null || chart.luck().decades() == null ? List.of() : chart.luck().decades();
    }

    /**
     * 十年大运：指定 decadeIndex（1-based，对应 Decade.index）时定位该步，越界报 40001；
     * 未指定时取当前年份（北京时间）所在大运，起运前、超出范围或无公历年份时回退到第 1 步；无大运时返回 null。
     */
    public static Chart.Decade selectDecade(Chart chart, Integer decadeIndex) {
        List<Chart.Decade> ds = decades(chart);
        if (decadeIndex != null) {
            for (Chart.Decade d : ds) if (d.index() == decadeIndex) return d;
            throw ApiException.invalid("decadeIndex", ds.isEmpty() ? "该命盘没有可推算的大运"
                    : "decadeIndex 超出范围，须在 1 到 " + ds.size() + " 之间");
        }
        if (ds.isEmpty()) return null;
        Chart.Decade cur = FeatureExtractor.decadeFor(chart, LocalDate.now(com.foresight.domain.Times.BEIJING).getYear());
        return cur != null ? cur : ds.get(0);
    }

    public Report render(Chart chart, Topic topic, ChildrenSchool school, Integer targetYear, ChartFeatures f, ChartFeatures base) {
        return render(chart, topic, school, targetYear, f, base, null);
    }

    private Report render(Chart chart, Topic topic, ChildrenSchool school, Integer targetYear, ChartFeatures f, ChartFeatures base,
                          Chart.Decade decade) {
        List<String> notices = new ArrayList<>();
        if (chart.threePillarsOnly() && set.rules().stream().anyMatch(r -> r.needsHour() && applies(r, topic, chart.gender(), school)))
            notices.add(NO_HOUR);
        if (topic == Topic.CHILDREN && chart.gender() == Gender.FEMALE) notices.add(FEMALE_CHILDREN);

        List<Match> hits = match(topic, chart.gender(), school, f);
        Map<String, List<Report.Conclusion>> grouped = new LinkedHashMap<>();
        for (Match m : hits) {
            Rule r = m.rule();
            Rule.Then th = r.then();
            grouped.computeIfAbsent(th.section(), k -> new ArrayList<>()).add(new Report.Conclusion(
                    r.id(), fill(th.title(), f, m.evidence()), fill(th.textTemplate(), f, m.evidence()), th.polarity(), th.level(),
                    th.tags() == null ? List.of() : th.tags(), r.school(), r.citations(),
                    plainText(th.plainTextTemplate(), f, m.evidence())));
        }
        List<Report.Section> sections = grouped.entrySet().stream()
                .map(e -> new Report.Section(e.getKey(), sectionTitle(topic, e.getKey()), e.getValue())).toList();

        Report.Summary summary;
        if (hits.isEmpty()) {
            String empty = set.templates().path("empty").asText(NO_MATCH);
            notices.add(empty);
            summary = new Report.Summary(null, empty);
        } else {
            String tpl = set.templates().path("summary").path(topic.name()).asText("{topicName}：{titles}");
            String titles = hits.stream().map(m -> fill(m.rule().then().title(), f, m.evidence())).collect(Collectors.joining("、"));
            String text = tpl.replace("{topicName}", topic.label).replace("{count}", String.valueOf(hits.size()))
                    .replace("{titles}", titles)
                    .replace("{targetYear}", targetYear == null ? "" : targetYear.toString())
                    .replace("{yearGanZhi}", targetYear == null ? "" : BaziTables.ganZhi(BaziTables.yearIndex(targetYear)));
            if (topic == Topic.DECADE) {
                String range = decade != null && decade.startYear() != null && decade.endYear() != null
                        ? decade.startYear() + "–" + decade.endYear() : "";
                text = range.isEmpty() ? text.replace("（{decadeRange}）", "").replace("({decadeRange})", "") : text.replace("{decadeRange}", range);
                text = text.replace("{decadeGanZhi}", decade == null ? "" : decade.ganZhi());
            }
            summary = new Report.Summary(topic == Topic.YEAR || topic == Topic.DECADE ? level(hits) : null, text);
        }

        Report.YearInfo yi = null;
        if (topic == Topic.YEAR) {
            Chart.Decade d = FeatureExtractor.decadeFor(chart, targetYear);
            if (d == null) notices.add(chart.luck().startDateTime() == null ? "未提供出生年份，无法对应所在大运" : "该年份不在已排出的大运区间内");
            List<Report.Trend> trend = new ArrayList<>();
            for (int y = targetYear - trendSpan; y <= targetYear + trendSpan; y++) {
                List<Match> h = y == targetYear ? hits : match(topic, chart.gender(), school, extractor.withYear(chart, base, y));
                trend.add(new Report.Trend(y, BaziTables.ganZhi(BaziTables.yearIndex(y)), h.isEmpty() ? null : level(h)));
            }
            yi = new Report.YearInfo(targetYear, BaziTables.ganZhi(BaziTables.yearIndex(targetYear)),
                    d == null ? null : new Report.YearDecade(d.ganZhi(), d.startYear(), d.endYear()), trend);
        }
        Report.DecadeInfo di = null;
        if (topic == Topic.DECADE && decade != null) {
            List<Report.DecadeTrend> trend = new ArrayList<>();
            for (Chart.Decade d : decades(chart)) {
                List<Match> h = d.index() == decade.index() ? hits
                        : match(topic, chart.gender(), school, extractor.withDecade(chart, base, d));
                trend.add(new Report.DecadeTrend(d.index(), d.ganZhi(), d.startAge(), endAge(d), d.startYear(), d.endYear(),
                        h.isEmpty() ? null : level(h)));
            }
            di = new Report.DecadeInfo(decade.index(), decade.ganZhi(), decade.startAge(), endAge(decade),
                    decade.startYear(), decade.endYear(), trend);
        }
        return new Report(topic, topic.label, topic == Topic.YEAR ? targetYear : null, school, set.version(),
                summary, sections, notices, yi, di);
    }

    /** 每步大运管十年。 */
    static Integer endAge(Chart.Decade d) {
        return d.startAge() == null ? null : d.startAge() + 9;
    }

    private String sectionTitle(Topic topic, String key) {
        JsonNode t = set.templates();
        JsonNode specific = t.path("topicSections").path(topic.name()).path(key);
        if (specific.isTextual()) return specific.asText();
        return t.path("sections").path(key).asText(key);
    }

    /** 白话解读：模板为空时返回 null，旧记录无此字段时同样为 null。 */
    static String plainText(String template, ChartFeatures f, List<String> evidence) {
        if (template == null || template.isBlank()) return null;
        return fill(template, f, evidence);
    }

    static String fill(String template, ChartFeatures f, List<String> evidence) {
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String val;
            if (key.equals("evidence")) val = evidence.isEmpty() ? "原局" : String.join("、", new LinkedHashSet<>(evidence));
            else { Object v = f.get(key); val = v == null ? "" : v.toString(); }
            m.appendReplacement(sb, Matcher.quoteReplacement(val));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
