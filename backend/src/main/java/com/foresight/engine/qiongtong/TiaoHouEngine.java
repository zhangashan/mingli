package com.foresight.engine.qiongtong;

import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Topic;
import com.foresight.dto.Chart;
import com.foresight.dto.Report;
import com.foresight.dto.TiaoHou;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.CalendarEngine;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.feature.FeatureExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.foresight.engine.qiongtong.QtTables.*;

/** 独立的穷通调候推算引擎。 */
@Component
public class TiaoHouEngine {
    public static final String NO_HOUR = "时辰不详，调候仅按三柱计算";
    public static final String NO_HALF = "无法确定出生在月令前半或后半，相关规则未计算";
    public static final String FALLBACK = "原局未命中具体分支规则，以下按调候总表判断";
    public static final String DISCLAIMER = "穷通调候为传统文化参考，评分仅反映用神配合程度";
    public static final String PRINCIPLE = "principle";
    private static final Pattern PH = Pattern.compile("\\{([^}]*)}");

    /** 岁运效应及其分值。 */
    public record Scored(TiaoHou.Effect effect, int delta) {}
    public record LuckResult(String ganZhi, int score, QtGrade grade, List<TiaoHou.Effect> effects, List<QtRuleSet.Rule> hits) {
        List<String> ruleIds() { return hits.stream().map(QtRuleSet.Rule::id).toList(); }
    }

    private final QtRuleSet set;
    private record Extra(String cell, String gender, QtCondition when, Report.Conclusion conclusion) {}
    private List<Extra> extra = List.of();

    @Autowired
    public TiaoHouEngine(@Value("${foresight.tiao-hou.location:" + QtLoader.DEFAULT_LOCATION + "}") String location) {
        this(new QtLoader(location).load());
    }

    /** 仅在 Spring 容器中启用补录内容。 */
    @Autowired
    void enableSupplement() {
        List<Extra> xs = new ArrayList<>();
        for (com.fasterxml.jackson.databind.JsonNode r : com.foresight.output.ContentCatalog.INSTANCE.file("qiongtong")) {
            String id = r.path("id").asText(), d = r.path("dayStem").asText(), m = r.path("monthBranch").asText();
            QtGrade g = QtGrade.of(r.path("level").asText());
            QtCondition w;
            try {
                if (g == null || set.cell(d, m) == null) throw new IllegalArgumentException("等级或调候格无效");
                w = QtCondition.compile(r.get("when"), m, new HashSet<>());
                if (!QtCondition.feasible(d, m, r.get("when"))) throw new IllegalArgumentException("条件无法成立");
            } catch (IllegalArgumentException e) {
                throw new com.foresight.exception.RuleLoadException(id + ": " + e.getMessage());
            }
            xs.add(new Extra(d + m, r.path("gender").asText("ANY"), w, new Report.Conclusion(id, r.path("title").asText(),
                    r.path("text").asText(), g.polarity, g.level, List.of(), "ANY", com.foresight.output.ContentCatalog.citations(r),
                    r.path("plainText").asText(), com.foresight.output.ContentCatalog.SECTION, g.label)));
        }
        extra = List.copyOf(xs);
    }

    public TiaoHouEngine(QtRuleSet set) { this.set = set; }

    private static final class Holder {
        static final TiaoHouEngine DEFAULT = new TiaoHouEngine(new QtLoader(QtLoader.DEFAULT_LOCATION).load());
    }

    /** 非 Spring 场景下使用的内置规则库实例。 */
    public static TiaoHouEngine standalone() { return Holder.DEFAULT; }

    public QtRuleSet ruleSet() { return set; }

    /** 按节气月内中气划分前后半月；无确切出生日期时返回 null。 */
    public static String monthHalf(Chart chart) {
        if (chart.calendar() == null || chart.calendar().solarDateTime() == null) return null;
        LocalDateTime t = ChartEngine.solarDateTime(chart);
        CalendarEngine.Term jie = CalendarEngine.prevTerm(t);
        if (jie == null || !BaziTables.ZHI.get(jie.zhiIndex()).equals(chart.pillars().month().zhi())) return null;
        LocalDateTime qi = CalendarEngine.qiAfter(jie);
        if (chart.threePillarsOnly() && qi.toLocalDate().equals(t.toLocalDate())) return null;
        return t.isBefore(qi) ? "EARLY" : "LATE";
    }

    public Report report(Chart chart, ChildrenSchool school, Integer targetYear) {
        String half = monthHalf(chart);
        QtChart c = QtChart.of(chart, half);
        QtRuleSet.Cell cell = set.cell(chart.dayMaster(), chart.pillars().month().zhi());
        List<QtRuleSet.Rule> natal = natalHits(cell, c);
        int score = natalScore(cell, c, natal);
        QtGrade grade = QtGrade.ofScore(score);

        List<Chart.Decade> ds = chart.luck() == null || chart.luck().decades() == null ? List.of() : chart.luck().decades();
        List<TiaoHou.Decade> decades = new ArrayList<>();
        Map<Integer, LuckResult> byIndex = new HashMap<>();
        for (Chart.Decade d : ds) {
            LuckResult r = luck(cell, c, score, d.ganZhi());
            byIndex.put(d.index(), r);
            decades.add(new TiaoHou.Decade(d.index(), d.ganZhi(), d.startYear(), d.endYear(), r.score(), r.grade().label, r.effects(), r.ruleIds()));
        }

        TiaoHou.Year year = null;
        List<Report.Conclusion> luckConclusions = new ArrayList<>();
        if (targetYear != null) {
            LuckResult y = luck(cell, c, score, BaziTables.ganZhi(BaziTables.yearIndex(targetYear)));
            year = new TiaoHou.Year(targetYear, y.ganZhi(), y.score(), y.grade().label, y.effects(), y.ruleIds());
            Map<String, QtRuleSet.Rule> hits = new LinkedHashMap<>();
            Map<String, String> from = new HashMap<>();
            for (QtRuleSet.Rule r : y.hits()) { hits.put(r.id(), r); from.put(r.id(), y.ganZhi()); }
            Chart.Decade owner = ds.isEmpty() ? null : FeatureExtractor.decadeFor(chart, targetYear);
            if (owner != null) {
                LuckResult d = byIndex.get(owner.index());
                for (QtRuleSet.Rule r : d.hits()) {
                    if (hits.putIfAbsent(r.id(), r) == null) from.put(r.id(), d.ganZhi());
                    else from.put(r.id(), from.get(r.id()) + "、" + d.ganZhi());
                }
            }
            hits.values().stream()
                    .sorted(Comparator.comparingInt(QtRuleSet.Rule::priority).reversed().thenComparing(QtRuleSet.Rule::id))
                    .forEach(r -> luckConclusions.add(conclusion(cell, r, from.get(r.id()))));
        }

        Report.Conclusion principle = new Report.Conclusion("QT-MATRIX-" + cellCode(cell.dayStem(), cell.monthBranch()), "调候总纲",
                fill(cell.corePrinciple().classical(), cell, null), grade.polarity, grade.level, List.of(), "ANY", cell.citations(),
                fill(cell.corePrinciple().plain(), cell, null), PRINCIPLE, grade.label);
        List<Report.Section> sections = List.of(
                new Report.Section("principle", "调候总纲", List.of(principle)),
                new Report.Section("natal", "原局调候", natal.stream().map(r -> conclusion(cell, r, null)).toList()),
                new Report.Section("luck", "岁运配合", List.copyOf(luckConclusions)));
        List<Report.Conclusion> more = extra.stream().filter(x -> x.cell().equals(cell.dayStem() + cell.monthBranch())
                && (x.gender().equals("ANY") || x.gender().equals(chart.gender().name())) && x.when().eval(c)).map(Extra::conclusion).toList();
        if (!more.isEmpty()) {
            sections = new ArrayList<>(sections);
            sections.add(new Report.Section(com.foresight.output.ContentCatalog.SECTION, com.foresight.output.ContentCatalog.SECTION_TITLE, more));
        }

        List<String> notices = new ArrayList<>();
        if (chart.threePillarsOnly() || chart.pillars().hour() == null) notices.add(NO_HOUR);
        if (half == null && cell.hasMonthHalf()) notices.add(NO_HALF);
        if (natal.isEmpty()) notices.add(FALLBACK);
        notices.add(DISCLAIMER);

        String summary = cell.dayStem() + elementName(cell.dayStem()) + "生于" + cell.monthBranch() + "月，" + cell.climate()
                + "。调候评分" + score + "（" + grade.label + "），首选" + String.join("、", cell.primaryStems()) + "。";

        List<TiaoHou.StemStatus> stems = new ArrayList<>();
        addStems(stems, c, cell.primaryStems(), "PRIMARY");
        addStems(stems, c, cell.secondaryStems(), "SECONDARY");
        addStems(stems, c, cell.tabooStems(), "TABOO");
        TiaoHou th = new TiaoHou(Topic.TIAO_HOU.name(), cell.dayStem(), cell.monthBranch(), cell.monthName(), half, cell.climate(),
                score, grade.label, cell.corePrinciple(), List.copyOf(stems), List.copyOf(decades), year);
        return new Report(Topic.TIAO_HOU, Topic.TIAO_HOU.label, targetYear, school, set.version(),
                new Report.Summary(grade.level, summary), sections, List.copyOf(notices), null, null, th);
    }

    private static void addStems(List<TiaoHou.StemStatus> out, QtChart c, List<String> gs, String role) {
        for (int i = 0; i < gs.size(); i++) {
            String g = gs.get(i);
            String status;
            List<Integer> at;
            if (c.revealed(g)) { status = "REVEALED"; at = c.revealedAt(g); }
            else if (c.hidden.contains(g)) { status = "HIDDEN"; at = c.hiddenAt(g); }
            else { status = "ABSENT"; at = List.of(); }
            out.add(new TiaoHou.StemStatus(g, role, i + 1, status, c.rooted(g), at.stream().map(POSITIONS::get).toList()));
        }
    }

    private static Report.Conclusion conclusion(QtRuleSet.Cell cell, QtRuleSet.Rule r, String luck) {
        return new Report.Conclusion(r.id(), r.category().title, fill(r.textTemplate(), cell, luck), r.grade().polarity, r.grade().level,
                List.of(), "ANY", r.citations(), fill(r.plainTextTemplate(), cell, luck), r.category().name(), r.grade().label);
    }

    public static String fill(String template, QtRuleSet.Cell cell, String luck) {
        if (template.indexOf('{') < 0) return template;
        Matcher m = PH.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = switch (m.group(1)) {
                case "dayStem" -> cell.dayStem();
                case "monthBranch" -> cell.monthBranch();
                case "monthName" -> cell.monthName();
                case "luck" -> luck == null ? "" : luck;
                default -> "";
            };
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static List<QtRuleSet.Rule> natalHits(QtRuleSet.Cell cell, QtChart c) {
        return cell.natalRules().stream().filter(r -> r.when().eval(c)).toList();
    }

    public static int natalScore(QtRuleSet.Cell cell, QtChart c, List<QtRuleSet.Rule> hits) {
        double s = 50;
        for (int i = 0; i < cell.primaryStems().size(); i++) {
            String g = cell.primaryStems().get(i);
            double w = i == 0 ? 20 : 10;
            if (c.revealed(g)) s += w;
            else if (c.hidden.contains(g)) s += w / 2;
            else s -= w / 2;
        }
        for (String g : cell.secondaryStems()) if (c.revealed(g)) s += 4;
        for (String g : cell.tabooStems()) if (c.revealed(g)) s -= 8;
        for (QtRuleSet.Rule r : hits) s += 5 * r.grade().levelScore;
        return clamp((int) Math.round(s));
    }

    public static LuckResult luck(QtRuleSet.Cell cell, QtChart c, int natalScore, String gz) {
        List<QtRuleSet.Rule> hits = cell.luckRules().stream().filter(r -> r.when().eval(c, gz)).toList();
        List<Scored> fx = effects(cell, c, gz);
        int s = natalScore;
        for (Scored f : fx) s += f.delta();
        for (QtRuleSet.Rule r : hits) s += 5 * r.grade().levelScore;
        s = clamp(s);
        return new LuckResult(gz, s, QtGrade.ofScore(s), fx.stream().map(Scored::effect).toList(), hits);
    }

    /**
     * engine-spec §6.2 的 6 类岁运效应。每类条件至多计一次。
     * SUPPLEMENT / BREAK 的 stem 为被补足或被破的首选天干，ASSIST / DISTURB 的 stem 为岁运天干。
     */
    public static List<Scored> effects(QtRuleSet.Cell cell, QtChart c, String gz) {
        String l = gz.substring(0, 1), z = mainStem(gz.substring(1));
        List<String> pri = cell.primaryStems();
        List<Scored> out = new ArrayList<>();
        boolean taboo = cell.tabooStems().contains(l), secondary = cell.secondaryStems().contains(l);

        int li = pri.indexOf(l);
        boolean lSupplies = li >= 0 && !c.revealed(l);
        if (lSupplies) out.add(fx("SUPPLEMENT", l, li == 0 ? 10 : 5));
        if (pri.contains(z) && !c.present(z) && !(lSupplies && z.equals(l))) out.add(fx("SUPPLEMENT", z, 3));

        boolean broken = false;
        if (taboo) {
            for (String p : pri) if (c.revealed(p) && controls(l, p)) { out.add(fx("BREAK", p, -10)); broken = true; break; }
        }
        if (li < 0 && !secondary) {
            for (String p : pri) if (c.revealed(p) && combines(l, p)) { out.add(fx("BREAK", p, -5)); broken = true; break; }
        }
        if (secondary && !c.revealed(l)) out.add(fx("ASSIST", l, 3));
        if (taboo && !broken) out.add(fx("DISTURB", l, -4));
        return out;
    }

    private static Scored fx(String type, String stem, int delta) { return new Scored(new TiaoHou.Effect(type, stem), delta); }

    private static int clamp(int s) { return Math.max(0, Math.min(100, s)); }
}
