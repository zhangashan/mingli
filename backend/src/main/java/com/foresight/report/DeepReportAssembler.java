package com.foresight.report;

import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Times;
import com.foresight.dto.BirthInput;
import com.foresight.dto.Birthplace;
import com.foresight.dto.Chart;
import com.foresight.dto.ChartOptions;
import com.foresight.dto.DeepReport;
import com.foresight.dto.Report;
import com.foresight.domain.Topic;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.engine.rule.RuleEngine;
import com.foresight.entity.BaziProfile;
import com.foresight.exception.ApiException;
import com.foresight.output.OutputRewriter;
import com.foresight.security.Caller;
import com.foresight.service.ChartService;
import com.foresight.service.ProfileService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/** 把现有规则引擎的各专题输出编排成一份长报告。不新增规则，不改写结论文字。 */
@Service
public class DeepReportAssembler {
    public static final String TITLE = "八字深度报告";
    public static final String DISCLAIMER = "免责声明：本报告内容源自传统历法与古籍文献整理，仅供文化研究与研习参考，不构成医疗、投资、婚育或其他任何决策建议。";
    static final String PATTERN_SECTION = "pattern";
    /** 子女之外的专题固定使用默认流派，保证同一指纹对应同一内容。 */
    private static final ChildrenSchool BASE = ChildrenSchool.ZHENQUAN_GUANSHA;

    /** 已校验并补齐默认值的请求。name 为最终展示的姓名。 */
    public record Plan(Chart chart, String name, boolean hideName, int year, Integer decade, boolean sanming, boolean tiaoHou) {
        public String optionsKey() {
            Birthplace bp = chart.calendar() == null ? null : chart.calendar().birthplace();
            String place = bp == null ? "" : bp.code() + "," + bp.longitude() + "," + bp.name();
            String n = name == null ? "" : name;
            return "y=" + year + "|d=" + decade + "|s=" + sanming + "|h=" + hideName
                    + "|n=" + n.length() + ":" + n + "|p=" + place.length() + ":" + place + (tiaoHou ? "" : "|t=0");
        }
    }

    private final ChartService charts;
    private final ProfileService profiles;
    private final RuleEngine rules;

    private final BaziModuleHook modules;
    private final com.foresight.admin.ContentSwitchService content;

    public DeepReportAssembler(ChartService charts, ProfileService profiles, RuleEngine rules, BaziModuleHook modules, com.foresight.admin.ContentSwitchService content) {
        this.content = content;
        this.modules = modules;
        this.charts = charts; this.profiles = profiles; this.rules = rules;
    }

    public Plan plan(Caller c, DeepReport.Request req) {
        int year = req.targetYear() != null ? req.targetYear() : Times.now().getYear();
        ChartEngine.checkYear(year, "targetYear");
        BaziProfile p = req.profileId() == null ? null : profiles.owned(c, req.profileId());
        BirthInput birth = req.birth();
        ChartOptions options;
        if (birth != null) options = charts.options(c, req.options());
        else if (p != null) {
            birth = profiles.birthOf(p);
            options = req.options() == null ? profiles.optionsOf(p) : charts.options(c, req.options());
        } else throw ApiException.invalid("birth", "请提供出生信息或档案");
        Chart chart = charts.compute(birth, options).chart();

        Chart.Decade d;
        if (req.decadeIndex() != null) d = RuleEngine.selectDecade(chart, req.decadeIndex());
        else {
            d = RuleEngine.selectDecade(chart, null);
            Chart.Decade ofYear = d == null ? null : FeatureExtractor.decadeFor(chart, year);
            if (ofYear != null) d = ofYear;
        }
        boolean hide = Boolean.TRUE.equals(req.hideName());
        // 姓名只取本次填写或档案名称，绝不回退到账号、昵称或手机号。
        String raw = req.name() != null && !req.name().isBlank() ? req.name() : p == null ? null : p.getName();
        return new Plan(chart, hide ? null : ReportPrivacy.userText(raw), hide, year, d == null ? null : d.index(),
                Boolean.TRUE.equals(req.includeSanming()), modules.tiaoHouEnabled());
    }

    /** 返回已经过匿名化与现代引文隐藏层的报告。 */
    /** 按匿名访问者过滤（不在请求线程中执行时无法得知访问者，调用方应使用带 Caller 的重载）。 */
    public DeepReport assemble(Plan p) {
        return assemble(p, com.foresight.security.Caller.ANONYMOUS);
    }

    /** 按指定访问者的有效隐藏集合过滤。报告在线程池中生成，访问者须由请求线程显式传入。 */
    public DeepReport assemble(Plan p, com.foresight.security.Caller caller) {
        this.viewer.set(caller == null ? com.foresight.security.Caller.ANONYMOUS : caller);
        try {
            return assembleAll(p);
        } finally {
            this.viewer.remove();
        }
    }

    private final ThreadLocal<com.foresight.security.Caller> viewer = new ThreadLocal<>();

    private DeepReport assembleAll(Plan p) {
        Report overall = run(p, Topic.OVERALL, BASE, null);
        List<Report.Section> pattern = overall.sections().stream().filter(s -> PATTERN_SECTION.equals(s.key())).toList();
        List<Report.Section> rest = overall.sections().stream().filter(s -> !PATTERN_SECTION.equals(s.key())).toList();
        String patternName = ReportLabels.pattern(p.chart().features() == null ? null : p.chart().features().pattern());
        Report.Summary patternSummary = new Report.Summary(null, patternName != null ? "格局：" + patternName
                : pattern.isEmpty() ? RuleEngine.NO_MATCH : pattern.get(0).title());
        Report patternReport = new Report(Topic.OVERALL, "格局", null, overall.childrenSchool(), overall.ruleSetVersion(),
                patternSummary, pattern, pattern.isEmpty() ? List.of(RuleEngine.NO_MATCH) : List.of(), null);

        List<DeepReport.Chapter> ch = new ArrayList<>();
        ch.add(one("overview", "总览", new Report(overall.topic(), overall.topicName(), overall.targetYear(), overall.childrenSchool(),
                overall.ruleSetVersion(), overall.summary(), rest, overall.notices(), null, null, null, overall.sanming())));
        ch.add(one("pattern", "格局", patternReport));
        if (p.tiaoHou()) ch.add(one("tiaohou", "穷通调候", run(p, Topic.TIAO_HOU, BASE, p.year())));
        ch.add(new DeepReport.Chapter("luck", "十年大运与流年", List.of(
                new DeepReport.Part(Topic.DECADE.label, run(p, Topic.DECADE, BASE, null)),
                new DeepReport.Part(Topic.YEAR.label, run(p, Topic.YEAR, BASE, p.year())))));
        ch.add(one("marriage", "婚姻", run(p, Topic.MARRIAGE, BASE, null)));
        ch.add(new DeepReport.Chapter("children", "子女", List.of(
                new DeepReport.Part(ReportLabels.school(ChildrenSchool.ZHENQUAN_GUANSHA.name()),
                        run(p, Topic.CHILDREN, ChildrenSchool.ZHENQUAN_GUANSHA, null)),
                new DeepReport.Part(ReportLabels.school(ChildrenSchool.DITIAN_SHISHANG.name()),
                        run(p, Topic.CHILDREN, ChildrenSchool.DITIAN_SHISHANG, null)))));
        ch.add(one("career", "事业", run(p, Topic.CAREER, BASE, null)));
        ch.add(one("wealth", "财运", run(p, Topic.WEALTH, BASE, null)));
        ch.add(one("migration", "迁移与外出", run(p, Topic.MIGRATION, BASE, null)));

        DeepReport r = new DeepReport(TITLE, p.name(), p.hideName(), p.year(), p.decade(), p.sanming(), overall.ruleSetVersion(),
                scrubPlace(p.chart()), List.copyOf(ch), DISCLAIMER);
        return OutputRewriter.INSTANCE.typed(r);
    }

    private Report run(Plan p, Topic t, ChildrenSchool school, Integer year) {
        ReportLimiter.checkCancelled();
        com.foresight.security.Caller v = viewer.get();
        return content.apply(v == null ? com.foresight.security.Caller.ANONYMOUS : v, rules.report(p.chart(), t, school, year, t == Topic.DECADE ? p.decade() : null, p.sanming()));
    }

    private static DeepReport.Chapter one(String key, String title, Report r) {
        return new DeepReport.Chapter(key, title, List.of(new DeepReport.Part(title, r)));
    }

    /** 出生地名称可由调用方填写，同样清除手机号。 */
    private static Chart scrubPlace(Chart c) {
        Chart.CalendarInfo k = c.calendar();
        if (k == null || k.birthplace() == null) return c;
        Birthplace b = k.birthplace();
        Birthplace clean = new Birthplace(ReportPrivacy.userText(b.code()), ReportPrivacy.userText(b.name()), b.longitude());
        Chart.CalendarInfo nk = new Chart.CalendarInfo(k.solarDateTime(), k.lunarText(), k.beijingTime(), k.trueSolarTimeApplied(),
                k.trueSolarDateTime(), clean, k.lateZiDayPolicy());
        return new Chart(c.pillars(), c.dayMaster(), c.gender(), c.zodiac(), c.threePillarsOnly(), nk, c.monthCommand(), c.luck(), c.features());
    }
}
